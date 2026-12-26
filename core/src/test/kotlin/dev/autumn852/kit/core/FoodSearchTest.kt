package dev.autumn852.kit.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FoodSearchTest {
    private val db = FoodDb.parse(
        sequenceOf(
            "Apple, raw\t52\t0.3\t14\t0.2\t1 medium=182|1 small=149",
            "Pie, apple\t237\t1.9\t34\t11\t1 piece=125",
            "Pizza, cheese, from restaurant or fast food, thin crust\t280\t12\t30\t12\t1 slice=95",
            "Baby food, apple\t40\t0\t10\t0\t1 jar=113",
            "broken line",
            "Spaghetti with tomato sauce, meatless\t110\t3.5\t20\t1.8\t1 cup=250",
        ),
    )

    @Test fun findsByWordPrefixAndRanksFrontWordsFirst() {
        assertEquals(5, db.size)
        val apple = db.search("apple")
        assertEquals("Apple, raw", apple.first().name)
        assertTrue(apple.last().name.startsWith("Baby food"))
        assertEquals("Pizza, cheese, from restaurant or fast food, thin crust", db.search("chees piz").first().name)
        assertEquals(1, db.search("spaghetti tomato").size)
        assertTrue(db.search("x").isEmpty())
    }

    @Test fun portionMath() {
        val e = db.search("pizza").first().forGrams(95.0 * 2)
        assertEquals(532, e.calories)
        assertEquals("Pizza, cheese, from restaurant or fast food", e.name)
    }

    @Test fun parsesOpenFoodFactsResults() {
        val body = """
            {"count":2,"products":[
              {"product_name":"Greek Yogurt Vanilla","brands":"Chobani, Inc","serving_size":"150 g","serving_quantity":150,
               "nutriments":{"energy-kcal_100g":80,"proteins_100g":8.7,"carbohydrates_100g":9.3,"fat_100g":0}},
              {"product_name":"","nutriments":{"energy-kcal_100g":10}},
              {"product_name":"Mystery bar","nutriments":{"energy_100g":"1674"}}
            ]}
        """.trimIndent()
        val foods = OpenFoodFacts().parse(body)
        assertEquals(2, foods.size)
        assertEquals("Greek Yogurt Vanilla (Chobani)", foods[0].name)
        assertEquals(120, foods[0].forGrams(foods[0].defaultPortion.grams).calories)
        assertEquals(400, foods[1].kcalPer100g.toInt())
    }
}
