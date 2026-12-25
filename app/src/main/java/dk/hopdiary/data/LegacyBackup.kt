package dk.hopdiary.data

import org.w3c.dom.Element
import java.net.URLDecoder
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The backup format of the old "Beer Library" app (pl.hoper.mariusz.beerlibrary v1.3.3), recovered from its APK
 * (class util.e): `<beers><beer><name>…</name>…</beer></beers>` in `BeerLibrary/Backup/_BeersDatabase.xml`.
 * - text fields are java.net.URLEncoder-encoded; old exports wrote "!@#" for newlines in notes
 * - -1 means "not set"; date is dd-MM-yyyy, dateunix is seconds
 * - older backups used the raw DB column names (imagename, label, bak_text1, bak_text2, bak_real1)
 * Our export writes the same format, so the old app can also read it.
 */
object LegacyBackup {
    const val FILE_NAME = "_BeersDatabase.xml"
    private val legacyDate = DateTimeFormatter.ofPattern("dd-MM-yyyy")

    data class Entry(val beer: Beer, val imageNames: List<String>)

    fun parse(xml: String): List<Entry> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml.trimStart().byteInputStream())
        val nodes = doc.getElementsByTagName("beer")
        return (0 until nodes.length).map { i ->
            val e = nodes.item(i) as Element
            fun get(vararg tags: String) = tags.firstNotNullOfOrNull { t -> e.getElementsByTagName(t).item(0)?.textContent }
            fun text(vararg tags: String) = decode(get(*tags))
            fun num(vararg tags: String) = get(*tags)?.trim()?.toDoubleOrNull()?.takeIf { it > -1 }
            Entry(
                Beer(
                    name = text("name"),
                    brewery = text("brewery", "bak_text2"),
                    style = text("style"),
                    country = get("country").orEmpty(),
                    place = text("place"),
                    rating = num("rating") ?: 0.0,
                    date = toIso(get("date"), get("dateunix", "bak_text1")),
                    abv = num("abv", "bak_real1"),
                    ibu = num("ibu"),
                    blg = num("blg"),
                    ebc = text("ebc"),
                    price = num("price"),
                    currency = text("currency"),
                    bottleSize = text("bottlesize"),
                    count = (get("beerscount")?.trim()?.toDoubleOrNull()?.toInt() ?: 1).coerceAtLeast(1),
                    notes = decode(get("notes")?.replace("!@#", "\n")),
                    barcode = get("barcode")?.trim().orEmpty(),
                    // no -1 sentinel here: negative coordinates are real places
                    lat = get("lat")?.trim()?.toDoubleOrNull(),
                    lng = get("lng")?.trim()?.toDoubleOrNull(),
                ).let { b ->
                    b.copy(
                        uid = get("uid")?.trim()?.takeIf { it.isNotEmpty() } ?: b.uid,
                        updated = get("updated")?.trim()?.toLongOrNull() ?: b.updated,
                        wish = get("wish")?.trim() == "1",
                        tags = get("flavors")?.trim().orEmpty(),
                        buyAgain = when (get("buyagain")?.trim()) { "1" -> true; "0" -> false; else -> null },
                        occasion = get("occasion")?.trim()?.takeIf { it in Beer.OCCASIONS }.orEmpty(),
                    )
                },
                listOfNotNull(get("image1", "imagename"), get("image2", "label"), get("image3"), get("image4"))
                    .filter { it.isNotBlank() }.map { it.substringAfterLast('/') },
            )
        }
    }

    /** False for a file written by Hop Diary before 2.2 (or the old app): it has no flavors, so an empty value there means "unknown". */
    fun knowsFlavors(xml: String) = Regex("<beers\\s[^>]*flavors=").containsMatchIn(xml)

    /** The same for "private or lodge", new after 2.4. */
    fun knowsOccasion(xml: String) = Regex("<beers\\s[^>]*occasion=").containsMatchIn(xml)

    fun write(beers: List<Beer>): String = buildString {
        append("<?xml version='1.0' encoding='UTF-8' standalone='yes' ?><beers flavors=\"1\" occasion=\"1\">")
        for (b in beers) {
            append("<beer>")
            fun tag(t: String, v: String?) { if (!v.isNullOrEmpty()) append("<$t>").append(xmlEscape(v)).append("</$t>") }
            fun num(t: String, v: Double?) = tag(t, v?.toString())
            tag("name", encode(b.name))
            tag("country", b.country)
            tag("notes", encode(b.notes))
            tag("rating", b.rating.toString())
            val date = runCatching { LocalDate.parse(b.date) }.getOrNull()
            tag("date", date?.format(legacyDate))
            b.images.getOrNull(0)?.let { tag("image1", it) }
            tag("place", encode(b.place))
            tag("dateunix", date?.atStartOfDay()?.toEpochSecond(ZoneOffset.UTC)?.toString())
            tag("brewery", encode(b.brewery))
            tag("style", encode(b.style))
            b.images.getOrNull(1)?.let { tag("image2", it) }
            num("abv", b.abv); num("ibu", b.ibu); num("blg", b.blg)
            tag("ebc", encode(b.ebc))
            num("price", b.price)
            tag("currency", encode(b.currency))
            b.images.getOrNull(2)?.let { tag("image3", it) }
            b.images.getOrNull(3)?.let { tag("image4", it) }
            tag("bottlesize", encode(b.bottleSize))
            tag("beerscount", b.count.toString())
            tag("barcode", b.barcode) // ours (barcode, lat, lng, uid, updated); the old app reads only the tags it knows
            num("lat", b.lat); num("lng", b.lng)
            tag("uid", b.uid); tag("updated", b.updated.toString())
            if (b.wish) tag("wish", "1")
            tag("flavors", b.tags); b.buyAgain?.let { tag("buyagain", if (it) "1" else "0") }
            tag("occasion", b.occasion)
            append("</beer>")
        }
        append("</beers>")
    }

    private fun decode(s: String?) = if (s.isNullOrEmpty()) "" else runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)
    private fun encode(s: String) = if (s.isEmpty()) "" else URLEncoder.encode(s, "UTF-8")
    private fun xmlEscape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun toIso(ddMMyyyy: String?, unixSeconds: String?): String =
        runCatching { LocalDate.parse(ddMMyyyy!!.trim(), DateTimeFormatter.ofPattern("d-M-yyyy")).toString() }.getOrNull()
            ?: unixSeconds?.trim()?.toLongOrNull()?.takeIf { it > 0 }
                ?.let { Instant.ofEpochSecond(it).atZone(ZoneOffset.UTC).toLocalDate().toString() }
            ?: ""
}
