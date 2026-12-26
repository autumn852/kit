package dev.autumn852.kit.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.Duration
import kotlin.math.roundToInt

data class Portion(val label: String, val grams: Double)

/** A food with nutrition per 100 g and the usual portions. */
data class Food(
    val name: String,
    val kcalPer100g: Double,
    val proteinPer100g: Double,
    val carbsPer100g: Double,
    val fatPer100g: Double,
    val portions: List<Portion>,
    val source: String,
) {
    fun forGrams(grams: Double): MealEstimate {
        val f = grams / 100.0
        return MealEstimate(
            isFood = true,
            name = shortName(),
            calories = (kcalPer100g * f).roundToInt(),
            proteinG = (proteinPer100g * f).roundToInt(),
            carbsG = (carbsPer100g * f).roundToInt(),
            fatG = (fatPer100g * f).roundToInt(),
            confidence = "medium",
        )
    }

    /** The first portion, or 100 g when the food lists none. */
    val defaultPortion: Portion get() = portions.firstOrNull() ?: Portion("100 g", 100.0)

    /** USDA names run long ("Pizza, cheese, from restaurant or fast food, thin crust"); keep it readable. */
    fun shortName(): String = name.split(", ").take(3).joinToString(", ").take(60)
}

/**
 * The bundled food list (USDA FNDDS survey foods, public domain), searched in memory. A few thousand
 * foods fit in about a megabyte, and a search takes a few milliseconds even on a low-end phone.
 */
class FoodDb private constructor(private val foods: List<Food>) {
    private val lower = foods.map { it.name.lowercase() }
    private val words = lower.map { n -> n.split(WORD_SPLIT).filter { it.isNotEmpty() } }

    val size: Int get() = foods.size

    fun search(query: String, limit: Int = 8): List<Food> {
        val tokens = query.lowercase().split(WORD_SPLIT).filter { it.length >= 2 }.map { singular(it) }
        if (tokens.isEmpty()) return emptyList()
        val scored = ArrayList<Pair<Int, Int>>()
        for (i in foods.indices) {
            val w = words[i]
            var score = 0
            var ok = true
            for ((ti, t) in tokens.withIndex()) {
                val pos = w.indexOfFirst { it.startsWith(t) || singular(it).startsWith(t) }
                if (pos < 0) { ok = false; break }
                // Words near the front of the name matter most: "Apple, raw" beats "Pie, apple".
                score += pos * 4 + if (ti == 0 && pos == 0) -20 else 0
            }
            if (!ok) continue
            score += w.size * 2 + lower[i].length / 10
            if ("baby food" in lower[i] || "infant formula" in lower[i]) score += 40
            scored += score to i
        }
        scored.sortBy { it.first }
        return scored.asSequence().take(limit).map { foods[it.second] }.toList()
    }

    companion object {
        private val WORD_SPLIT = Regex("[^a-z0-9']+")
        private fun singular(w: String) = if (w.length > 3 && w.endsWith("s") && !w.endsWith("ss")) w.dropLast(1) else w

        /** Parses the tab-separated list made by tools/build_foods.py. Bad lines are skipped. */
        fun parse(lines: Sequence<String>): FoodDb = FoodDb(
            lines.mapNotNull { line ->
                val c = line.split('\t')
                if (c.size < 5) return@mapNotNull null
                Food(
                    name = c[0],
                    kcalPer100g = c[1].toDoubleOrNull() ?: return@mapNotNull null,
                    proteinPer100g = c[2].toDoubleOrNull() ?: 0.0,
                    carbsPer100g = c[3].toDoubleOrNull() ?: 0.0,
                    fatPer100g = c[4].toDoubleOrNull() ?: 0.0,
                    portions = c.getOrNull(5).orEmpty().split('|').mapNotNull { p ->
                        val k = p.lastIndexOf('=')
                        if (k <= 0) null else p.substring(k + 1).toDoubleOrNull()?.let { g -> Portion(p.substring(0, k), g) }
                    },
                    source = "USDA",
                )
            }.toList(),
        )
    }
}

/**
 * Packaged and branded foods from Open Food Facts (open data, no key). Only the search words leave the
 * phone. Any failure just means no online results.
 */
class OpenFoodFacts(private val baseUrl: String = "https://world.openfoodfacts.org") {
    private val http = OkHttpClient.Builder()
        .connectTimeout(Duration.ofSeconds(8))
        .readTimeout(Duration.ofSeconds(10))
        .build()
    private val json = Json { ignoreUnknownKeys = true }

    fun search(query: String, limit: Int = 8): List<Food> = runCatching {
        val url = "$baseUrl/cgi/search.pl".toHttpUrl().newBuilder()
            .addQueryParameter("search_terms", query)
            .addQueryParameter("search_simple", "1")
            .addQueryParameter("action", "process")
            .addQueryParameter("json", "1")
            .addQueryParameter("page_size", "20")
            .addQueryParameter("fields", "product_name,brands,nutriments,serving_size,serving_quantity")
            .build()
        val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        http.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@runCatching emptyList()
            parse(res.body?.string().orEmpty()).take(limit)
        }
    }.getOrDefault(emptyList())

    fun parse(body: String): List<Food> {
        val products = json.parseToJsonElement(body).jsonObject["products"]?.jsonArray ?: return emptyList()
        return products.mapNotNull { el ->
            val p = el as? JsonObject ?: return@mapNotNull null
            val name = p.str("product_name")?.trim().takeUnless { it.isNullOrEmpty() } ?: return@mapNotNull null
            val n = p["nutriments"] as? JsonObject ?: return@mapNotNull null
            val kcal = n.num("energy-kcal_100g") ?: n.num("energy_100g")?.let { it / 4.184 } ?: return@mapNotNull null
            val brand = p.str("brands")?.split(',')?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
            val servingG = p.num("serving_quantity")?.takeIf { it > 0 }
            val servingLabel = p.str("serving_size")?.takeIf { it.isNotBlank() } ?: servingG?.let { "1 serving" }
            Food(
                name = if (brand != null) "$name ($brand)" else name,
                kcalPer100g = kcal,
                proteinPer100g = n.num("proteins_100g") ?: 0.0,
                carbsPer100g = n.num("carbohydrates_100g") ?: 0.0,
                fatPer100g = n.num("fat_100g") ?: 0.0,
                portions = listOfNotNull(servingG?.let { Portion(servingLabel ?: "1 serving", it) }),
                source = "Open Food Facts",
            )
        }.distinctBy { it.name.lowercase() }
    }

    private fun JsonObject.str(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.num(key: String): Double? {
        val v = this[key] as? JsonPrimitive ?: return null
        return v.doubleOrNull ?: v.contentOrNull?.toDoubleOrNull()
    }

    companion object {
        /** A generic name, as Open Food Facts asks apps to identify themselves. No personal details. */
        const val USER_AGENT = "KitFoxCare/0.1 (personal Android app)"
    }
}
