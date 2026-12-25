package dk.hopdiary.data.server

/**
 * Field-level merge of a server pull into the local copy. A field changed here and not yet confirmed ([ServerBeer.dirty])
 * is never overwritten by a pull; everything else takes the server's value. No clock is involved.
 */
object ServerMerge {
    data class Changes(
        val upsertBeers: List<ServerBeer>,
        val upsertTastings: List<ServerTasting>,
        val deleteBeers: Set<String>,
        val deleteTastings: Set<Pair<String, Long>>,
    )

    /** Rows whose unsent changes the server confirmed ([clear], flags reset) and sent deletions to drop ([remove]). */
    data class Ack<T>(val clear: List<T>, val remove: List<T>)

    fun unsent(b: ServerBeer) = b.dirty.isNotEmpty() || b.pendingAdd.isNotEmpty() || b.pendingRemove.isNotEmpty() || b.pendingDelete
    fun unsent(t: ServerTasting) = t.dirty.isNotEmpty() || t.pendingDelete

    fun pending(beers: List<ServerBeer>, tastings: List<ServerTasting>) = beers.any(::unsent) || tastings.any(::unsent)

    /** [full]: the pull was from rev 0, so clean local rows it does not contain are gone from the server. */
    fun applyPull(localBeers: List<ServerBeer>, localTastings: List<ServerTasting>, pull: Pull, full: Boolean = false): Changes {
        val beersByUid = localBeers.associateBy { it.uid }
        val tastingsByKey = localTastings.associateBy { it.beerUid to it.userId }
        val tastingsOf = localTastings.groupBy { it.beerUid }

        val upBeers = pull.beers.map { s -> beersByUid[s.uid]?.let { mergeBeer(it, s) } ?: s }
        val upTastings = pull.tastings.map { s -> tastingsByKey[s.beerUid to s.userId]?.let { mergeTasting(it, s) } ?: s }

        val delBeers = mutableSetOf<String>()
        val delTastings = mutableSetOf<Pair<String, Long>>()
        // a beer deleted elsewhere stays when something on it is still to be sent: the push brings it back ("it rises again")
        fun dropBeer(uid: String) {
            val local = beersByUid[uid]
            val tastings = tastingsOf[uid].orEmpty()
            if ((local != null && unsent(local)) || tastings.any(::unsent)) return
            if (local != null) delBeers += uid
            tastings.forEach { delTastings += it.beerUid to it.userId }
        }
        pull.deletedBeers.forEach(::dropBeer)
        for (key in pull.deletedTastings) tastingsByKey[key]?.takeUnless(::unsent)?.let { delTastings += key }

        if (full) {
            val sentBeers = pull.beers.map { it.uid }.toSet()
            val sentTastings = pull.tastings.map { it.beerUid to it.userId }.toSet()
            localBeers.filter { it.uid !in sentBeers }.forEach { dropBeer(it.uid) }
            localTastings.filter { (it.beerUid to it.userId) !in sentTastings && !unsent(it) }.forEach { delTastings += it.beerUid to it.userId }
        }
        return Changes(upBeers, upTastings, delBeers, delTastings)
    }

    private fun mergeBeer(l: ServerBeer, s: ServerBeer): ServerBeer {
        val d = ServerJson.fields(l.dirty).toSet()
        fun <T> pick(f: String, local: T, server: T) = if (f in d) local else server
        return l.copy(
            name = pick("name", l.name, s.name), brewery = pick("brewery", l.brewery, s.brewery), style = pick("style", l.style, s.style),
            country = pick("country", l.country, s.country), abv = pick("abv", l.abv, s.abv), ibu = pick("ibu", l.ibu, s.ibu),
            blg = pick("blg", l.blg, s.blg), ebc = pick("ebc", l.ebc, s.ebc), bottleSize = pick("bottle_size", l.bottleSize, s.bottleSize),
            barcode = pick("barcode", l.barcode, s.barcode),
            images = (s.images + l.pendingAdd).distinct() - l.pendingRemove.toSet(),
            createdBy = s.createdBy, rev = s.rev,
        )
    }

    private fun mergeTasting(l: ServerTasting, s: ServerTasting): ServerTasting {
        val d = ServerJson.fields(l.dirty).toSet()
        fun <T> pick(f: String, local: T, server: T) = if (f in d) local else server
        return l.copy(
            rating = pick("rating", l.rating, s.rating), notes = pick("notes", l.notes, s.notes), date = pick("date", l.date, s.date),
            place = pick("place", l.place, s.place), lat = pick("lat", l.lat, s.lat), lng = pick("lng", l.lng, s.lng),
            count = pick("count", l.count, s.count), price = pick("price", l.price, s.price),
            currency = pick("currency", l.currency, s.currency), wish = pick("wish", l.wish, s.wish),
            tags = pick("tags", l.tags, s.tags), buyAgain = pick("buy_again", l.buyAgain, s.buyAgain),
            occasion = pick("occasion", l.occasion, s.occasion), rev = s.rev,
        )
    }

    /**
     * [sent]: uid and [ServerBeer.edits] as they were when the push was built. A row edited since keeps its flags.
     * [rejected] (uid → reason): a refused new beer stays unsent, a refused delete keeps the beer; the full pull that
     * follows brings the server's state.
     */
    fun ackBeers(sent: List<Pair<String, Int>>, current: List<ServerBeer>, rejected: Map<String, String> = emptyMap()): Ack<ServerBeer> {
        val edits = sent.toMap()
        val same = current.filter { edits[it.uid] == it.edits && !(it.uid in rejected && it.rev == 0L) }
        val gone = same.filter { it.pendingDelete && it.uid !in rejected }
        return Ack(
            (same - gone.toSet()).map { it.copy(dirty = "", pendingAdd = emptyList(), pendingRemove = emptyList(), pendingDelete = false) },
            gone,
        )
    }

    /** [keepBeers]: refused new beers whose tastings must wait with them. */
    fun ackTastings(sent: List<Pair<Pair<String, Long>, Int>>, current: List<ServerTasting>, keepBeers: Set<String> = emptySet()): Ack<ServerTasting> {
        val edits = sent.toMap()
        val same = current.filter { edits[it.beerUid to it.userId] == it.edits && it.beerUid !in keepBeers }
        return Ack(same.filterNot { it.pendingDelete }.map { it.copy(dirty = "") }, same.filter { it.pendingDelete })
    }

    /** Rows that held any of [bad] photos, without them; the other unsent changes stay. */
    fun withoutPhotos(beers: List<ServerBeer>, bad: Set<String>): List<ServerBeer> =
        beers.filter { b -> b.pendingAdd.any { it in bad } }.map { b -> b.copy(images = b.images - bad, pendingAdd = b.pendingAdd - bad) }

    /** Anything refused: start over from the server's state, so nothing waits here for a change the server will never take. */
    fun needsFullPull(result: PushResult) = result.rejected.isNotEmpty()
}
