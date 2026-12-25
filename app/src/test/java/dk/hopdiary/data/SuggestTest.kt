package dk.hopdiary.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SuggestTest {
    private val known = Suggest.distinct(listOf("Thisted Bryghus", " thisted bryghus", "", "Aarhus Bryghus", "Bryggeriet Thy"))

    @Test fun knownValuesAreListedOnce() = assertEquals(listOf("Aarhus Bryghus", "Bryggeriet Thy", "Thisted Bryghus"), known)

    @Test fun typingOffersMatchesWithThoseStartingSoFirst() {
        assertEquals(listOf("Thisted Bryghus", "Bryggeriet Thy"), Suggest.match(known, "th"))
        assertEquals(listOf("Bryggeriet Thy", "Aarhus Bryghus", "Thisted Bryghus"), Suggest.match(known, "Bryg"))
    }

    @Test fun nothingIsOfferedBeforeTypingOrWhenAlreadyWritten() {
        assertEquals(emptyList<String>(), Suggest.match(known, " "))
        assertEquals(emptyList<String>(), Suggest.match(known, "thisted bryghus"))
        assertEquals(emptyList<String>(), Suggest.match(known, "xyz"))
    }
}
