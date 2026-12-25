package dk.hopdiary.data

/**
 * Three-way merge of this phone's beers with the shared sync file.
 * [base] is uid → [Beer.updated] as of the last sync, so "missing on one side" can be told apart:
 * in base and untouched since → it was deleted there; otherwise it is new or edited here and is kept.
 * Comparing with base (not with a clock) keeps phones with skewed clocks honest. Edits: the newest [Beer.updated] wins.
 */
object Sync {
    data class Result(
        val upsert: List<Beer>, // to write locally (keeps the local id when the beer exists here)
        val delete: List<Beer>, // local beers deleted on another phone
        val merged: List<Beer>, // the collection after the merge, as it should be in the file
        val fileChanged: Boolean, // the file must be rewritten
    ) {
        val added get() = upsert.count { it.id == 0L }
        val updated get() = upsert.size - added
    }

    /** [remoteKnowsFlavors] / [remoteKnowsOccasion] false: the file was written by an app without them; an edit from there keeps ours. */
    fun merge(local: List<Beer>, remote: List<Beer>, base: Map<String, Long>, remoteKnowsFlavors: Boolean = true, remoteKnowsOccasion: Boolean = true): Result {
        val upsert = mutableListOf<Beer>()
        val delete = mutableListOf<Beer>()
        val merged = mutableListOf<Beer>()
        var fileChanged = false
        val localByUid = local.associateBy { it.uid }
        val remoteByUid = remote.associateBy { it.uid }

        // Beers that are new on both sides but are the same beer (e.g. both phones imported the same Beer Library
        // backup, or the file predates uids) are paired by name + brewery + date instead of being duplicated.
        val onlyLocal = local.filter { it.uid !in remoteByUid && it.uid !in base }.groupBy { it.dupKey }.mapValues { it.value.toMutableList() }
        val paired = HashMap<String, Beer>() // remote uid → local beer
        for (r in remote) if (r.uid !in localByUid && r.uid !in base) onlyLocal[r.dupKey]?.removeFirstOrNull()?.let { paired[r.uid] = it }
        val pairedLocal = paired.values.map { it.uid }.toSet()

        for (r in remote) {
            val l = localByUid[r.uid] ?: paired[r.uid]
            when {
                l == null && base[r.uid] == r.updated -> fileChanged = true // deleted here
                l == null -> { upsert += r.copy(id = 0); merged += r }
                r.updated > l.updated || (l.uid != r.uid && r.updated == l.updated) -> {
                    val w = r.let { if (remoteKnowsFlavors) it else it.copy(tags = l.tags, buyAgain = l.buyAgain) }
                        .let { if (remoteKnowsOccasion) it else it.copy(occasion = l.occasion) }
                    if (w != r) fileChanged = true
                    upsert += w.copy(id = l.id); merged += w
                }
                else -> {
                    if (l.uid != r.uid) upsert += l.copy(uid = r.uid) // adopt the file's uid for a paired beer
                    if (l.updated > r.updated) fileChanged = true
                    merged += l.copy(uid = r.uid)
                }
            }
        }
        for (l in local) {
            if (l.uid in remoteByUid || l.uid in pairedLocal) continue
            if (base[l.uid] == l.updated) delete += l // deleted on another phone
            else { merged += l; fileChanged = true }
        }
        return Result(upsert, delete, merged, fileChanged)
    }
}
