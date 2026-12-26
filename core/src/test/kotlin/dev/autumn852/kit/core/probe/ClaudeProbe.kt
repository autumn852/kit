package dev.autumn852.kit.core.probe

import com.sun.net.httpserver.HttpServer
import dev.autumn852.kit.core.ClaudeResult
import dev.autumn852.kit.core.ClaudeService
import dev.autumn852.kit.core.Onboarding
import java.net.InetSocketAddress
import kotlin.system.exitProcess

/**
 * Runs both Claude calls against a local fake API. CI runs this after shrinking the code with R8 and the
 * app's rules, which is how the release build is made, so a reflection or JSON problem shows up there
 * instead of on Dawn's phone.
 */
object ClaudeProbe {
    private fun message(text: String) = """
        {"id":"msg_probe","type":"message","role":"assistant","model":"claude-sonnet-5-6",
         "content":[{"type":"text","text":${quote(text)}}],
         "stop_reason":"end_turn","stop_sequence":null,
         "usage":{"input_tokens":12,"output_tokens":34,"cache_creation_input_tokens":0,"cache_read_input_tokens":0}}
    """.trimIndent()

    private fun quote(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    private const val MEAL = """{"is_food":true,"name":"Probe toast","calories":210,"protein_g":7,"carbs_g":30,"fat_g":6,"confidence":"medium"}"""
    private const val GOALS = """{"meals_per_day":3,"snacks":true,"water_glasses":7,"rest_breaks":2,"move_times":1,"show_numbers":true}"""

    /** Returns null when everything worked, otherwise what went wrong. */
    fun run(): String? {
        val bodies = mutableListOf<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { ex ->
            val body = ex.requestBody.readBytes().decodeToString()
            bodies += body
            val reply = message(if ("meals_per_day" in body) GOALS else MEAL).toByteArray()
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, reply.size.toLong())
            ex.responseBody.use { it.write(reply) }
        }
        server.start()
        try {
            ClaudeService("sk-ant-probe", baseUrl = "http://127.0.0.1:${server.address.port}").use { c ->
                when (val r = c.estimateMeal(byteArrayOf(1, 2, 3, 4), "probe note")) {
                    is ClaudeResult.Ok -> if (r.value.name != "Probe toast" || r.value.calories != 210) return "meal parsed wrong: ${r.value}"
                    is ClaudeResult.Failed -> return "meal failed: ${r.message}\n" + (c.lastError?.stackTraceToString() ?: "")
                }
                val answers = Onboarding.questions("Maple").associate { it.id to "I'd like three meals and some water, written in my own words" }
                when (val r = c.readGoals(answers, "Maple")) {
                    is ClaudeResult.Ok -> if (r.value.waterGlasses != 7) return "goals parsed wrong: ${r.value}"
                    is ClaudeResult.Failed -> return "goals failed: ${r.message}\n" + (c.lastError?.stackTraceToString() ?: "")
                }
            }
            val first = bodies.firstOrNull() ?: return "the fake server got no request"
            for (needle in listOf("\"output_config\"", "\"effort\":\"low\"", "\"fallbacks\"", "\"image\"", "claude-sonnet-5-6")) {
                if (needle !in first) return "request is missing $needle: ${first.take(600)}"
            }
            return null
        } finally {
            server.stop(0)
        }
    }

    @JvmStatic
    fun main(args: Array<String>) {
        val problem = run()
        if (problem == null) {
            println("PROBE OK: both Claude calls worked")
        } else {
            System.err.println("PROBE FAILED: $problem")
            exitProcess(1)
        }
    }
}
