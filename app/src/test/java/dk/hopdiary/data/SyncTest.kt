package dk.hopdiary.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncTest {
    private fun beer(uid: String, updated: Long, id: Long = 0, name: String = uid) = Beer(id = id, uid = uid, updated = updated, name = name, created = 0)

    @Test fun firstSyncToEmptyFileUploadsEverything() {
        val r = Sync.merge(listOf(beer("a", 1, 1)), emptyList(), emptyMap())
        assertTrue(r.fileChanged)
        assertEquals(listOf("a"), r.merged.map { it.uid })
        assertTrue(r.upsert.isEmpty() && r.delete.isEmpty())
    }

    @Test fun nothingChangedMeansNoWrite() {
        val r = Sync.merge(listOf(beer("a", 5, 1)), listOf(beer("a", 5)), mapOf("a" to 1L))
        assertFalse(r.fileChanged)
        assertTrue(r.upsert.isEmpty() && r.delete.isEmpty())
    }

    @Test fun newestEditWinsAndKeepsLocalId() {
        val r = Sync.merge(listOf(beer("a", 5, 7, "old")), listOf(beer("a", 9, name = "new")), mapOf("a" to 5L))
        assertEquals("new", r.upsert.single().name)
        assertEquals(7L, r.upsert.single().id)
        assertEquals(1, r.updated)
        assertFalse(r.fileChanged)

        val mine = Sync.merge(listOf(beer("a", 9, 7, "mine")), listOf(beer("a", 5, name = "theirs")), mapOf("a" to 5L))
        assertTrue(mine.fileChanged)
        assertEquals("mine", mine.merged.single().name)
    }

    @Test fun newBeersFlowBothWays() {
        val r = Sync.merge(listOf(beer("a", 1, 1), beer("mine", 20, 2)), listOf(beer("a", 1), beer("theirs", 20)), mapOf("a" to 1L))
        assertEquals(listOf("theirs"), r.upsert.map { it.uid })
        assertEquals(1, r.added)
        assertTrue(r.fileChanged)
        assertEquals(setOf("a", "mine", "theirs"), r.merged.map { it.uid }.toSet())
    }

    @Test fun deletionsPropagate() {
        // deleted on another phone: in base, gone from the file, not edited here since → delete here
        val there = Sync.merge(listOf(beer("a", 1, 1), beer("b", 1, 2)), listOf(beer("a", 1)), mapOf("a" to 1L, "b" to 1L))
        assertEquals(listOf("b"), there.delete.map { it.uid })
        assertFalse(there.fileChanged)
        // deleted here: in base, still in the file → dropped from the file
        val here = Sync.merge(listOf(beer("a", 1, 1)), listOf(beer("a", 1), beer("b", 1)), mapOf("a" to 1L, "b" to 1L))
        assertTrue(here.fileChanged)
        assertEquals(listOf("a"), here.merged.map { it.uid })
        assertTrue(here.upsert.isEmpty())
        // deleted there but edited here after the last sync → the edit survives
        val edited = Sync.merge(listOf(beer("b", 20, 2)), emptyList(), mapOf("b" to 1L))
        assertTrue(edited.delete.isEmpty())
        assertEquals(listOf("b"), edited.merged.map { it.uid })
        // edited on another phone (whatever its clock says) after it was deleted here → it comes back
        val back = Sync.merge(emptyList(), listOf(beer("b", 0)), mapOf("b" to 1L))
        assertEquals(listOf("b"), back.upsert.map { it.uid })
    }

    @Test fun sameBeerImportedOnTwoPhonesIsNotDuplicated() {
        val r = Sync.merge(listOf(beer("x", 1, 3, "Orval")), listOf(beer("y", 1, name = "Orval")), emptyMap())
        assertEquals(1, r.merged.size)
        assertEquals("y", r.merged.single().uid)
        assertEquals(3L, r.upsert.single().id) // the local beer takes the file's uid
        assertEquals(0, r.added)
    }

    @Test fun fileFromAnOlderAppKeepsOurFlavors() {
        val local = beer("a", 5, 7).copy(tags = "citrus", buyAgain = true)
        val remote = beer("a", 9, name = "edited on a 2.1 phone")
        val r = Sync.merge(listOf(local), listOf(remote), mapOf("a" to 5L), remoteKnowsFlavors = false)
        assertEquals("edited on a 2.1 phone", r.upsert.single().name)
        assertEquals("citrus", r.upsert.single().tags)
        assertEquals(true, r.upsert.single().buyAgain)
        assertEquals("citrus", r.merged.single().tags)
        assertTrue(r.fileChanged) // put the flavors back in the file

        val cleared = Sync.merge(listOf(local), listOf(remote), mapOf("a" to 5L)) // a 2.2 file: an empty value is real
        assertEquals("", cleared.upsert.single().tags)
        assertEquals(null, cleared.upsert.single().buyAgain)
    }

    @Test fun fileFromAnOlderAppKeepsOurOccasion() {
        val local = beer("a", 5, 7).copy(occasion = "lodge", tags = "citrus")
        val remote = beer("a", 9, name = "edited on a 2.4 phone")
        val r = Sync.merge(listOf(local), listOf(remote), mapOf("a" to 5L), remoteKnowsOccasion = false)
        assertEquals("lodge", r.upsert.single().occasion)
        assertEquals("", r.upsert.single().tags) // 2.4 knows flavors: they were cleared there
        assertTrue(r.fileChanged)
        assertEquals("", Sync.merge(listOf(local), listOf(remote), mapOf("a" to 5L)).upsert.single().occasion)
    }
}
