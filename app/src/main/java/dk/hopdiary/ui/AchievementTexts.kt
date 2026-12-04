package dk.hopdiary.ui

import android.content.res.Resources
import dk.hopdiary.R
import dk.hopdiary.data.Achievement
import dk.hopdiary.data.Achievement.Kind

class AchievementText(val caption: String, val details: String, val hint: String)

private val CONTINENT_NAMES = listOf(R.string.continent_af, R.string.continent_as, R.string.continent_au,
    R.string.continent_eu, R.string.continent_na, R.string.continent_sa)

// fun facts from the old app, one per achievement
private val HINTS = mapOf(
    "ach_application_installed" to R.string.hint_installed,
    "ach_1_beer" to R.string.hint_1_beer, "ach_10_beers" to R.string.hint_10_beers, "ach_50_beers" to R.string.hint_50_beers,
    "ach_100_beers" to R.string.hint_100_beers, "ach_200_beers" to R.string.hint_200_beers, "ach_500_beers" to R.string.hint_500_beers,
    "ach_1000_beers" to R.string.hint_1000_beers,
    "ach_africa_beer" to R.string.hint_africa, "ach_asia_beer" to R.string.hint_asia, "ach_australia_beer" to R.string.hint_australia,
    "ach_europe_beer" to R.string.hint_europe, "ach_north_america_beer" to R.string.hint_north_america,
    "ach_south_america_beer" to R.string.hint_south_america, "ach_world_beers" to R.string.hint_world,
    "ach_10_countries" to R.string.hint_10_countries, "ach_20_countries" to R.string.hint_20_countries,
    "ach_50_countries" to R.string.hint_50_countries, "ach_100_countries" to R.string.hint_100_countries,
    "ach_150_countries" to R.string.hint_150_countries,
    "ach_10_breweries" to R.string.hint_10_breweries, "ach_20_breweries" to R.string.hint_20_breweries,
    "ach_50_breweries" to R.string.hint_50_breweries, "ach_100_breweries" to R.string.hint_100_breweries,
    "ach_150_breweries" to R.string.hint_150_breweries,
    "ach_best_beer" to R.string.hint_best, "ach_worst_beer" to R.string.hint_worst,
    "ach_5_styles" to R.string.hint_5_styles, "ach_10_styles" to R.string.hint_10_styles, "ach_20_styles" to R.string.hint_20_styles,
    "ach_30_styles" to R.string.hint_prohibition, "ach_40_styles" to R.string.hint_prohibition, "ach_50_styles" to R.string.hint_50_styles,
    "ach_75_styles" to R.string.hint_75_styles, "ach_100_styles" to R.string.hint_100_styles,
    "ach_1_month" to R.string.hint_1_month, "ach_3_months" to R.string.hint_3_months, "ach_6_months" to R.string.hint_6_months,
    "ach_12_months" to R.string.hint_12_months, "ach_18_months" to R.string.hint_18_months, "ach_24_months" to R.string.hint_24_months,
)

fun Achievement.texts(res: Resources): AchievementText {
    fun count(plural: Int) = res.getQuantityString(plural, n, n)
    fun inCollection(plural: Int) = res.getString(R.string.ach_in_collection, count(plural))
    val (caption, details) = when (kind) {
        Kind.INSTALLED -> res.getString(R.string.ach_installed) to res.getString(R.string.ach_installed_details)
        Kind.BEERS -> (if (n == 1) res.getString(R.string.ach_first_beer) else count(R.plurals.beers_count)) to inCollection(R.plurals.beers_count)
        Kind.CONTINENT -> res.getString(CONTINENT_NAMES[n]).let { it to res.getString(R.string.ach_continent_details, it) }
        Kind.WORLD -> res.getString(R.string.ach_world) to res.getString(R.string.ach_world_details)
        Kind.COUNTRIES -> count(R.plurals.countries_count) to inCollection(R.plurals.countries_count)
        Kind.BREWERIES -> count(R.plurals.breweries_count) to inCollection(R.plurals.breweries_count)
        Kind.BEST -> res.getString(R.string.ach_best) to res.getString(R.string.ach_best_details)
        Kind.WORST -> res.getString(R.string.ach_worst) to res.getString(R.string.ach_worst_details)
        Kind.STYLES -> count(R.plurals.styles_count) to inCollection(R.plurals.styles_count)
        Kind.MONTHS -> count(R.plurals.months_count) to res.getString(R.string.ach_age_details, count(R.plurals.months_count))
    }
    return AchievementText(caption, details, res.getString(HINTS.getValue(id)))
}
