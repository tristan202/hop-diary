package dk.hopdiary.data

import org.junit.Assert.assertEquals
import org.junit.Test

class FlavorsTest {
    @Test fun sixteenFixedKeys() {
        assertEquals(16, Flavors.KEYS.size)
        assertEquals("citrus", Flavors.KEYS.first())
        assertEquals("creamy", Flavors.KEYS.last())
    }

    @Test fun toggleKeepsUnknownKeysAndOrder() {
        assertEquals("citrus,smoky,coffee", Flavors.toggle("citrus,smoky", "coffee"))
        assertEquals("smoky", Flavors.toggle("citrus,smoky", "citrus"))
        assertEquals("dry", Flavors.toggle("", "dry"))
        assertEquals(emptyList<String>(), Flavors.parse(""))
        assertEquals(listOf("citrus", "coffee"), Flavors.parse(" citrus, ,coffee "))
    }

    @Test fun statsCountTagsAverageRatedAndBuyAgainOfAnswers() {
        val s = flavorStats(listOf(
            Taste("citrus", true, 4.0), Taste("citrus,coffee", false, 2.0), Taste("coffee,smoky", null, 0.0),
        ))
        assertEquals(listOf(TagStat("citrus", 2, 3.0), TagStat("coffee", 2, 2.0)), s.tags)
        assertEquals(1, s.yes)
        assertEquals(2, s.answers)
    }

    @Test fun unratedTagHasNoAverageAndTopLimits() {
        val s = flavorStats(listOf(Taste("dry,sour,berry", null, 0.0)), top = 2)
        assertEquals(listOf(TagStat("sour", 1, null), TagStat("berry", 1, null)), s.tags)
        assertEquals(0, s.answers)
    }
}
