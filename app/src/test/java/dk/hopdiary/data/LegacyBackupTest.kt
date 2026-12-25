package dk.hopdiary.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyBackupTest {
    private val fixture = javaClass.classLoader!!.getResource("_BeersDatabase.xml")!!.readText()

    @Test fun parsesCurrentFormat() {
        val (b, imgs) = LegacyBackup.parse(fixture)[0]
        assertEquals("Carlsberg Øl & Co", b.name)
        assertEquals("København", b.place)
        assertEquals("Fin og frisk\nAnden linje", b.notes)
        assertEquals("2016-12-24", b.date)
        assertEquals(3.5, b.rating, 0.0)
        assertEquals(4.6, b.abv!!, 1e-9)
        assertEquals(20.0, b.ibu!!, 0.0)
        assertNull(b.blg)
        assertEquals("33 cl", b.bottleSize)
        assertEquals(3, b.count)
        assertEquals(listOf("IMG_123.jpg", "IMG_124.jpg"), imgs)
    }

    @Test fun parsesOldColumnNameFormat() {
        val (b, imgs) = LegacyBackup.parse(fixture)[1]
        assertEquals("Guinness", b.brewery)
        assertEquals("Line one\nLine two", b.notes)
        assertNull(b.abv) // -1 = not set
        assertEquals("2014-02-01", b.date)
        assertEquals(1, b.count)
        assertEquals(listOf("old.jpg"), imgs)
    }

    @Test fun exportRoundTrips() {
        val original = LegacyBackup.parse(fixture).mapIndexed { i, (b, imgs) ->
            b.copy(images = imgs, created = 0, barcode = if (i == 0) "7310070002402" else "", lat = if (i == 0) -33.8688 else null, lng = if (i == 0) 151.2093 else null, wish = i == 1)
        }
        val again = LegacyBackup.parse(LegacyBackup.write(original)).map { (b, imgs) -> b.copy(images = imgs, created = 0) }
        assertEquals(original, again)
    }

    @Test fun tagsAndBuyAgainRoundTrip() {
        val base = Beer(name = "A", brewery = "B", rating = 4.0)
        val (a, b, c) = LegacyBackup.parse(LegacyBackup.write(listOf(base.copy(tags = "citrus,coffee", buyAgain = false), base.copy(buyAgain = true), base))).map { it.beer }
        assertEquals("citrus,coffee", a.tags)
        assertEquals(false, a.buyAgain)
        assertEquals(true, b.buyAgain)
        assertEquals("", c.tags)
        assertNull(c.buyAgain)
    }

    @Test fun markerTellsAFileThatKnowsFlavors() {
        assertTrue(LegacyBackup.knowsFlavors(LegacyBackup.write(listOf(Beer(name = "x")))))
        assertFalse(LegacyBackup.knowsFlavors("<?xml version='1.0' encoding='UTF-8' standalone='yes' ?><beers><beer><name>x</name></beer></beers>"))
        assertEquals("x", LegacyBackup.parse(LegacyBackup.write(listOf(Beer(name = "x")))).single().beer.name)
    }

    @Test fun occasionRoundTripAndMarker() {
        val base = Beer(name = "A")
        val xml = LegacyBackup.write(listOf(base.copy(occasion = "lodge"), base.copy(occasion = "private"), base.copy(occasion = "both"), base))
        assertEquals(listOf("lodge", "private", "both", ""), LegacyBackup.parse(xml).map { it.beer.occasion })
        assertTrue(LegacyBackup.knowsOccasion(xml) && LegacyBackup.knowsFlavors(xml))
        assertFalse(LegacyBackup.knowsOccasion("<beers flavors=\"1\"><beer><name>x</name></beer></beers>"))
        assertEquals("", LegacyBackup.parse("<beers><beer><name>x</name><occasion>bar</occasion></beer></beers>").single().beer.occasion)
    }
}
