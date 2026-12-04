package dk.hopdiary.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpenFoodFactsTest {
    @Test
    fun parsesProduct() {
        // trimmed real response for 7310070002402
        val json = """{"code":"7310070002402","product":{"brands":"Carlsberg, Carlsberg Sverige",
            "image_front_url":"https://images.openfoodfacts.org/x.jpg","nutriments":{"alcohol":3.5,"energy":130},
            "product_name":"Carlsberg pilsner, 3,5%","quantity":"330 ml"},"status":1,"status_verbose":"product found"}"""
        assertEquals(
            OpenFoodFacts.Product("Carlsberg pilsner, 3,5%", "Carlsberg", 3.5, "330 ml", "https://images.openfoodfacts.org/x.jpg"),
            OpenFoodFacts.parse(json),
        )
    }

    @Test
    fun prefersDanishNameAndToleratesMissingFields() {
        val json = """{"product":{"product_name":"Lager","product_name_da":"Pilsner"},"status":1}"""
        assertEquals(OpenFoodFacts.Product("Pilsner", "", null, "", ""), OpenFoodFacts.parse(json))
    }

    @Test
    fun notFound() = assertNull(OpenFoodFacts.parse("""{"code":"5740600103418","status":0,"status_verbose":"product not found"}"""))
}
