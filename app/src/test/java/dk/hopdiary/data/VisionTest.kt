package dk.hopdiary.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VisionTest {
    @Test fun parsesGeminiAnswerWithFence() {
        val l = Vision.parseGemini(
            """{"candidates":[{"content":{"parts":[{"text":"```json\n{\"name\":\"Hoptimist\",\"brewery\":\"Mikkeller\",\"style\":\"IPA\",\"country\":\"dk\",\"abv\":\"6,5 %\",\"ibu\":null,\"size\":\"33 cl\"}\n```"}]}}]}"""
        )
        assertEquals(Vision.Label("Hoptimist", "Mikkeller", "IPA", "DK", 6.5, null, "33 cl"), l)
    }

    @Test fun parsesClaudeAnswerSkippingThinking() {
        val l = Vision.parseClaude(
            """{"stop_reason":"end_turn","content":[{"type":"thinking","thinking":""},
               {"type":"text","text":"{\"name\":\"Pils\",\"brewery\":null,\"style\":null,\"country\":\"Denmark\",\"abv\":4.6,\"ibu\":30,\"size\":null}"}]}"""
        )
        assertEquals("Pils", l.name)
        assertEquals("", l.brewery)
        assertEquals("", l.country) // not a two-letter code
        assertEquals(4.6, l.abv!!, 0.0)
        assertEquals(30.0, l.ibu!!, 0.0)
        assertNull(Vision.parseLabel("""{"abv":null}""").abv)
    }
}
