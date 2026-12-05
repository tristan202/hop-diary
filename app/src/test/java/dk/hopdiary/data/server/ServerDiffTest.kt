package dk.hopdiary.data.server

import dk.hopdiary.data.Beer
import org.junit.Assert.assertEquals
import org.junit.Test

class ServerDiffTest {
    private val old = ServerBeer(uid = "u", collectionId = 1, name = "Orval", brewery = "Orval", abv = 6.2, bottleSize = "33 cl")
    private val oldT = ServerTasting(beerUid = "u", userId = 1, collectionId = 1, rating = 4.0, notes = "god", count = 1)
    private fun form(b: ServerBeer, t: ServerTasting?) = ServerView.rows(listOf(b), listOfNotNull(t), 1, emptyMap()).single().beer

    @Test fun unchangedFormChangesNothing() {
        assertEquals(emptySet<String>(), ServerRepo.diffBeer(old, form(old, oldT)))
        assertEquals(emptySet<String>(), ServerRepo.diffTasting(oldT, form(old, oldT)))
    }

    @Test fun onlyEditedFields() {
        val edited = form(old, oldT).copy(abv = 6.20, bottleSize = "75 cl", rating = 4.5)
        assertEquals(setOf("bottle_size"), ServerRepo.diffBeer(old, edited))
        assertEquals(setOf("rating"), ServerRepo.diffTasting(oldT, edited))
    }

    @Test fun clearingANumberIsAChange() =
        assertEquals(setOf("abv"), ServerRepo.diffBeer(old, form(old, oldT).copy(abv = null)))

    @Test fun newRowsSendEverything() {
        val b = Beer(name = "Ny")
        assertEquals(ServerImport.BEER_FIELDS.split(',').toSet(), ServerRepo.diffBeer(null, b))
        assertEquals(ServerImport.TASTING_FIELDS.split(',').toSet(), ServerRepo.diffTasting(null, b))
    }

    @Test fun mergeDirtyKeepsOrderAndNoDuplicates() =
        assertEquals("name,abv,notes", ServerRepo.addDirty("name,abv", setOf("abv", "notes")))
}
