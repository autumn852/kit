package dev.autumn852.kit.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class ExportEvent(
    val kind: String,
    val time: String,
    val foodName: String? = null,
    val calories: Int? = null,
    val proteinG: Int? = null,
    val carbsG: Int? = null,
    val fatG: Int? = null,
    val note: String? = null,
)

@Serializable
data class ExportWeight(val time: String, val lb: Double)

@Serializable
data class ExportBundle(
    val app: String = "Kit",
    val formatVersion: Int = 1,
    val exportedAt: String,
    val foxName: String,
    val goals: Goals,
    val warmth: Int,
    val events: List<ExportEvent>,
    val weights: List<ExportWeight> = emptyList(),
)

object ExportJson {
    val json = Json { prettyPrint = true; encodeDefaults = true }
    fun encode(bundle: ExportBundle): String = json.encodeToString(ExportBundle.serializer(), bundle)
}
