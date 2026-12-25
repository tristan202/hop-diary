package dk.hopdiary.data.server

import dk.hopdiary.data.Beer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    // review I1: what another member changed while my editor was open is not undone by my save
    @Test fun saveKeepsOthersChangesMadeWhileEditing() {
        val opened = form(old, oldT)
        val fresh = old.copy(style = "Trappist", images = listOf("bob.jpg")) // pulled while the editor was open
        val mine = opened.copy(name = "Orval Blonde", rating = 5.0)
        val (row, fields) = ServerRepo.applyBeerEdit(fresh, opened, mine)
        assertEquals(setOf("name"), fields)
        assertEquals("Orval Blonde", row.name)
        assertEquals("Trappist", row.style)
        assertEquals(listOf("bob.jpg"), row.images)
        val t = ServerRepo.applyTastingEdit(oldT.copy(notes = "fra web"), opened, mine)
        assertEquals(setOf("rating"), t.second)
        assertEquals("fra web", t.first.notes)
        assertEquals(5.0, t.first.rating, 0.0)
    }

    @Test fun voteForOtherSendsOnlyRatingAndDate() {
        val v = ServerRepo.vote(null, "u", 2, 7, 4.0, "2026-12-06")
        assertEquals(2L, v.userId)
        assertEquals(7L, v.collectionId)
        assertEquals(4.0, v.rating, 0.0)
        assertEquals("2026-12-06", v.date)
        assertEquals("rating,date", v.dirty)
    }

    @Test fun voteOnExistingKeepsTheirNotes() {
        val theirs = ServerTasting(beerUid = "u", userId = 2, collectionId = 7, rating = 3.0, notes = "deres", date = "2026-11-01", rev = 5, edits = 2)
        val v = ServerRepo.vote(theirs, "u", 2, 7, 4.5, "2026-12-06")
        assertEquals("rating", v.dirty)
        assertEquals("deres", v.notes)
        assertEquals("2026-11-01", v.date)
        assertEquals(4.5, v.rating, 0.0)
        assertEquals(3, v.edits)
        // a vote while their own edit waits to be sent keeps that edit too
        assertEquals("notes,rating", ServerRepo.vote(theirs.copy(dirty = "notes"), "u", 2, 7, 2.0, "2026-12-06").dirty)
    }

    @Test fun voteAfterRemoveKeepsTheServerRow() {
        val removed = ServerTasting(beerUid = "u", userId = 2, collectionId = 7, rating = 3.0, notes = "deres", rev = 5, pendingDelete = true, edits = 4)
        val v = ServerRepo.vote(removed, "u", 2, 7, 4.0, "2026-12-06")
        assertFalse(v.pendingDelete)
        assertEquals(5L, v.rev) // so a later remove is still sent to the server
        assertEquals(5, v.edits)
        assertEquals("rating,date", v.dirty)
        assertEquals("2026-12-06", v.date)
    }

    @Test fun voteTakesItOffTheirWishlistHere() {
        val wish = ServerTasting(beerUid = "u", userId = 2, collectionId = 7, wish = true, rev = 5)
        assertFalse(ServerRepo.vote(wish, "u", 2, 7, 4.0, "2026-12-06").wish) // the server does the same; not sent
    }

    @Test fun removingAVoteKeepsTheRestOfTheirTasting() {
        val withNotes = ServerTasting(beerUid = "u", userId = 2, collectionId = 7, rating = 4.0, notes = "deres", rev = 5, edits = 1)
        val kept = ServerRepo.unvote(withNotes)!!
        assertFalse(kept.pendingDelete)
        assertEquals(0.0, kept.rating, 0.0)
        assertEquals("deres", kept.notes)
        assertEquals("rating", kept.dirty)
        val voteOnly = ServerTasting(beerUid = "u", userId = 2, collectionId = 7, rating = 4.0, date = "2026-12-06", rev = 5, edits = 1)
        assertEquals(true, ServerRepo.unvote(voteOnly)!!.pendingDelete)
        assertEquals(null, ServerRepo.unvote(voteOnly.copy(rev = 0))) // never sent: just dropped here
    }

    @Test fun changingOnlyTagsOrBuyAgainIsOnlyThat() {
        val t = oldT.copy(tags = "citrus,smoky")
        val opened = form(old, t)
        assertEquals("citrus,smoky", opened.tags)
        assertEquals(setOf("tags"), ServerRepo.diffTasting(t, opened.copy(tags = "citrus,smoky,dry")))
        assertEquals(setOf("buy_again"), ServerRepo.diffTasting(t, opened.copy(buyAgain = false)))
        val (row, fields) = ServerRepo.applyTastingEdit(t, opened, opened.copy(buyAgain = true))
        assertEquals(setOf("buy_again"), fields)
        assertEquals(true, row.buyAgain)
    }

    @Test fun unvoteKeepsATastingWithFlavors() {
        val t = ServerTasting(beerUid = "u", userId = 2, collectionId = 1, rating = 3.0, tags = "dry", rev = 5)
        assertEquals(false, ServerRepo.unvote(t)!!.pendingDelete)
    }

    @Test fun occasionIsEditedLikeOtherTastingFields() {
        val t = ServerTasting(beerUid = "u", userId = 1, collectionId = 1, rating = 3.0)
        val opened = Beer(rating = 3.0)
        val (row, fields) = ServerRepo.applyTastingEdit(t, opened, opened.copy(occasion = "lodge"))
        assertEquals(setOf("occasion"), fields)
        assertEquals("lodge", row.occasion)
        assertEquals(setOf("occasion"), ServerRepo.diffTasting(t, opened.copy(occasion = "private")).intersect(setOf("occasion")))
        assertEquals("lodge", ServerRepo.unvote(row)!!.occasion) // not just a vote: the rest is kept
    }
}
