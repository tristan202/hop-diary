package dk.hopdiary.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Barcode lookup in Open Food Facts (free, no key). Beer coverage is patchy: many bottles are simply not there. */
object OpenFoodFacts {
    data class Product(val name: String, val brand: String, val abv: Double?, val quantity: String, val imageUrl: String)

    // OFF asks API clients to identify themselves with their own User-Agent
    private const val UA = "HopDiary/1.0 (Android)"

    /** null when the barcode is not in Open Food Facts. */
    suspend fun lookup(barcode: String): Product? = withContext(Dispatchers.IO) {
        require(barcode.all { it.isDigit() }) { "Invalid barcode" }
        parse(get("https://world.openfoodfacts.org/api/v2/product/$barcode.json" +
            "?fields=product_name,product_name_da,brands,quantity,nutriments,image_front_url").decodeToString())
    }

    suspend fun download(url: String, dest: File) = withContext(Dispatchers.IO) { dest.writeBytes(get(url)) }

    private fun get(url: String): ByteArray {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.setRequestProperty("User-Agent", UA)
            // OFF answers 404 for an unknown product, with the usual JSON body
            val stream = if (c.responseCode in 200..299) c.inputStream else c.errorStream
                ?: throw Exception("Open Food Facts: HTTP ${c.responseCode}")
            return stream.use { it.readBytes() }
        } finally {
            c.disconnect()
        }
    }

    fun parse(json: String): Product? {
        val root = JSONObject(json)
        if (root.optInt("status") != 1) return null
        val p = root.getJSONObject("product")
        return Product(
            name = p.str("product_name_da").ifBlank { p.str("product_name") },
            brand = p.str("brands").substringBefore(',').trim(),
            abv = p.optJSONObject("nutriments")?.let { n -> if (n.isNull("alcohol")) null else n.optDouble("alcohol") }
                ?.takeUnless { it.isNaN() || it <= 0 },
            quantity = p.str("quantity"),
            imageUrl = p.str("image_front_url"),
        )
    }

    private fun JSONObject.str(k: String) = if (isNull(k)) "" else optString(k).trim()
}
