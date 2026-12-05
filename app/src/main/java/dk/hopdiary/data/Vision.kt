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

    private const val PREFS = "settings"
    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun provider(ctx: Context): Provider =
        prefs(ctx).getString("vision_provider", null)?.let { runCatching { Provider.valueOf(it) }.getOrNull() } ?: Provider.GEMINI
    fun setProvider(ctx: Context, p: Provider) = prefs(ctx).edit().putString("vision_provider", p.name).apply()
    fun key(ctx: Context, p: Provider): String = prefs(ctx).getString("${p.name.lowercase()}_key", "").orEmpty()
    fun setKey(ctx: Context, p: Provider, key: String) = prefs(ctx).edit().putString("${p.name.lowercase()}_key", key.trim()).apply()

    private const val PROMPT = "This is a photo of a beer bottle or can, or its label. Read the label and return JSON with: " +
        "name (the beer's name without the brewery), brewery, style (e.g. IPA, Pilsner, Imperial Stout), " +
        "country (ISO 3166-1 alpha-2 code of the brewery's country, only if the label shows it), " +
        "abv (alcohol % as a number), ibu (number), size (container volume as printed, e.g. \"33 cl\"). " +
        "Use null for anything the label does not show. Do not guess."

    private val FIELDS = listOf("name", "brewery", "style", "country", "abv", "ibu", "size")

    suspend fun readLabel(provider: Provider, key: String, jpeg: ByteArray): Label = withContext(Dispatchers.IO) {
        val b64 = Base64.getEncoder().encodeToString(jpeg)
        when (provider) {
            Provider.GEMINI -> parseGemini(post(
                // the "latest" alias follows Google's current Flash model, so the app needn't be updated when one is retired
                "https://generativelanguage.googleapis.com/v1beta/models/gemini-flash-latest:generateContent",
                mapOf("x-goog-api-key" to key),
                JSONObject()
                    .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray()
                        .put(JSONObject().put("text", PROMPT))
                        .put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", b64))))))
                    .put("generationConfig", JSONObject().put("responseMimeType", "application/json").put("temperature", 0)),
            ))
            Provider.CLAUDE -> parseClaude(post(
                "https://api.anthropic.com/v1/messages",
                mapOf(
                    "x-api-key" to key,
                    "anthropic-version" to "2026-10-21",
                    "anthropic-beta" to "server-side-fallback-2026-07-01",
                ),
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

    /** The model's JSON answer; tolerates a ``` fence around it. */
    fun parseLabel(text: String): Label {
        val o = JSONObject(text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim())
        fun s(k: String) = if (o.isNull(k)) "" else o.optString(k).trim()
        fun n(k: String) = if (o.isNull(k)) null else (o.opt(k) as? Number)?.toDouble()
            ?: o.optString(k).replace(',', '.').filter { it.isDigit() || it == '.' }.toDoubleOrNull()
        return Label(s("name"), s("brewery"), s("style"), s("country").uppercase().takeIf { it.length == 2 }.orEmpty(),
            n("abv"), n("ibu"), s("size"))
    }
}
