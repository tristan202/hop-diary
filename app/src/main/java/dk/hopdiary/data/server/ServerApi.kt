package dk.hopdiary.data.server

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** [status] 0 means the server could not be reached; [code] is the server's error code, e.g. bad_login. */
class ApiError(val status: Int, val code: String) : Exception(code)

/** The plain HTTP side of the server API (server/README.md). Every call runs on the IO dispatcher. */
class ServerApi(base: String, private val token: () -> String?) {
    private val root = normalize(base) + "api/index.php?r="

    suspend fun login(username: String, password: String, device: String) = ServerJson.parseLogin(
        call("POST", "login", body = JSONObject().put("username", username).put("password", password).put("device", device).toString()),
    )
    suspend fun logout() { call("POST", "logout", body = "{}") }
    suspend fun me() = call("GET", "me") // raw: ServerRepo keeps it
    suspend fun sendRequest(from: Long, to: Long, uids: List<String>, move: Boolean) = JSONObject(call("POST", "requests",
        body = JSONObject().put("from", from).put("to", to).put("uids", org.json.JSONArray(uids)).put("move", move).toString())).getInt("n")
    suspend fun request(id: Long) = ServerJson.parseRequest(call("GET", "request", mapOf("id" to "$id")))
    /** Beers added and beers left with the sender. The server copies the photos meanwhile, so it may take its time. */
    suspend fun answerRequest(id: Long, approve: Boolean) = JSONObject(call("POST", "request_answer",
        body = JSONObject().put("id", id).put("approve", approve).toString(), timeout = 300_000)).let { it.getInt("done") to it.getInt("kept") }
    suspend fun removeRequest(id: Long) { call("POST", "request_remove", body = JSONObject().put("id", id).toString()) }
    suspend fun pull(collection: Long, since: Long) = ServerJson.parsePull(call("GET", "sync", mapOf("collection" to "$collection", "since" to "$since")), collection)
    suspend fun push(json: String) = ServerJson.parsePush(call("POST", "sync", body = json))
    suspend fun putImage(collection: Long, name: String, file: File) {
        call("PUT", "image", mapOf("collection" to "$collection", "name" to name), raw = file)
    }
    // the AI routes wait on Gemini/Claude, which can take a minute or more with a web search
    suspend fun searchWeb(q: dk.hopdiary.data.Vision.Query) = ServerJson.parseLabel(call("POST", "search_web",
        body = JSONObject().put("barcode", q.barcode).put("name", q.name).put("brewery", q.brewery).toString(), timeout = 180_000))
    suspend fun readLabel(jpeg: ByteArray) = ServerJson.parseLabel(call("POST", "read_label",
        body = JSONObject().put("image", java.util.Base64.getEncoder().encodeToString(jpeg)).toString(), timeout = 120_000))
    suspend fun getImage(collection: Long, name: String, to: File) = withContext(Dispatchers.IO) {
        val c = open("GET", "image", mapOf("collection" to "$collection", "name" to name))
        try {
            if (c.responseCode != 200) throw error(c)
            val tmp = File(to.parentFile, "${to.name}.part")
            c.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            tmp.renameTo(to)
        } catch (e: IOException) { throw ApiError(0, "network_error") } finally { c.disconnect() }
    }

    private suspend fun call(method: String, route: String, query: Map<String, String> = emptyMap(), body: String? = null, raw: File? = null, timeout: Int = 30_000): String =
        withContext(Dispatchers.IO) {
            val c = open(method, route, query)
            c.readTimeout = timeout
            try {
                when {
                    body != null -> { c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); c.outputStream.use { it.write(body.toByteArray()) } }
                    raw != null -> {
                        c.doOutput = true; c.setRequestProperty("Content-Type", "image/jpeg"); c.setFixedLengthStreamingMode(raw.length())
                        c.outputStream.use { out -> raw.inputStream().use { it.copyTo(out) } }
                    }
                }
                if (c.responseCode !in 200..299) throw error(c)
                c.inputStream.bufferedReader().readText()
            } catch (e: IOException) { throw ApiError(0, "network_error") } finally { c.disconnect() }
        }

    private fun open(method: String, route: String, query: Map<String, String>): HttpURLConnection {
        val q = query.entries.joinToString("") { "&${it.key}=${URLEncoder.encode(it.value, "UTF-8")}" }
        val c = URL(root + route + q).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        c.setRequestProperty("Accept", "application/json")
        token()?.let {
            c.setRequestProperty("Authorization", "Bearer $it")
            c.setRequestProperty("X-Hopdiary-Token", it) // some web hosts drop Authorization
        }
        return c
    }

    private fun error(c: HttpURLConnection): ApiError {
        val text = runCatching { c.errorStream?.bufferedReader()?.readText() }.getOrNull().orEmpty()
        return ApiError(c.responseCode, ServerJson.errorCode(text) ?: "server_error")
    }

    companion object {
        /** "example.dk/hopdiary" → "https://example.dk/hopdiary/". */
        fun normalize(base: String): String {
            val b = base.trim()
            val withScheme = if (b.startsWith("http://") || b.startsWith("https://")) b else "https://$b"
            return if (withScheme.endsWith("/")) withScheme else "$withScheme/"
        }
    }
}
