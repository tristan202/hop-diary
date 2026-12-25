package dk.hopdiary.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListFilterTest {
    private val ipa = Beer(name = "A", style = "IPA", country = "DK", tags = "citrus,pine", buyAgain = true)
    private val stout = Beer(name = "B", style = "Stout", country = "BE", tags = "coffee", buyAgain = false)
    private val plain = Beer(name = "C")

    @Test fun emptyFilterLetsEverythingThrough() {
        assertFalse(ListFilter().active)
        assertTrue(listOf(ipa, stout, plain).all(ListFilter()::matches))
    }

    @Test fun eachPartNarrowsTheList() {
        fun only(f: ListFilter) = listOf(ipa, stout, plain).filter(f::matches).map { it.name }
        assertEquals(listOf("A"), only(ListFilter(style = "ipa"))) // case does not matter
        assertEquals(listOf("B"), only(ListFilter(country = "BE")))
        assertEquals(listOf("A"), only(ListFilter(flavor = "pine")))
        assertEquals(listOf("B"), only(ListFilter(buyAgain = false)))
        assertEquals(emptyList<String>(), only(ListFilter(style = "IPA", flavor = "coffee")))
        assertTrue(ListFilter(flavor = "pine").active)
    }

    @Test fun optionsComeFromTheList() {
        val o = ListFilter.options(listOf(stout, ipa, plain, ipa.copy(style = "ipa ")))
        assertEquals(listOf("IPA", "Stout"), o.styles)
        assertEquals(listOf("BE", "DK"), o.countries)
        assertEquals(listOf("citrus", "pine", "coffee"), o.flavors) // in Flavors.KEYS order
    }

    @Test fun occasionNarrowsTheList() {
        val list = listOf(ipa.copy(occasion = "lodge"), stout.copy(occasion = "private"), plain)
        assertEquals(listOf("A"), list.filter(ListFilter(occasion = "lodge")::matches).map { it.name })
        assertTrue(ListFilter(occasion = "lodge").active)
        val both = plain.copy(occasion = "both")
        assertTrue(ListFilter(occasion = "lodge").matches(both) && ListFilter(occasion = "private").matches(both))
    }

    @Test fun occasionsAreSwitchedSeparately() {
        assertEquals("lodge", Occasion.toggle("", "lodge"))
        assertEquals("both", Occasion.toggle("private", "lodge"))
        assertEquals("private", Occasion.toggle("both", "lodge"))
        assertEquals("lodge", Occasion.toggle("both", "private"))
        assertEquals("", Occasion.toggle("lodge", "lodge"))
    }
}
