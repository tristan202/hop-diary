package dk.hopdiary.data.server

import dk.hopdiary.data.Beer
import dk.hopdiary.data.LegacyBackup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerViewTest {
    private val members = mapOf(1L to "Lord Allan", 2L to "Lord Puddi")
    private fun beer(uid: String, name: String = uid, brewery: String = "B") = ServerBeer(id = uid.hashCode().toLong(), uid = uid, collectionId = 1, name = name, brewery = brewery)
    private fun t(uid: String, user: Long, rating: Double = 0.0, date: String = "", wish: Boolean = false, count: Int = 1) =
        ServerTasting(beerUid = uid, userId = user, collectionId = 1, rating = rating, date = date, wish = wish, count = count)

    @Test fun rowShowsAverageAndMine() {
        val r = ServerView.rows(listOf(beer("u")), listOf(t("u", 1, 4.0), t("u", 2, 3.0)), meId = 1, members = members).single()
        assertEquals(3.5, r.avg!!, 0.0)
        assertEquals(2, r.n)
        assertEquals(4.0, r.beer.rating, 0.0)
        assertEquals("u", r.beer.uid)
        assertEquals(r.source.id, r.beer.id)
        assertEquals(listOf("Lord Puddi"), r.others.map { it.name })
    }

    @Test fun scoreIsRoundedAverage() {
        val r = ServerView.rows(listOf(beer("u")), listOf(t("u", 1, 4.0), t("u", 2, 3.0), t("u", 3, 3.0)), 1, members).single()
        assertEquals(3.5, r.score!!, 0.0) // 3.33
        assertNull(ServerView.rows(listOf(beer("u")), emptyList(), 1, members).single().score)
        assertEquals(listOf(3.5, 3.5, 4.0, 1.0), listOf(3.25, 3.74, 3.75, 1.0).map(ServerView::roundHalf))
    }

    @Test fun wishesDoNotCountInTheScore() {
        val r = ServerView.rows(listOf(beer("u")), listOf(t("u", 1, 4.0), t("u", 2, 1.0).copy(wish = true)), 1, members).single()
        assertEquals(4.0, r.score!!, 0.0)
        assertEquals(1, r.n)
    }

    @Test fun beerWithoutMyTasting() {
        val r = ServerView.rows(listOf(beer("u")), listOf(t("u", 2, 3.0)), 1, members).single()
        assertNull(r.mine)
        assertEquals(0.0, r.beer.rating, 0.0)
        assertFalse(r.beer.wish)
        assertNull(ServerView.rows(listOf(beer("u")), emptyList(), 1, members).single().avg)
    }

    @Test fun wishIsMine() {
        val rows = ServerView.rows(listOf(beer("u"), beer("v")), listOf(t("u", 1, wish = true), t("v", 2, wish = true)), 1, members)
        assertTrue(rows.first { it.beer.uid == "u" }.beer.wish)
        assertFalse(rows.first { it.beer.uid == "v" }.beer.wish)
    }

    @Test fun pendingDeleteIsHidden() {
        val rows = ServerView.rows(listOf(beer("u").copy(pendingDelete = true), beer("v")),
            listOf(t("v", 1, 4.0).copy(pendingDelete = true), t("v", 2, 2.0)), 1, members)
        assertEquals(listOf("v"), rows.map { it.beer.uid })
        assertNull(rows[0].mine)
        assertEquals(2.0, rows[0].avg!!, 0.0)
    }

    @Test fun mineScopeLeavesOutWishesAndOthers() {
        val rows = ServerView.rows(listOf(beer("u"), beer("v"), beer("w")), listOf(t("u", 1, 4.0, "2024-01-01"), t("v", 1, wish = true), t("w", 2, 3.0)), 1, members)
        assertEquals(listOf("u"), ServerView.tasted(rows, all = false).map { it.uid })
    }

    @Test fun allScopeUsesEarliestDate() {
        val rows = ServerView.rows(listOf(beer("u")), listOf(t("u", 1, 4.0, "2024-05-01", count = 2), t("u", 2, 3.0, "2023-01-01")), 1, members)
        val b = ServerView.tasted(rows, all = true).single()
        assertEquals("2023-01-01", b.date)
        assertEquals(3, b.count)
        assertEquals(3.5, b.rating, 0.0)
    }

    private fun entry(name: String, brewery: String, rating: Double = 0.0, date: String = "", images: List<String> = emptyList(), count: Int = 1) =
        LegacyBackup.Entry(Beer(name = name, brewery = brewery, rating = rating, date = date, count = count), images)

    @Test fun importMatchesAndSkipsMine() {
        val rows = ServerView.rows(listOf(beer("x", "Hoptimist", "Mikkeller"), beer("y", "Orval", "Orval")), listOf(t("y", 1, 5.0)), 1, members)
        val p = ServerImport.plan(listOf(entry(" hoptimist ", "MIKKELLER", 4.0), entry("Orval", "Orval", 2.0), entry("Pils", "")), rows, meId = 1, collectionId = 1)
        assertEquals(1, p.newBeers)
        assertEquals(2, p.matched)
        assertEquals(2, p.tastings) // Hoptimist (matched, no tasting of mine) and Pils (new); Orval already has mine
        val x = p.items.first { it.uid == "x" }
        assertFalse(x.isNew)
        assertNull(x.beer)
        assertEquals(4.0, x.tasting!!.rating, 0.0)
        assertTrue("rating" in x.tasting!!.dirty.split(','))
        assertNull(p.items.first { it.uid == "y" }.tasting)
        val pils = p.items.first { it.isNew }
        assertEquals("Pils", pils.beer!!.name)
        assertTrue("bottle_size" in pils.beer!!.dirty.split(','))
    }

    @Test fun importTwiceAddsNothing() {
        val entries = listOf(entry("A", "B", 3.0), entry("C", "D"))
        val first = ServerImport.plan(entries, emptyList(), 1, 1)
        val rows = ServerView.rows(first.items.map { it.beer!! }, first.items.map { it.tasting!! }, 1, members)
        val again = ServerImport.plan(entries, rows, 1, 1)
        assertEquals(0, again.newBeers)
        assertEquals(0, again.tastings)
    }

    @Test fun sameBeerTwiceBecomesOneTasting() {
        val p = ServerImport.plan(listOf(entry("A", "B", 3.0, "2024-02-01", count = 2), entry("a", "b", 4.0, "2023-01-01")), emptyList(), 1, 1)
        val item = p.items.single()
        assertEquals("2023-01-01", item.tasting!!.date)
        assertEquals(4.0, item.tasting!!.rating, 0.0)
        assertEquals(3, item.tasting!!.count)
    }

    @Test fun importGivesPhotosToNewBeersAndThoseWithout() {
        val rows = ServerView.rows(listOf(beer("x", "A", "B").copy(images = listOf("mine.jpg")), beer("y", "E", "F")), emptyList(), 1, members)
        val p = ServerImport.plan(listOf(entry("A", "B", images = listOf("old.jpg")), entry("E", "F", images = listOf("late.jpg")),
            entry("C", "D", images = listOf("new.jpg"))), rows, 1, 1)
        assertEquals(emptyList<String>(), p.items.first { it.uid == "x" }.images)
        assertEquals(listOf("late.jpg"), p.items.first { it.uid == "y" }.images)
        assertNull(p.items.first { it.uid == "y" }.beer) // its facts are left alone
        assertEquals(listOf("new.jpg"), p.items.first { it.isNew }.images)
    }

    @Test fun importMakesValuesValid() {
        val b = Beer(name = "x".repeat(300), brewery = "", rating = 3.7, date = "2023-02-30", count = 0, barcode = "12-34", lat = 95.0)
        val item = ServerImport.plan(listOf(LegacyBackup.Entry(b, emptyList())), emptyList(), 1, 1).items.single()
        assertEquals(200, item.beer!!.name.length)
        assertEquals(3.5, item.tasting!!.rating, 0.0)
        assertEquals("", item.tasting!!.date)
        assertEquals(1, item.tasting!!.count)
        assertEquals("", item.beer!!.barcode)
        assertNull(item.tasting!!.lat)
    }

    @Test fun normKeyIgnoresCaseAndSpacing() = assertEquals(ServerImport.normKey("  Hop  Tist ", "MIKKELLER"), ServerImport.normKey("hop tist", "mikkeller"))

    @Test fun localEntriesFeedThePlanWithPhotos() {
        val local = listOf(Beer(name = "Orval", brewery = "Orval", rating = 4.0, images = listOf("a.jpg")), Beer(name = "Duvel", brewery = "Duvel", wish = true))
        val e = ServerImport.localEntries(local)
        assertEquals(listOf("a.jpg"), e[0].imageNames)
        assertEquals("Orval", e[0].beer.name)
        val p = ServerImport.plan(e, emptyList(), meId = 1, collectionId = 7, newUid = { java.util.UUID.randomUUID().toString() })
        assertEquals(2, p.newBeers)
        assertEquals(listOf("a.jpg"), p.items.first { it.beer!!.name == "Orval" }.images)
        assertTrue(p.items.first { it.beer!!.name == "Duvel" }.tasting!!.wish)
    }

    // review C1: what the editor saves is made to fit the server's limits, so one value cannot block the collection's sync
    @Test fun savedValuesFitTheServer() {
        val b = ServerImport.clean(ServerBeer(uid = "u", collectionId = 1, name = " Øl ", style = "x".repeat(150), abv = Double.POSITIVE_INFINITY, barcode = "12ab"))
        assertEquals("Øl", b.name)
        assertEquals(100, b.style.length)
        assertNull(b.abv)
        assertEquals("", b.barcode)
        val t = ServerImport.clean(ServerTasting(beerUid = "u", userId = 1, collectionId = 1, currency = "Danish kroner", count = 0, rating = 7.0, price = Double.NaN))
        assertEquals("Danish kro", t.currency)
        assertEquals(1, t.count)
        assertEquals(5.0, t.rating, 0.0)
        assertNull(t.price)
    }

    @Test fun tastesAreMineOrEveryMembersWithoutWishes() {
        val b1 = ServerBeer(uid = "a", collectionId = 1, name = "A")
        val b2 = ServerBeer(uid = "b", collectionId = 1, name = "B")
        val ts = listOf(
            ServerTasting(beerUid = "a", userId = 1, collectionId = 1, rating = 4.0, tags = "citrus", buyAgain = true),
            ServerTasting(beerUid = "a", userId = 2, collectionId = 1, rating = 3.0, tags = "dry"),
            ServerTasting(beerUid = "b", userId = 1, collectionId = 1, wish = true, tags = "sour"),
        )
        val rows = ServerView.rows(listOf(b1, b2), ts, 1, emptyMap())
        assertEquals(listOf(dk.hopdiary.data.Taste("citrus", true, 4.0)), ServerView.tastes(rows, all = false))
        assertEquals(listOf("citrus", "dry"), ServerView.tastes(rows, all = true).map { it.tags }.sorted())
    }
}
