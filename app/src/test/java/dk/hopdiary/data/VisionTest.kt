package dk.hopdiary.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    private val q = Vision.Query(barcode = "5741000123456", name = "Hoptimist", brewery = "")

    @Test fun parseLabelFindsJsonAmidText() {
        val l = Vision.parseLabel("Here is what I found:\n{\"name\":\"Hoptimist\",\"brewery\":\"Mikkeller\",\"abv\":6.5}\nSources: mikkeller.dk")
        assertEquals("Hoptimist", l.name)
        assertEquals("Mikkeller", l.brewery)
        assertEquals(6.5, l.abv!!, 0.0)
    }

    @Test fun geminiSearchUsesGoogleSearchAndNoJsonMode() {
        val b = Vision.searchBody(Vision.Provider.GEMINI, q)
        assertTrue(b.getJSONArray("tools").getJSONObject(0).has("google_search"))
        assertFalse(b.optJSONObject("generationConfig")?.has("responseMimeType") ?: false)
        val text = b.getJSONArray("contents").getJSONObject(0).getJSONArray("parts").getJSONObject(0).getString("text")
        assertTrue(text, "5741000123456" in text && "Hoptimist" in text)
        assertFalse(text, "Brewery:" in text) // empty parts are left out
    }

    @Test fun claudeSearchUsesWebSearchAndNoFormat() {
        val b = Vision.searchBody(Vision.Provider.CLAUDE, q)
        assertEquals("web_search_20260209", b.getJSONArray("tools").getJSONObject(0).getString("type"))
        assertFalse(b.optJSONObject("output_config")?.has("format") ?: false)
    }

    @Test fun claudeSearchAnswerAcrossTextBlocks() {
        val l = Vision.parseClaude("""{"stop_reason":"end_turn","content":[
            {"type":"server_tool_use","id":"s1","name":"web_search","input":{"query":"Hoptimist"}},
            {"type":"web_search_tool_result","tool_use_id":"s1","content":[]},
            {"type":"text","text":"Found it. "},
            {"type":"text","text":"{\"name\":\"Hoptimist\",\"brewery\":\"Mikkeller\",\"style\":\"IPA\",\"country\":\"DK\",\"abv\":6.5,\"ibu\":null,\"size\":null}"}]}""")
        assertEquals("Mikkeller", l.brewery)
        assertEquals("DK", l.country)
    }

    @Test fun claudeContinuationResendsTheAnswer() {
        val paused = JSONObject("""{"stop_reason":"pause_turn","content":[{"type":"server_tool_use","id":"s1","name":"web_search","input":{}}]}""")
        val next = Vision.continueClaude(Vision.searchBody(Vision.Provider.CLAUDE, q), paused)
        val msgs = next.getJSONArray("messages")
        assertEquals(2, msgs.length())
        assertEquals("assistant", msgs.getJSONObject(1).getString("role"))
        assertEquals("server_tool_use", msgs.getJSONObject(1).getJSONArray("content").getJSONObject(0).getString("type"))
    }

    @Test fun fillEmptyNeverOverwrites() {
        val f = Vision.fillEmpty(Vision.Label(name = "Other", brewery = "Mikkeller", abv = 6.5, ibu = 40.0, style = "IPA"),
            Beer(name = "Hoptimist", style = ""), abv = "", ibu = "35")
        assertEquals("Hoptimist", f.beer.name)
        assertEquals("Mikkeller", f.beer.brewery)
        assertEquals("IPA", f.beer.style)
        assertEquals(6.5, f.abv)
        assertNull(f.ibu)
        assertEquals(listOf("brewery", "style", "abv"), f.filled)
    }
}
