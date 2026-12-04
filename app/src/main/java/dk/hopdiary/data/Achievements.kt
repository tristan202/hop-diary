package dk.hopdiary.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * One of the old Beer Library app's 41 achievements (same ids, goals and points).
 * Texts are string resources, looked up from [kind], [n] and [id] (see ui/AchievementTexts.kt).
 */
data class Achievement(
    val id: String,
    val kind: Kind,
    val n: Int, // the count in the caption, e.g. 10 for "10 beers"; for CONTINENT the index into [CONTINENT_CODES]
    val points: Int,
    val progress: Int,
    val goal: Int,
) {
    enum class Kind { INSTALLED, BEERS, CONTINENT, WORLD, COUNTRIES, BREWERIES, BEST, WORST, STYLES, MONTHS }
    val done get() = progress >= goal
}

/** Old app ids, in the order of [CONTINENT_CODES]. */
val CONTINENT_IDS = listOf("africa", "asia", "australia", "europe", "north_america", "south_america")
val CONTINENT_CODES = listOf("AF", "AS", "AU", "EU", "NA", "SA")

/**
 * Evaluates every achievement for the collection. Rules follow the old app's descriptions:
 * counts of beers, distinct countries/breweries/styles, a beer per continent, ratings, and the age of the
 * collection (months since the earliest beer).
 */
fun achievements(beers: List<Beer>, today: LocalDate = LocalDate.now()): List<Achievement> {
    fun distinct(field: (Beer) -> String) = beers.map { field(it).trim().lowercase() }.filter { it.isNotEmpty() }.toSet().size
    val countries = beers.map { it.country.trim() }.filter { it.isNotEmpty() }.map { Continents.iso(it) ?: it.lowercase() }.toSet().size
    val continents = beers.mapNotNull { Continents.of(it.country) }.toSet()
    val first = beers.minOfOrNull { b ->
        runCatching { LocalDate.parse(b.date) }.getOrNull() ?: Instant.ofEpochMilli(b.created).atZone(ZoneId.systemDefault()).toLocalDate()
    }
    val months = first?.let { ChronoUnit.MONTHS.between(it, today).toInt().coerceAtLeast(0) } ?: 0

    val list = mutableListOf<Achievement>()
    fun add(id: String, kind: Achievement.Kind, n: Int, points: Int, progress: Int, goal: Int = 1) =
        list.add(Achievement("ach_$id", kind, n, points, progress.coerceAtMost(goal), goal))

    add("application_installed", Achievement.Kind.INSTALLED, 0, 100, 1)
    for (n in listOf(1, 10, 50, 100, 200, 500, 1000)) add(if (n == 1) "1_beer" else "${n}_beers", Achievement.Kind.BEERS, n, n, beers.size, n)
    CONTINENT_IDS.forEachIndexed { i, id ->
        add("${id}_beer", Achievement.Kind.CONTINENT, i, 50, if (CONTINENT_CODES[i] in continents) 1 else 0)
    }
    add("world_beers", Achievement.Kind.WORLD, 0, 300, CONTINENT_CODES.count { it in continents }, CONTINENT_CODES.size)
    for ((n, p) in listOf(10 to 20, 20 to 40, 50 to 100, 100 to 200, 150 to 300)) add("${n}_countries", Achievement.Kind.COUNTRIES, n, p, countries, n)
    val breweries = distinct { it.brewery }
    for ((n, p) in listOf(10 to 30, 20 to 60, 50 to 150, 100 to 300, 150 to 450)) add("${n}_breweries", Achievement.Kind.BREWERIES, n, p, breweries, n)
    add("best_beer", Achievement.Kind.BEST, 5, 50, if (beers.any { it.rating >= 5.0 }) 1 else 0)
    // the old app counted 0 stars; here 0 means "not rated", so the lowest rating is ½ star
    add("worst_beer", Achievement.Kind.WORST, 0, 50, if (beers.any { it.rating == 0.5 }) 1 else 0)
    val styles = distinct { it.style }
    for (n in listOf(5, 10, 20, 30, 40, 50, 75, 100)) add("${n}_styles", Achievement.Kind.STYLES, n, n * 4, styles, n)
    for (n in listOf(1, 3, 6, 12, 18, 24)) add(if (n == 1) "1_month" else "${n}_months", Achievement.Kind.MONTHS, n, n * 10, months, n)
    return list
}
