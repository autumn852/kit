package dev.autumn852.kit.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.Closeable
import java.io.IOException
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
 *
 * This calls the Messages API over HTTPS directly. The official Java SDK reads its JSON through Kotlin
 * reflection, which breaks in Android release builds, while kotlinx.serialization needs no reflection.
 */
class ClaudeService(
    private val apiKey: String,
    private val model: String = DEFAULT_MODEL,
    /** Only for tests, which point the client at a local fake server. */
    baseUrl: String? = null,
) : Closeable {

    private val endpoint = (baseUrl ?: "https://api.anthropic.com").trimEnd('/') + "/v1/messages"

    private val http = OkHttpClient.Builder()
        .connectTimeout(Duration.ofSeconds(20))
        .readTimeout(Duration.ofSeconds(90))
        .writeTimeout(Duration.ofSeconds(30))
        .callTimeout(Duration.ofSeconds(120))
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    /** The last unexpected error, so the app can log it in full. */
    @Volatile var lastError: Throwable? = null
        private set

    fun estimateMeal(jpeg: ByteArray, note: String?): ClaudeResult<MealEstimate> {
        val text = buildString {
            append("Please estimate this meal for my food log.")
            if (!note.isNullOrBlank()) append(" A note from me about it: ").append(note.trim())
        }
        val content = buildJsonArray {
            add(buildJsonObject {
                put("type", "image")
                putJsonObject("source") {
                    put("type", "base64")
                    put("media_type", "image/jpeg")
                    put("data", Base64.getEncoder().encodeToString(jpeg))
                }
            })
            add(buildJsonObject { put("type", "text"); put("text", text) })
        }
        return call(request(MEAL_SYSTEM, MEAL_SCHEMA, content)) { raw -> json.decodeFromString(MealEstimate.serializer(), raw) }
    }

    /** The same estimate from a description typed in her own words, with no photo. */
    fun estimateMealText(description: String): ClaudeResult<MealEstimate> {
        val text = "Please estimate this meal for my food log. There is no photo; here is what I had: " + description.trim()
        val content = buildJsonArray { add(buildJsonObject { put("type", "text"); put("text", text) }) }
        return call(request(MEAL_SYSTEM, MEAL_SCHEMA, content)) { raw -> json.decodeFromString(MealEstimate.serializer(), raw) }
    }

    /** Reads what she did and for how long, picking from the app's activity list. */
    fun readExercise(text: String): ClaudeResult<ExerciseGuess> {
        val content = buildJsonArray { add(buildJsonObject { put("type", "text"); put("text", text.trim()) }) }
        val schema: Map<String, Any> = mapOf(
            "type" to "object",
            "additionalProperties" to false,
            "required" to listOf("activity", "minutes"),
            "properties" to mapOf(
                "activity" to mapOf("type" to "string", "enum" to Exercises.all.map { it.id }),
                "minutes" to mapOf("type" to "integer"),
            ),
        )
        val system = "You read a short note about physical activity for a self-care app and pick the closest " +
            "activity from this list (id: description): " + Exercises.all.joinToString("; ") { "${it.id}: ${it.label}" } +
            ". minutes is the total time spent; if no time is given, use a typical 30. Housework and errands count."
        return call(request(system, schema, content)) { raw ->
            val o = json.parseToJsonElement(raw).jsonObject
            ExerciseGuess(
                Exercises.byId(o["activity"]?.jsonPrimitive?.contentOrNull ?: "other"),
                (o["minutes"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 30).coerceIn(1, 600),
            )
        }
    }

    /** A tiny request for the Settings test: returns the model's reply or the exact error. */
    fun ping(): ClaudeResult<String> {
        val body = buildJsonObject {
            put("model", model)
            put("max_tokens", 300)
            putJsonArray("messages") {
                add(buildJsonObject { put("role", "user"); put("content", "Reply with the single word OK.") })
            }
            putJsonObject("output_config") { put("effort", "low") }
        }.toString()
        return call(body) { raw -> raw.trim() }.let { r ->
            if (r is ClaudeResult.Failed && lastError != null) ClaudeResult.Failed(r.message + "\n" + lastError.toString()) else r
        }
    }

    fun readGoals(answers: Map<String, String>, foxName: String): ClaudeResult<Goals> {
        val transcript = Onboarding.questions(foxName)
            .filter { answers.containsKey(it.id) && it.id != Onboarding.NUDGES }
            .joinToString("\n\n") { q -> "Q (${q.id}): ${q.prompt}\nA: ${answers.getValue(q.id)}" }
        val content = buildJsonArray { add(buildJsonObject { put("type", "text"); put("text", transcript) }) }
        return call(request(GOALS_SYSTEM, GOALS_SCHEMA, content)) { raw ->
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

    /** The request body: one user turn, structured JSON output, low effort, server-side fallback. */
    private fun request(system: String, schema: Map<String, Any>, content: JsonArray): String = buildJsonObject {
        put("model", model)
        put("max_tokens", 4000)
        put("system", system)
        putJsonArray("messages") {
            add(buildJsonObject { put("role", "user"); put("content", content) })
        }
        putJsonObject("output_config") {
            put("effort", "low")
            putJsonObject("format") {
                put("type", "json_schema")
                put("schema", toJson(schema))
            }
        }
        // If the main model declines, the API retries on a fallback model by itself.
        put("fallbacks", "default")
    }.toString()

    private fun <T> call(body: String, parse: (String) -> T): ClaudeResult<T> {
        var schemaRetried = false
        var attempt = 0
        while (true) {
            attempt++
            val response: JsonObject = when (val r = post(body)) {
                is Posted.Ok -> r.body
                is Posted.Retry -> if (attempt <= MAX_RETRIES) {
                    Thread.sleep(r.waitMillis ?: (1000L shl (attempt - 1)))
                    continue
                } else return ClaudeResult.Failed(r.message)
                is Posted.Fail -> return ClaudeResult.Failed(r.message)
            }
            when (response["stop_reason"]?.jsonPrimitive?.contentOrNull) {
                "end_turn" -> {
                    val raw = response["content"]?.jsonArray
                        ?.mapNotNull { block -> block.jsonObject.takeIf { it["type"]?.jsonPrimitive?.contentOrNull == "text" } }
                        ?.lastOrNull()?.get("text")?.jsonPrimitive?.contentOrNull
                        ?: return ClaudeResult.Failed("Claude sent back an empty answer.")
                    return try {
                        ClaudeResult.Ok(parse(raw))
                    } catch (e: Exception) {
                        lastError = e
                        ClaudeResult.Failed("Claude's answer couldn't be read.")
                    }
                }
                // The output didn't fit the schema. Discard it; one fresh try often works.
                "schema_enforcement_failed" -> if (!schemaRetried) {
                    schemaRetried = true
                    attempt = 0
                } else return ClaudeResult.Failed("Claude's answer couldn't be read.")
                "refusal" -> return ClaudeResult.Failed("Claude couldn't help with this one.")
                else -> return ClaudeResult.Failed("Claude's answer was cut short.")
            }
        }
    }

    private sealed interface Posted {
        data class Ok(val body: JsonObject) : Posted
        data class Retry(val message: String, val waitMillis: Long?) : Posted
        data class Fail(val message: String) : Posted
    }

    private fun post(body: String): Posted {
        val req = Request.Builder()
            .url(endpoint)
            .header("x-api-key", apiKey)
            .header("anthropic-version", API_VERSION)
            .header("anthropic-beta", FALLBACK_BETA)
            .header("content-type", "application/json")
            .post(body.toRequestBody(JSON_TYPE))
            .build()
        return try {
            http.newCall(req).execute().use { res ->
                val text = res.body?.string().orEmpty()
                when (res.code) {
                    200 -> Posted.Ok(json.parseToJsonElement(text).jsonObject)
                    401 -> Posted.Fail("The Claude key wasn't accepted. Check it in Settings.")
                    403 -> Posted.Fail("The Claude key isn't allowed to do this. Check it in Settings.")
                    429 -> Posted.Retry("Claude is busy right now. Try again in a minute.", retryAfter(res.header("retry-after")))
                    408, 409, 500, 502, 503, 504, 529 -> Posted.Retry("Claude couldn't help just now (error ${res.code}). Try again soon.", retryAfter(res.header("retry-after")))
                    else -> {
                        lastError = IOException("HTTP ${res.code}: ${errorMessage(text)}")
                        Posted.Fail("Claude couldn't help just now (error ${res.code}).")
                    }
                }
            }
        } catch (e: IOException) {
            lastError = e
            Posted.Retry("Couldn't reach Claude. Check your connection.", null)
        } catch (e: VirtualMachineError) {
            throw e
        } catch (e: Throwable) {
            // Anything else must never crash the app. The class name helps with fixing it.
            lastError = e
            Posted.Fail("Something went wrong talking to Claude (${e.javaClass.simpleName}).")
        }
    }

    private fun retryAfter(header: String?): Long? =
        header?.toDoubleOrNull()?.let { (it * 1000).toLong().coerceIn(500L, 20_000L) }

    private fun errorMessage(text: String): String = runCatching {
        json.parseToJsonElement(text).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
    }.getOrNull() ?: text.take(200)

    private fun toJson(value: Any?): JsonElement = when (value) {
        null -> JsonNull
        is String -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        is Boolean -> JsonPrimitive(value)
        is Map<*, *> -> JsonObject(value.entries.associate { (k, v) -> k.toString() to toJson(v) })
        is List<*> -> JsonArray(value.map { toJson(it) })
        else -> error("Unsupported schema value: $value")
    }

    override fun close() {
        http.dispatcher.executorService.shutdown()
        http.connectionPool.evictAll()
    }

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
        private const val API_VERSION = "2026-10-21"
        private const val FALLBACK_BETA = "server-side-fallback-2026-07-01"
        private const val MAX_RETRIES = 2
        private val JSON_TYPE = "application/json".toMediaType()

        /** Current Sonnet: plenty for meal photos and goal reading, at about half the cost of Opus. */
        const val DEFAULT_MODEL = "claude-sonnet-5-6"

        private val MEAL_SYSTEM = """
            You estimate nutrition from a photo or a description for a personal, self-care food log.
            Estimate the whole portion that is visible, as eaten. Use the person's note if there is one
            (for example "ate half" or "with ranch").
            Give a short, plain name for the food, at most six words.
            Be neutral and kind: never judge the food or suggest eating less. Just estimate.
            Without a photo, assume typical home or restaurant portions unless the description says otherwise.
            If the photo or description is not food or a drink with calories, set is_food to false, use a short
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
