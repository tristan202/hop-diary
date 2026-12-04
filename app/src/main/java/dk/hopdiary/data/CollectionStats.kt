package dk.hopdiary.data

data class Bar(val label: String, val value: Int)

data class CollectionStats(
    val beers: Int,
    val tastings: Int,
    val countries: Int,
    val breweries: Int,
    val avgRating: Double?,
    val perYear: List<Bar>, // every year from first to last, gaps as 0, so the time axis stays honest
    val ratings: List<Bar>, // ½ … 5 stars, rated beers only
    val abv: List<Bar>,
    val topCountries: List<Bar>,
    val topBreweries: List<Bar>,
    val topStyles: List<Bar>,
)

private val ABV_BUCKETS = listOf("< 4" to 4.0, "4–5" to 5.0, "5–6" to 6.0, "6–7" to 7.0, "7–8" to 8.0, "8–10" to 10.0, "10+" to Double.MAX_VALUE)

fun collectionStats(beers: List<Beer>, top: Int = 8): CollectionStats {
    val years = beers.mapNotNull { it.date.take(4).toIntOrNull() }.groupingBy { it }.eachCount()
    val perYear = if (years.isEmpty()) emptyList() else (years.keys.min()..years.keys.max()).map { Bar("$it", years[it] ?: 0) }

    val rated = beers.filter { it.rating > 0 }
    val ratings = (1..10).map { h ->
        val stars = h / 2.0
        Bar(if (h % 2 == 1) "${h / 2}½".removePrefix("0") else "${h / 2}", rated.count { it.rating == stars })
    }
    val abv = ABV_BUCKETS.mapIndexed { i, (label, upper) ->
        val lower = if (i == 0) 0.0 else ABV_BUCKETS[i - 1].second
        Bar(label, beers.count { b -> b.abv != null && b.abv >= lower && b.abv < upper })
    }

    // case-insensitive grouping; the most common spelling becomes the label
    fun topBy(field: (Beer) -> String) = beers.map { field(it).trim() }.filter { it.isNotEmpty() }
        .groupBy { it.lowercase() }.values
        .map { names -> Bar(names.groupingBy { it }.eachCount().maxBy { it.value }.key, names.size) }
        .sortedWith(compareByDescending<Bar> { it.value }.thenBy { it.label })

    val countries = topBy { it.country }
    val breweries = topBy { it.brewery }
    return CollectionStats(
        beers = beers.size,
        tastings = beers.sumOf { it.count },
        countries = countries.size,
        breweries = breweries.size,
        avgRating = rated.map { it.rating }.average().takeUnless { it.isNaN() },
        perYear = perYear,
        ratings = ratings,
        abv = abv,
        topCountries = countries.take(top),
        topBreweries = breweries.take(top),
        topStyles = topBy { it.style }.take(top),
    )
}
