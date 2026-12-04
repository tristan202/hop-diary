package dk.hopdiary.data

import java.util.Locale

/**
 * Country → continent, from the old app's CountryCodes resource (228 countries; continents EU, AS, AF, NA, SA, AU, AQ).
 * Beer Library stored the ISO code in "country"; people also type names, so names in several languages are matched too.
 */
object Continents {
    private val byContinent = mapOf(
        "AF" to "AO BF BI BJ BW CD CF CG CI CM CV DJ DZ EG EH ER ET GA GH GM GN GQ GW KE KM LR LS LY MA MG ML MR MU MW MZ NA NE NG RE RW SC SD SL SN SO ST SZ TD TG TN TZ UG ZA ZM ZW",
        "AQ" to "AQ",
        "AS" to "AE AF AM AZ BD BH BN BT CN HK ID IL IN IQ IR JO JP KG KH KP KR KW KZ LA LB LK MM MN MO MV MY NP OM PH PK PS QA SA SG SY TH TJ TL TM TW UZ VN YE",
        "AU" to "AU CK FJ FM GU KI MH NC NR NZ PF PG PW SB TO TV VU WS",
        "EU" to "AD AL AT BA BE BG BY CH CY CZ DE DK EE ES FI FO FR GB GB_ENG GB_NIR GB_SCT GB_WLS GE GG GI GR HR HU IE IM IS IT JE KO LI LT LU LV MC MD ME MK MT NL NO PL PT RO RS RU SE SI SK SM TR UA VA",
        "NA" to "AG AI AN AS AW BB BM BS BZ CA CR CU DM DO GD GL GP GT HN HT JM KN KY LC MQ MS MX NI PA PR SV TC TT US VC VG VI",
        "SA" to "AR BO BR CL CO EC GY PE PY SR UY VE",
    )
    private val continentOf: Map<String, String> = byContinent.flatMap { (c, isos) -> isos.split(' ').map { it to c } }.toMap()

    // "danmark", "denmark", "dänemark", "dania" … → "DK"
    private val isoByName: Map<String, String> by lazy {
        val langs = listOf(Locale.ENGLISH, Locale("da"), Locale.GERMAN, Locale("pl"), Locale.FRENCH, Locale("sv"), Locale("nb"))
        continentOf.keys.flatMap { iso -> langs.map { Locale("", iso).getDisplayCountry(it).lowercase() to iso } }.toMap() +
            mapOf("usa" to "US", "uk" to "GB", "england" to "GB", "skotland" to "GB", "scotland" to "GB", "wales" to "GB", "holland" to "NL")
    }

    /** ISO code for a country as written in the collection, or null if unknown. */
    fun iso(country: String): String? {
        val c = country.trim()
        if (c.length == 2 && c.uppercase() in continentOf) return c.uppercase()
        return isoByName[c.lowercase()]
    }

    /** "EU", "AS", "AF", "NA", "SA", "AU" (Oceania) or "AQ"; null if the country is unknown. */
    fun of(country: String): String? = iso(country)?.let(continentOf::get)
}
