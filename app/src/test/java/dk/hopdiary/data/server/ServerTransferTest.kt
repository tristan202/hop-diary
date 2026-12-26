package dk.hopdiary.data.server

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The same rules as the web app's transfer.test.js. */
class ServerTransferTest {
    private fun beer(uid: String, name: String = "Pils", images: List<String> = emptyList(), abv: Double? = null, style: String = "") =
        ServerBeer(uid = uid, collectionId = 0, name = name, brewery = "Br", images = images, abv = abv, style = style, rev = 1)
    private fun taste(uid: String, user: Long = 1, rating: Double = 4.0) =
        ServerTasting(beerUid = uid, userId = user, collectionId = 0, rating = rating, notes = "n", date = "2024-01-01", place = "P", occasion = "private", rev = 1)

    /** Two collections (1 = from, 2 = to) that keep what is pushed, like the server. */
    private class Fake(from: Pair<List<ServerBeer>, List<ServerTasting>>, to: Pair<List<ServerBeer>, List<ServerTasting>>) : ServerTransfer.Remote {
        val beers = mutableMapOf(1L to from.first.toMutableList(), 2L to to.first.toMutableList())
        val tastings = mutableMapOf(1L to from.second.toMutableList(), 2L to to.second.toMutableList())
        val photos = mutableListOf<String>()
        val pushes = mutableListOf<Long>()
        var refuse: String? = null
        var onPush: (Long) -> Unit = {}
        var photo: (String) -> Boolean = { true }

        override suspend fun rows(c: Long) = ServerView.rows(beers[c]!!.toList(), tastings[c]!!.toList(), 1, emptyMap())
        override suspend fun photo(from: Long, to: Long, name: String) = photo(name).also { if (it) photos += name }
        override suspend fun push(json: String): List<Rejected> {
            val o = JSONObject(json); val c = o.getLong("collection"); pushes += c
            val bs = o.getJSONArray("beers"); val ts = o.getJSONArray("tastings")
            refuse?.let { r -> return listOf(Rejected(bs.getJSONObject(0).getString("uid"), r)) }
            for (i in 0 until bs.length()) bs.getJSONObject(i).let { b ->
                val uid = b.getString("uid"); val list = beers[c]!!; val at = list.indexOfFirst { it.uid == uid }
                if (b.optBoolean("delete")) { list.removeAt(at); tastings[c]!!.removeAll { it.beerUid == uid } }
                else {
                    val old = list.getOrNull(at) ?: ServerBeer(uid = uid, collectionId = c)
                    val set = b.optJSONObject("set") ?: JSONObject(); val add = b.optJSONArray("images_add")
                    val new = old.copy(name = set.optString("name", old.name), brewery = set.optString("brewery", old.brewery), style = set.optString("style", old.style),
                        abv = if (set.has("abv") && !set.isNull("abv")) set.getDouble("abv") else old.abv,
                        images = old.images + (0 until (add?.length() ?: 0)).map { add!!.getString(it) })
                    if (at < 0) list += new else list[at] = new
                }
            }
            for (i in 0 until ts.length()) ts.getJSONObject(i).let { t ->
                val uid = t.getString("beer_uid"); val s = t.optJSONObject("set")
                assertEquals(1L, t.getLong("user_id"))
                if (t.optBoolean("delete")) tastings[c]!!.removeAll { it.beerUid == uid && it.userId == 1L }
                else tastings[c]!! += ServerTasting(beerUid = uid, userId = 1, collectionId = c, rating = s!!.getDouble("rating"), notes = s.getString("notes"),
                    date = s.getString("date"), place = s.getString("place"), occasion = s.getString("occasion"), rev = 1)
            }
            onPush(c)
            return emptyList()
        }
    }
    private val nothing = emptyList<ServerBeer>() to emptyList<ServerTasting>()
    private fun run(f: Fake, vararg uids: String, move: Boolean = true) = runBlocking { ServerTransfer.run(f, 1, 1, 2, uids.toList(), move) }
    private fun result(done: Int, kept: Int = 0, rejected: Set<String> = emptySet()) = ServerTransfer.Result(done, kept, rejected)

    @Test fun moveTakesBeerTastingAndPhotosAndLeavesNothing() {
        val f = Fake(listOf(beer("x", images = listOf("a"), abv = 5.0)) to listOf(taste("x")), nothing)
        assertEquals(result(1), run(f, "x"))
        assertTrue(f.beers[1]!!.isEmpty())
        val b = f.beers[2]!!.single(); val t = f.tastings[2]!!.single()
        assertNotEquals("x", b.uid)
        assertEquals(listOf("Pils", "Br", 5.0, listOf("a")), listOf(b.name, b.brewery, b.abv, b.images))
        assertEquals(listOf(b.uid, 4.0, "n", "2024-01-01", "P", "private"), listOf(t.beerUid, t.rating, t.notes, t.date, t.place, t.occasion))
        assertEquals(listOf("a"), f.photos)
    }

    @Test fun beerOthersTastedStaysForThem() {
        val f = Fake(listOf(beer("x")) to listOf(taste("x"), taste("x", 2)), nothing)
        run(f, "x")
        assertEquals(1, f.beers[1]!!.size)
        assertEquals(listOf(2L), f.tastings[1]!!.map { it.userId })
        assertEquals(1, f.tastings[2]!!.size)
    }

    @Test fun copyLeavesTheFirstCollectionAlone() {
        val f = Fake(listOf(beer("x")) to listOf(taste("x")), nothing)
        assertEquals(result(1), run(f, "x", move = false))
        assertEquals(listOf(2L), f.pushes)
    }

    @Test fun beerAlreadyThereIsReusedAndOnlyBlanksFilled() {
        val f = Fake(listOf(beer("x", "pils ", listOf("a", "b"), 5.0, "Lager")) to listOf(taste("x")),
            listOf(beer("y", images = listOf("a"), style = "Pilsner")) to listOf(taste("y", 2)))
        run(f, "x")
        val b = f.beers[2]!!.single()
        assertEquals(listOf("y", "Pils", 5.0, "Pilsner", listOf("a", "b")), listOf(b.uid, b.name, b.abv, b.style, b.images))
        assertEquals(listOf("b"), f.photos)
    }

    @Test fun myOtherTastingThereIsNeverOverwritten() {
        val f = Fake(listOf(beer("x")) to listOf(taste("x")), listOf(beer("y")) to listOf(taste("y", rating = 2.0)))
        assertEquals(result(0, 1), run(f, "x"))
        assertTrue(f.pushes.isEmpty())
    }

    @Test fun stoppedMoveIsFinishedByMovingAgain() {
        val f = Fake(listOf(beer("x")) to listOf(taste("x")), nothing)
        run(f, "x", move = false)
        assertEquals(result(1), run(f, "x"))
        assertTrue(f.beers[1]!!.isEmpty())
        assertEquals(1, f.tastings[2]!!.size)
    }

    @Test fun refusedOrChangedBeersAreNotRemoved() {
        val no = Fake(listOf(beer("x")) to listOf(taste("x")), nothing).apply { refuse = "missing_image" }
        assertEquals(result(0, 0, setOf("missing_image")), run(no, "x"))
        assertEquals(1, no.beers[1]!!.size)
        val edited = Fake(listOf(beer("x")) to listOf(taste("x")), nothing)
        edited.onPush = { edited.tastings[1]!![0] = taste("x").copy(rev = 9) }
        assertEquals(result(0, 1), run(edited, "x"))
        assertEquals(1, edited.beers[1]!!.size)
    }

    @Test fun photoFailureStopsBeforeAnythingIsRemovedButALostPhotoIsLeftOut() {
        val down = Fake(listOf(beer("x", images = listOf("a"))) to listOf(taste("x")), nothing).apply { photo = { throw ApiError(500, "server_error") } }
        assertThrows(ApiError::class.java) { run(down, "x") }
        assertTrue(down.pushes.isEmpty())
        val gone = Fake(listOf(beer("x", images = listOf("a"))) to listOf(taste("x")), nothing).apply { photo = { false } }
        assertEquals(result(1), run(gone, "x"))
        assertTrue(gone.beers[2]!!.single().images.isEmpty())
    }

    @Test fun beersIHaveNotTastedAreLeftOut() {
        val f = Fake(listOf(beer("x")) to listOf(taste("x", 2)), nothing)
        assertEquals(result(0), run(f, "x"))
        assertTrue(f.pushes.isEmpty())
    }

    @Test fun sameBeerTwiceBecomesOne() {
        val f = Fake(listOf(beer("x", abv = 5.0), beer("z", abv = 6.0, images = listOf("b"))) to listOf(taste("x"), taste("z")), nothing)
        assertEquals(result(2), run(f, "x", "z"))
        val b = f.beers[2]!!.single()
        assertEquals(listOf(5.0, listOf("b")), listOf(b.abv, b.images))
        assertEquals(1, f.tastings[2]!!.size)
    }
}
