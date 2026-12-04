package dk.hopdiary.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AchievementsTest {
    private fun done(beers: List<Beer>, today: LocalDate = LocalDate.parse("2024-01-01")) =
        achievements(beers, today).filter { it.done }.map { it.id }.toSet()

    @Test fun hasAll41WithOriginalPoints() {
        val all = achievements(emptyList())
        assertEquals(41, all.size)
        assertEquals(41, all.map { it.id }.toSet().size)
        assertEquals(6271, all.sumOf { it.points })
        assertEquals(setOf("ach_application_installed"), done(emptyList()))
    }

    @Test fun countsDistinctCountriesWhateverTheSpelling() {
        val beers = listOf(Beer(country = "DK"), Beer(country = "Danmark"), Beer(country = "denmark"), Beer(country = "Belgien"))
        val countries = achievements(beers).first { it.id == "ach_10_countries" }
        assertEquals(2, countries.progress)
        assertEquals("EU", Continents.of("Tyskland"))
        assertEquals("AU", Continents.of("New Zealand"))
        assertEquals(null, Continents.of("Narnia"))
    }

    @Test fun continentsAndTheWorld() {
        val five = listOf("Danmark", "Japan", "Nigeria", "USA", "Brasilien").map { Beer(country = it) }
        val d = done(five)
        assertTrue("ach_asia_beer" in d && "ach_africa_beer" in d && "ach_south_america_beer" in d)
        assertFalse("ach_world_beers" in d)
        assertEquals(5, achievements(five).first { it.id == "ach_world_beers" }.progress)
        assertTrue("ach_world_beers" in done(five + Beer(country = "Australien")))
    }

    @Test fun ratingsAgeAndCounts() {
        val beers = (1..10).map { Beer(name = "b$it", brewery = "B$it", style = "S${it % 5}", date = "2023-06-15") } +
            Beer(rating = 5.0, date = "2022-12-31") + Beer(rating = 0.5, date = "2023-01-01")
        val d = done(beers)
        assertTrue(listOf("ach_1_beer", "ach_10_beers", "ach_10_breweries", "ach_5_styles", "ach_best_beer", "ach_worst_beer", "ach_12_months").all { it in d })
        assertFalse("ach_18_months" in d)
        assertFalse("ach_50_beers" in d)
        assertFalse("ach_worst_beer" in done(listOf(Beer(rating = 0.0)))) // 0 = not rated
    }
}
