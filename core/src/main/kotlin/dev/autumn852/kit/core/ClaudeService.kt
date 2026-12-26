package dev.autumn852.kit.core

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaBase64ImageSource
import com.anthropic.models.beta.messages.BetaContentBlockParam
import com.anthropic.models.beta.messages.BetaImageBlockParam
import com.anthropic.models.beta.messages.BetaJsonOutputFormat
import com.anthropic.models.beta.messages.BetaMessage
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.MessageCreateParams
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.Closeable
import java.time.Duration
import java.util.Base64

sealed interface ClaudeResult<out T> {
    data class Ok<T>(val value: T) : ClaudeResult<T>
    /** Something Dawn can read. Kept short and blame-free. */
    data class Failed(val message: String) : ClaudeResult<Nothing>
}

/**
 * The only place the app talks to Claude. Two jobs: estimate a meal from a photo, and turn onboarding
 * answers written in her own words into goals. Blocking calls: run them on a background dispatcher.
 */
class ClaudeService(
    apiKey: String,
    private val model: String = DEFAULT_MODEL,
    /** Only for tests, which point the client at a local fake server. */
    baseUrl: String? = null,
) : Closeable {

    private val client: AnthropicClient = AnthropicOkHttpClient.builder()
        .apiKey(apiKey)
        .maxRetries(2)
        .timeout(Duration.ofSeconds(60))
        .apply { if (baseUrl != null) baseUrl(baseUrl) }
        .build()

    /** The last unexpected error, so the app can log it in full. */
    @Volatile var lastError: Throwable? = null
        private set

    private val json = Json { ignoreUnknownKeys = true }

    fun estimateMeal(jpeg: ByteArray, note: String?): ClaudeResult<MealEstimate> {
        val image = BetaImageBlockParam.builder()
            .source(
                BetaBase64ImageSource.builder()
                    .data(Base64.getEncoder().encodeToString(jpeg))
                    .mediaType(BetaBase64ImageSource.MediaType.IMAGE_JPEG)
                    .build(),
            )
            .build()
        val text = buildString {
            append("Please estimate this meal for my food log.")
            if (!note.isNullOrBlank()) append(" A note from me about it: ").append(note.trim())
        }
        val params = baseParams(MEAL_SYSTEM, MEAL_SCHEMA)
            .addUserMessageOfContentBlockParams(
                listOf(BetaContentBlockParam.ofImage(image), BetaContentBlockParam.ofText(text)),
            )
            .build()
        return call(params) { raw -> json.decodeFromString(MealEstimate.serializer(), raw) }
    }

    fun readGoals(answers: Map<String, String>, foxName: String): ClaudeResult<Goals> {
        val transcript = Onboarding.questions(foxName)
            .filter { answers.containsKey(it.id) && it.id != Onboarding.NUDGES }
            .joinToString("\n\n") { q -> "Q (${q.id}): ${q.prompt}\nA: ${answers.getValue(q.id)}" }
        val params = baseParams(GOALS_SYSTEM, GOALS_SCHEMA)
            .addUserMessageOfContentBlockParams(listOf(BetaContentBlockParam.ofText(transcript)))
            .build()
        return call(params) { raw ->
            val g = json.decodeFromString(GoalsJson.serializer(), raw)
            Goals(
                mealsPerDay = g.mealsPerDay,
                snacks = g.snacks,
                waterGlasses = g.waterGlasses,
                restBreaks = g.restBreaks,
                moveTimes = g.moveTimes,
                showNumbers = g.showNumbers,
                calorieTarget = g.calorieTarget,
                proteinTargetG = g.proteinTargetG,
            ).sane()
        }
    }

    private fun baseParams(system: String, schema: Map<String, Any>): MessageCreateParams.Builder {
        val format = BetaJsonOutputFormat.builder()
            .schema(
                BetaJsonOutputFormat.Schema.builder()
                    .apply { schema.forEach { (k, v) -> putAdditionalProperty(k, JsonValue.from(v)) } }
                    .build(),
            )
            .build()
        return MessageCreateParams.builder()
            .model(model)
            .maxTokens(4000L)
            .system(system)
            .outputConfig(
                BetaOutputConfig.builder()
                    .effort(BetaOutputConfig.Effort.LOW)
                    .format(format)
                    .build(),
            )
            // If the main model declines, the API retries on a fallback model by itself.
            .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
            .fallbacksDefault()
    }

    private fun <T> call(params: MessageCreateParams, parse: (String) -> T): ClaudeResult<T> {
        repeat(2) { attempt ->
            val response: BetaMessage = try {
                client.beta().messages().create(params)
            } catch (e: UnauthorizedException) {
                return ClaudeResult.Failed("The Claude key wasn't accepted. Check it in Settings.")
            } catch (e: PermissionDeniedException) {
                return ClaudeResult.Failed("The Claude key isn't allowed to do this. Check it in Settings.")
            } catch (e: RateLimitException) {
                return ClaudeResult.Failed("Claude is busy right now. Try again in a minute.")
            } catch (e: AnthropicServiceException) {
                return ClaudeResult.Failed("Claude couldn't help just now (error ${e.statusCode()}).")
            } catch (e: AnthropicIoException) {
                return ClaudeResult.Failed("Couldn't reach Claude. Check your connection.")
            } catch (e: VirtualMachineError) {
                throw e
            } catch (e: Throwable) {
                // Anything else (for example a reflection problem in a shrunk build) must never crash
                // the app. The class name helps with fixing it; the app logs the full error.
                lastError = e
                return ClaudeResult.Failed("Something went wrong talking to Claude (${e.javaClass.simpleName}).")
            }
            when (response.stopReason().orElse(null)) {
                BetaStopReason.END_TURN -> {
                    val raw = response.content().mapNotNull { it.text().orElse(null)?.text() }.lastOrNull()
                        ?: return ClaudeResult.Failed("Claude sent back an empty answer.")
                    return try {
                        ClaudeResult.Ok(parse(raw))
                    } catch (e: Exception) {
                        lastError = e
                        ClaudeResult.Failed("Claude's answer couldn't be read.")
                    }
                }
                // The output didn't fit the schema. Discard it; one fresh try often works.
                BetaStopReason.SCHEMA_ENFORCEMENT_FAILED -> if (attempt == 1) {
                    return ClaudeResult.Failed("Claude's answer couldn't be read.")
                }
                BetaStopReason.REFUSAL -> return ClaudeResult.Failed("Claude couldn't help with this one.")
                else -> return ClaudeResult.Failed("Claude's answer was cut short.")
            }
        }
        return ClaudeResult.Failed("Claude's answer couldn't be read.")
    }

    override fun close() = client.close()

    @Serializable
    private data class GoalsJson(
        @SerialName("meals_per_day") val mealsPerDay: Int,
        val snacks: Boolean,
        @SerialName("water_glasses") val waterGlasses: Int,
        @SerialName("rest_breaks") val restBreaks: Int,
        @SerialName("move_times") val moveTimes: Int,
        @SerialName("show_numbers") val showNumbers: Boolean,
        @SerialName("calorie_target") val calorieTarget: Int? = null,
        @SerialName("protein_target_g") val proteinTargetG: Int? = null,
    )

    companion object {
        /** Current Sonnet: plenty for meal photos and goal reading, at about half the cost of Opus. */
        const val DEFAULT_MODEL = "claude-sonnet-5-6"

        private val MEAL_SYSTEM = """
            You estimate nutrition from a photo for a personal, self-care food log.
            Estimate the whole portion that is visible, as eaten. Use the person's note if there is one
            (for example "ate half" or "with ranch").
            Give a short, plain name for the food, at most six words.
            Be neutral and kind: never judge the food or suggest eating less. Just estimate.
            If the photo does not show food or a drink with calories, set is_food to false, use a short
            description as the name, and set all numbers to 0.
            confidence is low when the portion or ingredients are hard to see.
        """.trimIndent()

        private val GOALS_SYSTEM = """
            You help set up gentle daily self-care goals in a cozy app where caring for a pet fox
            encourages the person to care for themselves. You get the onboarding questions and the
            person's answers, some as quick picks and some in their own words. Turn them into goals:
            - meals_per_day: regular meals they want to have (1 to 6). snacks: true if they snack or
              eat irregularly and want snacks counted.
            - water_glasses: a realistic, encouraging daily number of glasses (1 to 16). If they say they
              forget, start modestly (about 4); "a few" is about 6; "pretty good" is about 8.
            - rest_breaks: short breaks per day (1 to 8). move_times: times per day for any movement (1 to 6).
            - show_numbers: whether they want calories and nutrients shown.
            - calorie_target and protein_target_g: only if they clearly gave a number. Otherwise null.
              Never invent or suggest a calorie target.
            Lean gentle and achievable over ambitious.
        """.trimIndent()

        private val MEAL_SCHEMA: Map<String, Any> = mapOf(
            "type" to "object",
            "additionalProperties" to false,
            "required" to listOf("is_food", "name", "calories", "protein_g", "carbs_g", "fat_g", "confidence"),
            "properties" to mapOf(
                "is_food" to mapOf("type" to "boolean"),
                "name" to mapOf("type" to "string"),
                "calories" to mapOf("type" to "integer"),
                "protein_g" to mapOf("type" to "integer"),
                "carbs_g" to mapOf("type" to "integer"),
                "fat_g" to mapOf("type" to "integer"),
                "confidence" to mapOf("type" to "string", "enum" to listOf("low", "medium", "high")),
            ),
        )

        private val GOALS_SCHEMA: Map<String, Any> = mapOf(
            "type" to "object",
            "additionalProperties" to false,
            "required" to listOf(
                "meals_per_day", "snacks", "water_glasses", "rest_breaks", "move_times",
                "show_numbers", "calorie_target", "protein_target_g",
            ),
            "properties" to mapOf(
                "meals_per_day" to mapOf("type" to "integer"),
                "snacks" to mapOf("type" to "boolean"),
                "water_glasses" to mapOf("type" to "integer"),
                "rest_breaks" to mapOf("type" to "integer"),
                "move_times" to mapOf("type" to "integer"),
                "show_numbers" to mapOf("type" to "boolean"),
                "calorie_target" to mapOf("type" to listOf("integer", "null")),
                "protein_target_g" to mapOf("type" to listOf("integer", "null")),
            ),
        )
    }
}
