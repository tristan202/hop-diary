package dk.hopdiary.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Base64

/** Beer search via the Catalog.beer API (https://catalog.beer/api-docs). Needs the user's own free API key. */
object CatalogBeer {
    data class Hit(val name: String, val brewer: String, val style: String, val abv: Double?, val ibu: Double?, val description: String)

    class BadKey : Exception("Invalid API key") // shown translated by the UI

    const val ACCOUNT_URL = "https://catalog.beer/account"
    private const val PREFS = "settings"
    private const val KEY = "catalog_beer_key"

    fun key(ctx: Context): String = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "").orEmpty()
    fun setKey(ctx: Context, key: String) =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, key.trim()).apply()

    suspend fun search(key: String, query: String): List<Hit> = withContext(Dispatchers.IO) {
        val url = URL("https://api.catalog.beer/beer/search?count=20&q=" + URLEncoder.encode(query.take(255), "UTF-8"))
        val c = url.openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.setRequestProperty("Accept", "application/json")
            c.setRequestProperty("Authorization", "Basic " + Base64.getEncoder().encodeToString("$key:".toByteArray()))
            when (val code = c.responseCode) {
                200 -> parse(c.inputStream.bufferedReader().readText())
                401, 403 -> throw BadKey()
                else -> {
                    val msg = c.errorStream?.bufferedReader()?.readText()
                        ?.let { runCatching { JSONObject(it).optString("error_msg") }.getOrNull() }
                    throw Exception(msg?.takeIf { it.isNotBlank() } ?: "Catalog.beer: HTTP $code")
                }
            }
        } finally {
            c.disconnect()
        }
    }

    fun parse(json: String): List<Hit> {
        val data = JSONObject(json).optJSONArray("data") ?: return emptyList()
        return (0 until data.length()).map { i ->
            val o = data.getJSONObject(i)
            Hit(
                name = o.str("name"),
                brewer = o.optJSONObject("brewer")?.str("name").orEmpty(),
                style = o.str("style"),
                abv = o.num("abv"),
                ibu = o.num("ibu"),
                description = o.str("description"),
            )
        }
    }

    // org.json turns JSON null into the string "null" with optString, so check isNull first
    private fun JSONObject.str(k: String) = if (isNull(k)) "" else optString(k).trim()
    private fun JSONObject.num(k: String) = if (isNull(k)) null else optDouble(k).takeUnless { it.isNaN() || it <= 0 }
}
