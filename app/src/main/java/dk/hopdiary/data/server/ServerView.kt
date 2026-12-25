package dk.hopdiary.data.server

import dk.hopdiary.data.Beer
import dk.hopdiary.data.Taste

/** Another member's tasting; [name] is null when the member is no longer in the collection. */
data class Other(val name: String?, val tasting: ServerTasting)

/** One beer of a server collection as the screens show it: [beer] is the shared facts plus my own tasting. */
data class ServerRow(
    val beer: Beer,
    val avg: Double?, // over all tastings with a rating
    val n: Int,
    val score: Double?, // the lodge's rating: avg to the nearest half star
    val mine: ServerTasting?,
    val others: List<Other>,
    val source: ServerBeer,
    val tastings: List<ServerTasting>,
)

/** The phone's version of the web app's rows.js. */
object ServerView {
    /** To the nearest half star, halves up: 3.25 → 3.5, 3.75 → 4. */
    fun roundHalf(x: Double): Double = Math.round(x * 2) / 2.0

    private fun avgOf(ts: List<ServerTasting>): Pair<Double?, Int> {
        val r = ts.filterNot { it.wish }.map { it.rating }.filter { it > 0 }
        return (if (r.isEmpty()) null else r.average()) to r.size
    }

    /** "<id>\t<name>" lines of [ServerCollection.members]. */
    fun members(c: ServerCollection?): Map<Long, String> = c?.members.orEmpty().lines().mapNotNull { l ->
        l.split('\t', limit = 2).takeIf { it.size == 2 }?.let { (id, name) -> id.toLongOrNull()?.let { it to name } }
    }.toMap()

    fun rows(beers: List<ServerBeer>, tastings: List<ServerTasting>, meId: Long, members: Map<Long, String>): List<ServerRow> {
        val byBeer = tastings.filterNot { it.pendingDelete }.groupBy { it.beerUid }
        return beers.filterNot { it.pendingDelete }.map { b ->
            val ts = byBeer[b.uid].orEmpty()
            val mine = ts.firstOrNull { it.userId == meId }
            val (avg, n) = avgOf(ts)
            ServerRow(
                beer = project(b, mine), avg = avg, n = n, score = avg?.let(::roundHalf), mine = mine,
                others = ts.filter { it.userId != meId }.sortedBy { it.userId }.map { Other(members[it.userId], it) },
                source = b, tastings = ts,
            )
        }
    }

    private fun project(b: ServerBeer, t: ServerTasting?) = Beer(
        id = b.id, uid = b.uid, name = b.name, brewery = b.brewery, style = b.style, country = b.country,
        abv = b.abv, ibu = b.ibu, blg = b.blg, ebc = b.ebc, bottleSize = b.bottleSize, barcode = b.barcode, images = b.images,
        rating = t?.rating ?: 0.0, date = t?.date.orEmpty(), place = t?.place.orEmpty(), lat = t?.lat, lng = t?.lng,
        count = t?.count ?: 1, price = t?.price, currency = t?.currency.orEmpty(), notes = t?.notes.orEmpty(),
        wish = t?.wish ?: false, tags = t?.tags.orEmpty(), buyAgain = t?.buyAgain, occasion = t?.occasion.orEmpty(), created = 0, updated = 0, // the server sends no creation time (see the plan's "Begreber")
    )

    /** Tastings for the flavor stats: mine, or every member's ([all]); wishes left out. */
    fun tastes(rows: List<ServerRow>, all: Boolean): List<Taste> =
        (if (all) rows.flatMap { it.tastings } else rows.mapNotNull { it.mine }).filterNot { it.wish }.map { Taste(it.tags, it.buyAgain, it.rating) }

    /** Tasted beers for stats, map, calendar and achievements: mine, or the whole collection ([all]). */
    fun tasted(rows: List<ServerRow>, all: Boolean): List<Beer> = rows.mapNotNull { r ->
        if (!all) return@mapNotNull r.beer.takeIf { r.mine != null && !r.mine.wish }
        val ts = r.tastings.filterNot { it.wish }.ifEmpty { return@mapNotNull null }
        val first = ts.minBy { it.date.ifEmpty { "9999" } }
        project(r.source, first).copy(
            rating = avgOf(ts).first?.let(::roundHalf) ?: 0.0, count = ts.sumOf { it.count }, price = null, currency = "", notes = "", wish = false,
        )
    }
}
