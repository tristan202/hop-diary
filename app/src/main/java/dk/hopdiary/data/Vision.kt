package dk.hopdiary.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64

/**
 * Reads a photo of a bottle or can label with a vision model, using the user's own API key
 * (Google Gemini or Anthropic Claude, chosen in settings). The photo is sent to that provider.
 */
object Vision {
    enum class Provider(val label: String, val keyUrl: String) {
        GEMINI("Gemini", "https://aistudio.google.com/apikey"),
        CLAUDE("Claude", "https://platform.claude.com/settings/keys"),
    }

    data class Label(
        val name: String = "", val brewery: String = "", val style: String = "", val country: String = "",
        val abv: Double? = null, val ibu: Double? = null, val size: String = "",
    )

    class BadKey : Exception("Invalid API key") // shown translated by the UI
    class Quota : Exception("Quota exceeded")   // likewise
    class DailyLimit : Exception("Daily limit reached") // the server's per-user limit; likewise

    /** Who reads labels and searches the web: the user's own key, or the Hop Diary server's (signed in, no own key). */
    interface Ai {
        val label: String // "Gemini" / "Claude", for messages
        suspend fun read(jpeg: ByteArray): Label
        suspend fun search(q: Query): Label
    }

    class OwnKey(private val provider: Provider, private val key: String) : Ai {
        override val label = provider.label
        override suspend fun read(jpeg: ByteArray) = readLabel(provider, key, jpeg)
        override suspend fun search(q: Query) = searchWeb(provider, key, q)
    }

    /** The own key when one is set, else null. */
    fun own(ctx: Context): Ai? = provider(ctx).let { p -> key(ctx, p).takeIf { it.isNotBlank() }?.let { OwnKey(p, it) } }

    private const val PREFS = "settings"
    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun provider(ctx: Context): Provider =
        prefs(ctx).getString("vision_provider", null)?.let { runCatching { Provider.valueOf(it) }.getOrNull() } ?: Provider.GEMINI
    fun setProvider(ctx: Context, p: Provider) = prefs(ctx).edit().putString("vision_provider", p.name).apply()
    fun key(ctx: Context, p: Provider): String = prefs(ctx).getString("${p.name.lowercase()}_key", "").orEmpty()
    fun setKey(ctx: Context, p: Provider, key: String) = prefs(ctx).edit().putString("${p.name.lowercase()}_key", key.trim()).apply()

    private const val FIELD_TEXT = "name (the beer's name without the brewery), brewery, style (e.g. IPA, Pilsner, Imperial Stout), " +
        "country (ISO 3166-1 alpha-2 code of the brewery's country), " +
        "abv (alcohol % as a number), ibu (number), size (container volume, e.g. \"33 cl\")."
    private const val PROMPT = "This is a photo of a beer bottle or can, or its label. Read the label and return JSON with: " +
        FIELD_TEXT + " Use null for anything the label does not show. Do not guess."

    /** What the user has filled in, to search the web with. */
    data class Query(val barcode: String, val name: String, val brewery: String)

    private fun searchPrompt(q: Query): String {
        val known = listOf("Barcode (EAN/UPC)" to q.barcode, "Name" to q.name, "Brewery" to q.brewery)
            .filter { it.second.isNotBlank() }.joinToString("; ") { "${it.first}: ${it.second.trim()}" }
        return "Search the web for this beer. $known. Return only a JSON object with: $FIELD_TEXT " +
            "Use null for anything you cannot find in a reliable source. Do not guess."
    }

    private val FIELDS = listOf("name", "brewery", "style", "country", "abv", "ibu", "size")

    suspend fun readLabel(provider: Provider, key: String, jpeg: ByteArray): Label = withContext(Dispatchers.IO) {
        val b64 = Base64.getEncoder().encodeToString(jpeg)
        when (provider) {
            Provider.GEMINI -> parseGemini(post(
                GEMINI_URL,
                mapOf("x-goog-api-key" to key),
                JSONObject()
                    .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray()
                        .put(JSONObject().put("text", PROMPT))
                        .put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", b64))))))
                    .put("generationConfig", JSONObject().put("responseMimeType", "application/json").put("temperature", 0)),
            ))
            Provider.CLAUDE -> parseClaude(post(
                "https://api.anthropic.com/v1/messages",
                claudeHeaders(key),
                JSONObject()
                    .put("model", "claude-opus-5-5")
                    .put("max_tokens", 4096)
                    .put("fallbacks", "default") // a refused request is retried on another model instead of failing
                    // a label is simple work: low effort keeps it quick and cheap; the schema guarantees parseable JSON
                    .put("output_config", JSONObject().put("effort", "low").put("format", JSONObject()
                        .put("type", "json_schema").put("schema", schema())))
                    .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", JSONArray()
                        .put(JSONObject().put("type", "image").put("source", JSONObject()
                            .put("type", "base64").put("media_type", "image/jpeg").put("data", b64)))
                        .put(JSONObject().put("type", "text").put("text", PROMPT))))),
            ))
        }
    }

    // the "latest" alias follows Google's current Flash model, so the app needn't be updated when one is retired
    private const val GEMINI_URL = "https://generativelanguage.googleapis.com/v1beta/models/gemini-flash-latest:generateContent"
    private fun claudeHeaders(key: String) = mapOf(
        "x-api-key" to key, "anthropic-version" to "2026-10-21", "anthropic-beta" to "server-side-fallback-2026-07-01",
    )

    /**
     * The request for [searchWeb]. Neither provider can combine its web search with forced JSON output, so the answer is
     * free text with a JSON object in it ([parseLabel] finds it).
     */
    fun searchBody(provider: Provider, q: Query): JSONObject = when (provider) {
        Provider.GEMINI -> JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", searchPrompt(q))))))
            .put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
            .put("generationConfig", JSONObject().put("temperature", 0))
        Provider.CLAUDE -> JSONObject()
            .put("model", "claude-opus-5-5")
            .put("max_tokens", 4096)
            .put("fallbacks", "default")
            .put("output_config", JSONObject().put("effort", "low"))
            .put("tools", JSONArray().put(JSONObject().put("type", "web_search_20260209").put("name", "web_search").put("max_uses", 3)))
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", searchPrompt(q))))
    }

    /** After stop_reason "pause_turn": the same request with the paused answer as the assistant turn; the server resumes it. */
    fun continueClaude(body: JSONObject, paused: JSONObject): JSONObject {
        val first = body.getJSONArray("messages").getJSONObject(0)
        return JSONObject(body.toString()).put("messages", JSONArray().put(first)
            .put(JSONObject().put("role", "assistant").put("content", paused.getJSONArray("content"))))
    }

    /** Looks the beer up on the web with the provider's own search tool, using the user's key; the query is sent to that provider. */
    suspend fun searchWeb(provider: Provider, key: String, q: Query): Label = withContext(Dispatchers.IO) {
        when (provider) {
            Provider.GEMINI -> parseGemini(post(GEMINI_URL, mapOf("x-goog-api-key" to key), searchBody(provider, q)))
            Provider.CLAUDE -> {
                var body = searchBody(provider, q)
                repeat(4) { // a long server-side search pauses; resume it a few times at most
                    val answer = post("https://api.anthropic.com/v1/messages", claudeHeaders(key), body)
                    val o = JSONObject(answer)
                    if (o.optString("stop_reason") != "pause_turn") return@withContext parseClaude(answer)
                    body = continueClaude(body, o)
                }
                throw Exception("Claude: the search did not finish")
            }
        }
    }

    /** What [fillEmpty] did: the beer with its empty fields filled, alcohol and IBU as numbers (null: leave as is), and which fields. */
    data class Fill(val beer: Beer, val abv: Double?, val ibu: Double?, val filled: List<String>)

    /** Puts [l] only into fields that are empty; nothing the user has written is overwritten. [abv]/[ibu]: the form's text. */
    fun fillEmpty(l: Label, b: Beer, abv: String, ibu: String): Fill {
        val filled = mutableListOf<String>()
        fun pick(f: String, cur: String, new: String) = if (cur.isBlank() && new.isNotBlank()) new.also { filled += f } else cur
        val beer = b.copy(
            name = pick("name", b.name, l.name), brewery = pick("brewery", b.brewery, l.brewery), style = pick("style", b.style, l.style),
            country = pick("country", b.country, l.country), bottleSize = pick("size", b.bottleSize, l.size),
        )
        val newAbv = l.abv?.takeIf { abv.isBlank() }?.also { filled += "abv" }
        val newIbu = l.ibu?.takeIf { ibu.isBlank() }?.also { filled += "ibu" }
        return Fill(beer, newAbv, newIbu, filled)
    }

    private fun schema(): JSONObject {
        fun nullable(type: String) = JSONObject().put("anyOf", JSONArray()
            .put(JSONObject().put("type", type)).put(JSONObject().put("type", "null")))
        val props = JSONObject()
        for (f in FIELDS) props.put(f, nullable(if (f == "abv" || f == "ibu") "number" else "string"))
        return JSONObject().put("type", "object").put("properties", props)
            .put("required", JSONArray(FIELDS)).put("additionalProperties", false)
    }

    private fun post(url: String, headers: Map<String, String>, body: JSONObject): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 90_000
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            headers.forEach(c::setRequestProperty)
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = c.responseCode
            if (code == 200) return c.inputStream.bufferedReader().readText()
            val err = c.errorStream?.bufferedReader()?.readText().orEmpty()
            val msg = runCatching { JSONObject(err).getJSONObject("error").optString("message") }.getOrNull().orEmpty()
            throw when {
                code == 401 || code == 403 || (code == 400 && msg.contains("API key", ignoreCase = true)) -> BadKey()
                code == 429 -> Quota()
                else -> Exception(msg.ifBlank { "HTTP $code" })
            }
        } finally {
            c.disconnect()
        }
    }

    fun parseGemini(json: String): Label {
        val parts = JSONObject(json).optJSONArray("candidates")?.optJSONObject(0)
            ?.optJSONObject("content")?.optJSONArray("parts") ?: throw Exception("Gemini: no answer")
        return parseLabel((0 until parts.length()).joinToString("") { parts.getJSONObject(it).optString("text") })
    }

    fun parseClaude(json: String): Label {
        val o = JSONObject(json)
        if (o.optString("stop_reason") == "refusal") throw Exception("Claude declined to read the photo")
        val content = o.optJSONArray("content") ?: throw Exception("Claude: no answer")
        return parseLabel((0 until content.length()).map { content.getJSONObject(it) }
            .filter { it.optString("type") == "text" }.joinToString("") { it.optString("text") })
    }

    /** The model's JSON answer; tolerates a ``` fence or other text around it (a web search answers in prose). */
    fun parseLabel(text: String): Label {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end < start) throw Exception("no JSON in the answer")
        val o = JSONObject(text.substring(start, end + 1))
        fun s(k: String) = if (o.isNull(k)) "" else o.optString(k).trim()
        fun n(k: String) = if (o.isNull(k)) null else (o.opt(k) as? Number)?.toDouble()
            ?: o.optString(k).replace(',', '.').filter { it.isDigit() || it == '.' }.toDoubleOrNull()
        return Label(s("name"), s("brewery"), s("style"), s("country").uppercase().takeIf { it.length == 2 }.orEmpty(),
            n("abv"), n("ibu"), s("size"))
    }
}
