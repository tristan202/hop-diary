package dk.hopdiary.data.server

import dk.hopdiary.data.Beer
import dk.hopdiary.data.LegacyBackup
import java.time.LocalDate
import java.util.UUID

/**
 * A Beer Library backup (or the phone's own collection) into a shared collection, by the same rule as the web app:
 * match on name + brewery, add only the importer's own tasting, leave an existing beer's shared facts alone,
 * except that one without photos gets the backup's.
 */
object ServerImport {
    /** [images]: backup file names to upload and add; for new beers and those without photos. */
    data class Item(val uid: String, val isNew: Boolean, val beer: ServerBeer?, val tasting: ServerTasting?, val images: List<String>)
    data class Plan(val items: List<Item>, val newBeers: Int, val matched: Int, val tastings: Int)

    const val BEER_FIELDS = "name,brewery,style,country,abv,ibu,blg,ebc,bottle_size,barcode"
    const val TASTING_FIELDS = "rating,notes,date,place,lat,lng,count,price,currency,wish,tags,buy_again,occasion"

    fun normKey(name: String, brewery: String) =
        listOf(name, brewery).joinToString("|") { it.trim().replace(Regex("\\s+"), " ").lowercase() }

    /** The phone's own beers in the import's shape, so the first upload uses the same plan as a file. */
    fun localEntries(beers: List<Beer>) = beers.map { LegacyBackup.Entry(it, it.images) }

    fun plan(entries: List<LegacyBackup.Entry>, rows: List<ServerRow>, meId: Long, collectionId: Long, newUid: () -> String = { UUID.randomUUID().toString() }): Plan {
        val existing = rows.associateBy { normKey(it.beer.name, it.beer.brewery) }
        val items = mutableListOf<Item>()
        var newBeers = 0; var matched = 0; var tastings = 0
        for ((key, group) in entries.groupBy { normKey(it.beer.name, it.beer.brewery) }) {
            // the same beer several times: one tasting, from the earliest date, with the counts added up
            val first = group.minBy { it.beer.date.ifEmpty { "9999" } }.beer
            val count = group.sumOf { it.beer.count.coerceAtLeast(1) }
            val images = group.flatMap { it.imageNames }.distinct()
            val row = existing[key]
            val item = if (row != null) {
                matched++
                val mine = row.mine ?: row.tastings.firstOrNull { it.userId == meId }
                Item(row.beer.uid, false, null, if (mine == null) tasting(first, count, row.beer.uid, meId, collectionId) else null,
                    if (row.beer.images.isEmpty()) images else emptyList())
            } else {
                newBeers++
                val uid = newUid()
                Item(uid, true, shared(first, uid, collectionId), tasting(first, count, uid, meId, collectionId), images)
            }
            if (item.tasting != null) tastings++
            items += item
        }
        return Plan(items, newBeers, matched, tastings)
    }

    // values the server would refuse are made valid, so one odd row cannot stop the whole import
    private fun cut(s: String, n: Int) = s.trim().let { t -> if (t.codePointCount(0, t.length) <= n) t else t.substring(0, t.offsetByCodePoints(0, n)) }
    private fun Double?.finite() = this?.takeIf { it.isFinite() }
    private fun Double?.within(lim: Double) = finite()?.takeIf { kotlin.math.abs(it) <= lim }
    private fun isoOrEmpty(d: String) = d.takeIf { Regex("\\d{4}-\\d{2}-\\d{2}").matches(it) && runCatching { LocalDate.parse(it) }.isSuccess }.orEmpty()

    private fun shared(b: Beer, uid: String, c: Long) = clean(ServerBeer(
        uid = uid, collectionId = c, name = b.name, brewery = b.brewery, style = b.style, country = b.country, abv = b.abv, ibu = b.ibu,
        blg = b.blg, ebc = b.ebc, bottleSize = b.bottleSize, barcode = b.barcode, dirty = BEER_FIELDS, edits = 1,
    ))

    private fun tasting(b: Beer, count: Int, uid: String, me: Long, c: Long) = clean(ServerTasting(
        beerUid = uid, userId = me, collectionId = c, rating = b.rating, notes = b.notes, date = b.date, place = b.place, lat = b.lat,
        lng = b.lng, count = count, price = b.price, currency = b.currency, wish = b.wish, tags = b.tags, buyAgain = b.buyAgain, occasion = b.occasion,
        dirty = TASTING_FIELDS, edits = 1,
    ))

    /** The shared facts within the server's limits (server/lib/sync.php clean_value). */
    fun clean(b: ServerBeer) = b.copy(
        name = cut(b.name, 200), brewery = cut(b.brewery, 200), style = cut(b.style, 100), country = cut(b.country, 100),
        abv = b.abv.finite(), ibu = b.ibu.finite(), blg = b.blg.finite(), ebc = cut(b.ebc, 50), bottleSize = cut(b.bottleSize, 50),
        barcode = b.barcode.trim().takeIf { Regex("\\d{1,20}").matches(it) }.orEmpty(),
    )

    /** A tasting within the server's limits. */
    fun clean(t: ServerTasting) = t.copy(
        rating = (Math.round((t.rating.takeIf { it.isFinite() } ?: 0.0) * 2) / 2.0).coerceIn(0.0, 5.0),
        notes = t.notes.let { if (it.codePointCount(0, it.length) <= 10000) it else it.substring(0, it.offsetByCodePoints(0, 10000)) },
        date = isoOrEmpty(t.date), place = cut(t.place, 200), lat = t.lat.within(90.0), lng = t.lng.within(180.0),
        count = t.count.coerceIn(1, 100000), price = t.price.finite(), currency = cut(t.currency, 10), tags = cut(t.tags, 500),
    )
}
