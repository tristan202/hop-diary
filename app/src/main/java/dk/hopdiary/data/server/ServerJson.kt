package dk.hopdiary.data.server

import org.json.JSONArray
import org.json.JSONObject

data class User(val id: Long, val username: String, val displayName: String, val isAdmin: Boolean, val canProxy: Boolean = false)
data class Me(val user: User, val collections: List<ServerCollection>, val ai: String? = null) // ai: the server's AI service ("Gemini"/"Claude"), null without a key

/** One sync pull. Rows the server marks deleted come only in [deletedBeers] and [deletedTastings]. */
data class Pull(
    val rev: Long,
    val beers: List<ServerBeer>,
    val tastings: List<ServerTasting>,
    val deletedBeers: Set<String>,
    val deletedTastings: Set<Pair<String, Long>>,
)

data class Rejected(val uid: String, val reason: String)
data class PushResult(val rev: Long, val rejected: List<Rejected>)

/** The server's JSON (server/lib/sync.php) to and from the local rows. Field names on the wire are the API's. */
object ServerJson {
    /** The server's read_label / search_web answer. */
    fun parseLabel(s: String): dk.hopdiary.data.Vision.Label {
        val o = JSONObject(s).getJSONObject("label")
        fun str(k: String) = if (o.isNull(k)) "" else o.getString(k)
        fun num(k: String) = if (o.isNull(k)) null else o.getDouble(k)
        return dk.hopdiary.data.Vision.Label(str("name"), str("brewery"), str("style"), str("country"), num("abv"), num("ibu"), str("size"))
    }

    /** The server's AI errors as the ones the phone shows for its own key; anything else stays as it is. */
    fun aiError(e: ApiError): Exception = when (e.code) {
        "ai_bad_key" -> dk.hopdiary.data.Vision.BadKey()
        "ai_quota" -> dk.hopdiary.data.Vision.Quota()
        "ai_limit" -> dk.hopdiary.data.Vision.DailyLimit()
        else -> e
    }

    fun parseMe(s: String): Me {
        val o = JSONObject(s)
        val cols = o.getJSONArray("collections").objects().map { c ->
            ServerCollection(
                id = c.getLong("id"), name = c.getString("name"),
                members = c.optJSONArray("members")?.objects()?.joinToString("\n") { "${it.getLong("id")}\t${it.str("display_name")}" }.orEmpty(),
            )
        }
        return Me(user(o.getJSONObject("user")), cols, if (o.isNull("ai")) null else o.getString("ai"))
    }

    fun parseLogin(s: String): Pair<String, User> = JSONObject(s).let { it.getString("token") to user(it.getJSONObject("user")) }

    fun parsePull(s: String, collectionId: Long): Pull {
        val o = JSONObject(s)
        val beers = o.getJSONArray("beers").objects()
        val tastings = o.getJSONArray("tastings").objects()
        return Pull(
            rev = o.getLong("rev"),
            beers = beers.filterNot { it.optBoolean("deleted") }.map { b ->
                ServerBeer(
                    uid = b.getString("uid"), collectionId = collectionId,
                    name = b.str("name"), brewery = b.str("brewery"), style = b.str("style"), country = b.str("country"),
                    abv = b.num("abv"), ibu = b.num("ibu"), blg = b.num("blg"), ebc = b.str("ebc"), bottleSize = b.str("bottle_size"),
                    barcode = b.str("barcode"), images = b.optJSONArray("images")?.strings().orEmpty(),
                    createdBy = b.optLong("created_by"), rev = b.getLong("rev"),
                )
            },
            tastings = tastings.filterNot { it.optBoolean("deleted") }.map { t ->
                ServerTasting(
                    beerUid = t.getString("beer_uid"), userId = t.getLong("user_id"), collectionId = collectionId,
                    rating = t.optDouble("rating", 0.0), notes = t.str("notes"), date = t.str("date"), place = t.str("place"),
                    lat = t.num("lat"), lng = t.num("lng"), count = t.optInt("count", 1), price = t.num("price"),
                    currency = t.str("currency"), wish = t.optBoolean("wish"), rev = t.getLong("rev"),
                    tags = t.str("tags"), buyAgain = if (t.isNull("buy_again")) null else t.optBoolean("buy_again"),
                    occasion = t.str("occasion"),
                )
            },
            deletedBeers = beers.filter { it.optBoolean("deleted") }.map { it.getString("uid") }.toSet(),
            deletedTastings = tastings.filter { it.optBoolean("deleted") }.map { it.getString("beer_uid") to it.getLong("user_id") }.toSet(),
        )
    }

    fun parsePush(s: String): PushResult {
        val o = JSONObject(s)
        val rejected = o.optJSONArray("rejected")?.objects()?.map { r ->
            Rejected(r.optString("uid").ifEmpty { r.optString("beer_uid") }, r.optString("reason"))
        }.orEmpty()
        return PushResult(o.optLong("rev"), rejected)
    }

    /** The `error` of a `{"ok":false,"error":…}` reply; null when the body is not such JSON (e.g. a web host's HTML page). */
    fun errorCode(s: String): String? = runCatching { JSONObject(s).optString("error").ifEmpty { null } }.getOrNull()

    /** A push of the given rows' unsent changes: only the fields named in `dirty`, images as additions and removals. */
    fun push(collection: Long, beers: List<ServerBeer>, tastings: List<ServerTasting>): String {
        val out = JSONObject().put("collection", collection)
        out.put("beers", JSONArray(beers.map { b ->
            val o = JSONObject().put("uid", b.uid)
            if (b.pendingDelete) return@map o.put("delete", true)
            val set = JSONObject()
            for (f in fields(b.dirty)) set.put(f, beerValue(b, f))
            if (set.length() > 0) o.put("set", set)
            if (b.pendingAdd.isNotEmpty()) o.put("images_add", JSONArray(b.pendingAdd))
            if (b.pendingRemove.isNotEmpty()) o.put("images_remove", JSONArray(b.pendingRemove))
            o
        }))
        out.put("tastings", JSONArray(tastings.map { t ->
            val o = JSONObject().put("beer_uid", t.beerUid).put("user_id", t.userId) // someone else's when entered for them
            if (t.pendingDelete) return@map o.put("delete", true)
            val set = JSONObject()
            for (f in fields(t.dirty)) set.put(f, tastingValue(t, f))
            o.put("set", set)
        }))
        return out.toString()
    }

    fun fields(dirty: String) = dirty.split(',').filter { it.isNotEmpty() }

    private fun beerValue(b: ServerBeer, f: String): Any = when (f) {
        "name" -> b.name; "brewery" -> b.brewery; "style" -> b.style; "country" -> b.country
        "abv" -> b.abv.orNull(); "ibu" -> b.ibu.orNull(); "blg" -> b.blg.orNull()
        "ebc" -> b.ebc; "bottle_size" -> b.bottleSize; "barcode" -> b.barcode
        else -> error("unknown beer field $f")
    }

    private fun tastingValue(t: ServerTasting, f: String): Any = when (f) {
        "rating" -> t.rating; "notes" -> t.notes; "date" -> t.date; "place" -> t.place
        "lat" -> t.lat.orNull(); "lng" -> t.lng.orNull(); "count" -> t.count; "price" -> t.price.orNull()
        "currency" -> t.currency; "wish" -> t.wish; "tags" -> t.tags; "buy_again" -> t.buyAgain ?: JSONObject.NULL; "occasion" -> t.occasion
        else -> error("unknown tasting field $f")
    }

    // JSONObject.put(key, null) would drop the key; the server needs an explicit null to clear a number
    private fun Double?.orNull(): Any = this ?: JSONObject.NULL

    private fun user(u: JSONObject) = User(u.getLong("id"), u.str("username"), u.str("display_name"), u.optBoolean("is_admin"), u.optBoolean("can_proxy"))
    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
    private fun JSONArray.strings() = (0 until length()).map { getString(it) }
    private fun JSONObject.str(k: String) = if (isNull(k)) "" else optString(k)
    private fun JSONObject.num(k: String) = if (isNull(k)) null else optDouble(k).takeUnless { it.isNaN() }
}
