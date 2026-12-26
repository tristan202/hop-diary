package dk.hopdiary.data.server

import dk.hopdiary.data.server.ServerRepo.Companion.value
import java.util.UUID

/** Moves or copies my beers from one shared collection to another, by the same rules as the web app's transfer.js. */
object ServerTransfer {
    interface Remote {
        /** The collection as the server has it now. */
        suspend fun rows(c: Long): List<ServerRow>
        /** Puts the photo in [to]; false when the server has lost it already. */
        suspend fun photo(from: Long, to: Long, name: String): Boolean
        suspend fun push(json: String): List<Rejected>
    }

    /** [kept]: my different tasting is already there, or the beer changed meanwhile. */
    data class Result(val done: Int, val kept: Int, val rejected: Set<String>)

    private class There(val uid: String, val beer: ServerBeer?, val filled: Set<String>, val images: List<String>, val mine: ServerTasting?)
    private class Item(val row: ServerRow, val beer: ServerBeer, val tasting: ServerTasting?)

    private val FACTS = ServerImport.BEER_FIELDS.split(',')
    private val TASTING = ServerImport.TASTING_FIELDS.split(',')
    private fun blank(v: Any?) = v == null || v == ""

    /** Copies first and removes only what the server took, so stopping halfway loses nothing: the same move again finishes it. */
    suspend fun run(remote: Remote, me: Long, from: Long, to: Long, uids: List<String>, move: Boolean, size: Int = 50, onProgress: (Int, Int) -> Unit = { _, _ -> }): Result {
        val source = remote.rows(from).associateBy { it.source.uid }
        val target = remote.rows(to).associate { ServerImport.normKey(it.source.name, it.source.brewery) to There(it.source.uid, it.source, emptySet(), it.source.images, it.mine) }.toMutableMap()
        var done = 0; var kept = 0
        val rejected = mutableSetOf<String>()
        val items = mutableListOf<Item>()
        for (uid in uids) {
            val r = source[uid] ?: continue
            val mine = r.mine ?: continue
            val key = ServerImport.normKey(r.source.name, r.source.brewery)
            val there = target[key]
            if (there?.mine != null && TASTING.any { there.mine.value(it) != mine.value(it) }) { kept++; continue }
            val facts = if (there == null) FACTS else FACTS.filter { it !in there.filled && blank(there.beer?.value(it)) && !blank(r.source.value(it)) }
            val images = r.source.images - there?.images.orEmpty().toSet()
            val newUid = there?.uid ?: UUID.randomUUID().toString()
            items += Item(r, r.source.copy(uid = newUid, collectionId = to, dirty = facts.joinToString(","), pendingAdd = images, pendingRemove = emptyList()),
                mine.copy(beerUid = newUid, collectionId = to, dirty = ServerImport.TASTING_FIELDS).takeIf { there?.mine == null })
            // the same beer may be among [uids] twice
            target[key] = There(newUid, there?.beer ?: r.source, there?.filled.orEmpty() + facts.filterNot { blank(r.source.value(it)) }, there?.images.orEmpty() + images, mine)
        }

        var n = 0
        for (batch in items.chunked(size)) {
            // photos first: the server only accepts a beer's photo names once the files are there
            val ready = batch.map { it -> onProgress(++n, items.size); Item(it.row, it.beer.copy(pendingAdd = it.beer.pendingAdd.filter { p -> remote.photo(from, to, p) }), it.tasting) }
            val refused = mutableSetOf<String>()
            suspend fun push(c: Long, beers: List<ServerBeer>, tastings: List<ServerTasting>) {
                if (beers.isEmpty() && tastings.isEmpty()) return
                for (r in remote.push(ServerJson.push(c, beers, tastings))) { rejected += r.reason; refused += r.uid }
            }
            push(to, ready.map { it.beer }.filter { it.dirty.isNotEmpty() || it.pendingAdd.isNotEmpty() }, ready.mapNotNull { it.tasting })
            var ok = ready.filter { it.beer.uid !in refused }
            if (move && ok.isNotEmpty()) {
                // others may have tasted, or I may have edited elsewhere, since the first look
                val now = remote.rows(from).associateBy { it.source.uid }
                val same = ok.filter { i -> now[i.row.source.uid]?.let { it.source.rev == i.row.source.rev && it.mine?.rev == i.row.mine!!.rev } == true }
                kept += ok.size - same.size
                val (shared, alone) = same.partition { now.getValue(it.row.source.uid).others.isNotEmpty() }
                push(from, alone.map { it.row.source.copy(pendingDelete = true) }, shared.map { it.row.mine!!.copy(userId = me, pendingDelete = true) })
                ok = same.filter { it.row.source.uid !in refused }
            }
            done += ok.size
        }
        return Result(done, kept, rejected)
    }
}
