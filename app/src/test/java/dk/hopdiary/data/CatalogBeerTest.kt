package dk.hopdiary.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogBeerTest {
    @Test
    fun parsesSearchResponse() {
        // trimmed sample from https://catalog.beer/api-docs, plus a beer with null fields
        val json = """
            {"object":"list","url":"/beer/search","query":"sculpin","has_more":true,"data":[
              {"id":"6a7119c6","object":"beer","name":"Sculpin IPA","style":"American-Style India Pale Ale",
               "description":"Hopped at five stages.","abv":7,"ibu":70,
               "brewer":{"id":"ab94","object":"brewer","name":"Ballast Point Brewing Company","description":null}},
              {"id":"x","object":"beer","name":"Mystery","style":null,"description":null,"abv":null,"ibu":0,"brewer":null}
            ]}
        """.trimIndent()
        val hits = CatalogBeer.parse(json)
        assertEquals(
            CatalogBeer.Hit("Sculpin IPA", "Ballast Point Brewing Company", "American-Style India Pale Ale", 7.0, 70.0, "Hopped at five stages."),
            hits[0],
        )
        assertEquals(CatalogBeer.Hit("Mystery", "", "", null, null, ""), hits[1])
    }

    @Test
    fun emptyWithoutData() = assertEquals(emptyList<CatalogBeer.Hit>(), CatalogBeer.parse("""{"object":"list"}"""))
}
