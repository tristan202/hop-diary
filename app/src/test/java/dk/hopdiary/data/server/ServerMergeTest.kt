package dk.hopdiary.data.server

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerMergeTest {
    private fun beer(uid: String, vararg extra: Pair<String, Any>) = ServerBeer(uid = uid, collectionId = 1, name = "Server", rev = 5).let { b ->
        var x = b
        for ((k, v) in extra) x = when (k) {
            "name" -> x.copy(name = v as String); "style" -> x.copy(style = v as String); "dirty" -> x.copy(dirty = v as String)
            "images" -> @Suppress("UNCHECKED_CAST") x.copy(images = v as List<String>)
            "add" -> @Suppress("UNCHECKED_CAST") x.copy(pendingAdd = v as List<String>)
            "remove" -> @Suppress("UNCHECKED_CAST") x.copy(pendingRemove = v as List<String>)
            "id" -> x.copy(id = v as Long); "edits" -> x.copy(edits = v as Int); "delete" -> x.copy(pendingDelete = v as Boolean)
            else -> error(k)
        }
        x
    }
    private fun tasting(uid: String, user: Long, notes: String = "", dirty: String = "") =
        ServerTasting(beerUid = uid, userId = user, collectionId = 1, notes = notes, dirty = dirty, rev = 5)
    private fun pull(beers: List<ServerBeer> = emptyList(), tastings: List<ServerTasting> = emptyList(),
                     deletedBeers: Set<String> = emptySet(), deletedTastings: Set<Pair<String, Long>> = emptySet()) =
        Pull(9, beers, tastings, deletedBeers, deletedTastings)

    @Test fun pullKeepsMyDirtyField() {
        val local = beer("u", "id" to 3L, "name" to "Mit", "dirty" to "name", "edits" to 2)
        val c = ServerMerge.applyPull(listOf(local), emptyList(), pull(listOf(beer("u", "name" to "Andet", "style" to "IPA").copy(rev = 9))))
        val b = c.upsertBeers.single()
        assertEquals("Mit", b.name)
        assertEquals("IPA", b.style)
        assertEquals("name", b.dirty)
        assertEquals(3L, b.id)
        assertEquals(2, b.edits)
        assertEquals(9L, b.rev)
    }

    @Test fun pullTakesCleanFields() {
        val c = ServerMerge.applyPull(listOf(beer("u", "id" to 3L, "name" to "Gammel")), emptyList(), pull(listOf(beer("u", "name" to "Ny"))))
        assertEquals("Ny", c.upsertBeers.single().name)
        assertEquals(3L, c.upsertBeers.single().id)
    }

    @Test fun pullInsertsNewRows() {
        val c = ServerMerge.applyPull(emptyList(), emptyList(), pull(listOf(beer("u")), listOf(tasting("u", 2, "god"))))
        assertEquals(0L, c.upsertBeers.single().id)
        assertEquals("god", c.upsertTastings.single().notes)
    }

    @Test fun pullKeepsPendingImages() {
        val local = beer("u", "images" to listOf("b"), "add" to listOf("b"), "remove" to listOf("a"))
        val c = ServerMerge.applyPull(listOf(local), emptyList(), pull(listOf(beer("u", "images" to listOf("a")))))
        assertEquals(listOf("b"), c.upsertBeers.single().images)
    }

    @Test fun pullKeepsMyDirtyTastingField() {
        val c = ServerMerge.applyPull(emptyList(), listOf(tasting("u", 1, "min", "notes")),
            pull(tastings = listOf(tasting("u", 1, "gammel").copy(rating = 4.0))))
        val t = c.upsertTastings.single()
        assertEquals("min", t.notes)
        assertEquals(4.0, t.rating, 0.0)
    }

    @Test fun deletedOnServerIsRemovedUnlessEdited() {
        val clean = ServerMerge.applyPull(listOf(beer("u")), listOf(tasting("u", 1), tasting("u", 2)), pull(deletedBeers = setOf("u")))
        assertEquals(setOf("u"), clean.deleteBeers)
        assertEquals(setOf("u" to 1L, "u" to 2L), clean.deleteTastings)

        val edited = ServerMerge.applyPull(listOf(beer("u")), listOf(tasting("u", 1, "ny", "notes")), pull(deletedBeers = setOf("u")))
        assertTrue(edited.deleteBeers.isEmpty())
        assertTrue(edited.deleteTastings.isEmpty())

        val tastingGone = ServerMerge.applyPull(emptyList(), listOf(tasting("u", 2), tasting("v", 1, "x", "notes")),
            pull(deletedTastings = setOf("u" to 2L, "v" to 1L)))
        assertEquals(setOf("u" to 2L), tastingGone.deleteTastings)
    }

    @Test fun fullPullDropsCleanRowsTheServerDidNotSend() {
        val c = ServerMerge.applyPull(listOf(beer("u"), beer("v", "dirty" to "name")), listOf(tasting("u", 1), tasting("v", 1, "x", "notes")),
            pull(), full = true)
        assertEquals(setOf("u"), c.deleteBeers)
        assertEquals(setOf("u" to 1L), c.deleteTastings)
    }

    @Test fun ackClearsOnlyUnchangedRows() {
        val now = listOf(beer("a", "dirty" to "name", "edits" to 3, "add" to listOf("x")), beer("b", "dirty" to "name", "edits" to 4))
        val ack = ServerMerge.ackBeers(listOf("a" to 3, "b" to 3), now)
        assertEquals(listOf("a"), ack.clear.map { it.uid })
        assertEquals("", ack.clear[0].dirty)
        assertTrue(ack.clear[0].pendingAdd.isEmpty())
        assertTrue(ack.remove.isEmpty())
    }

    @Test fun ackRemovesSentDeletes() {
        val ack = ServerMerge.ackBeers(listOf("a" to 1), listOf(beer("a", "delete" to true, "edits" to 1)))
        assertEquals(listOf("a"), ack.remove.map { it.uid })
        val t = ServerMerge.ackTastings(listOf(("a" to 1L) to 0), listOf(tasting("a", 1).copy(pendingDelete = true)))
        assertEquals(1, t.remove.size)
    }

    @Test fun rejectedMeansFullPull() {
        assertTrue(ServerMerge.needsFullPull(PushResult(9, listOf(Rejected("u", "has_other_tastings")))))
        assertFalse(ServerMerge.needsFullPull(PushResult(9, emptyList())))
    }

    @Test fun pendingSeesEveryKindOfChange() {
        assertFalse(ServerMerge.pending(listOf(beer("a")), listOf(tasting("a", 1))))
        assertTrue(ServerMerge.pending(listOf(beer("a", "add" to listOf("x"))), emptyList()))
        assertTrue(ServerMerge.pending(emptyList(), listOf(tasting("a", 1).copy(pendingDelete = true))))
    }

    // review I2: a refused delete keeps the beer here instead of waiting for a pull to bring it back
    @Test fun refusedDeleteKeepsTheBeer() {
        val ack = ServerMerge.ackBeers(listOf("a" to 1), listOf(beer("a", "delete" to true, "edits" to 1)), mapOf("a" to "has_other_tastings"))
        assertTrue(ack.remove.isEmpty())
        assertFalse(ack.clear.single().pendingDelete)
    }

    // review I4: a new beer the server refused stays unsent, with my tasting, so nothing vanishes
    @Test fun refusedNewBeerStaysUnsent() {
        val fresh = beer("n", "dirty" to "name", "edits" to 1).copy(rev = 0)
        val ack = ServerMerge.ackBeers(listOf("n" to 1), listOf(fresh), mapOf("n" to "missing_image"))
        assertTrue(ack.clear.isEmpty() && ack.remove.isEmpty())
        val t = tasting("n", 1, dirty = "rating").copy(rev = 0)
        val at = ServerMerge.ackTastings(listOf(("n" to 1L) to 0), listOf(t), keepBeers = setOf("n"))
        assertTrue(at.clear.isEmpty() && at.remove.isEmpty())
    }

    // review C1: a photo the server refuses (or that is gone from the phone) leaves the beer instead of blocking every sync
    @Test fun badPhotosLeaveTheirBeers() {
        val b = beer("a", "images" to listOf("x.jpg", "y.jpg"), "add" to listOf("x.jpg", "y.jpg"), "dirty" to "name")
        val out = ServerMerge.withoutPhotos(listOf(b, beer("c")), setOf("x.jpg"))
        assertEquals(listOf("a"), out.map { it.uid })
        assertEquals(listOf("y.jpg"), out[0].images)
        assertEquals(listOf("y.jpg"), out[0].pendingAdd)
        assertEquals("name", out[0].dirty)
    }
}
