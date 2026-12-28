package dk.hopdiary.data.server

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerJsonTest {
    private val uidA = "11111111-1111-4111-8111-111111111111"
    private val uidB = "22222222-2222-4222-8222-222222222222"

    @Test fun parsePullSplitsDeleted() {
        val p = ServerJson.parsePull(
            """{"rev":12,"beers":[
              {"uid":"$uidA","name":"Orval","brewery":"Orval","style":"","country":"Belgien","abv":6.2,"ibu":null,"blg":null,"ebc":"","bottle_size":"33 cl","barcode":"","images":["x.jpg"],"created_by":2,"deleted":false,"rev":10},
              {"uid":"$uidB","name":"Gone","brewery":"","style":"","country":"","abv":null,"ibu":null,"blg":null,"ebc":"","bottle_size":"","barcode":"","images":[],"created_by":1,"deleted":true,"rev":11}],
             "tastings":[
              {"beer_uid":"$uidA","user_id":2,"rating":3.5,"notes":"god","date":"2024-05-01","place":"","lat":null,"lng":null,"count":2,"price":null,"currency":"","wish":false,"deleted":false,"rev":10},
              {"beer_uid":"$uidA","user_id":1,"rating":0,"notes":"","date":"","place":"","lat":null,"lng":null,"count":1,"price":null,"currency":"","wish":true,"deleted":true,"rev":12}]}""",
            collectionId = 7,
        )
        assertEquals(12L, p.rev)
        assertEquals(1, p.beers.size)
        val b = p.beers[0]
        assertEquals("33 cl", b.bottleSize)
        assertEquals(listOf("x.jpg"), b.images)
        assertEquals(6.2, b.abv!!, 0.0)
        assertNull(b.ibu)
        assertEquals(7L, b.collectionId)
        assertEquals(2L, b.createdBy)
        assertEquals(setOf(uidB), p.deletedBeers)
        assertEquals(1, p.tastings.size)
        assertEquals(2, p.tastings[0].count)
        assertEquals(setOf(uidA to 1L), p.deletedTastings)
    }

    @Test fun pushSendsOnlyDirtyFields() {
        val json = JSONObject(ServerJson.push(7, listOf(ServerBeer(uid = uidA, collectionId = 7, name = "Ny", style = "IPA", abv = null, dirty = "name,abv")), emptyList()))
        assertEquals(7, json.getInt("collection"))
        val b = json.getJSONArray("beers").getJSONObject(0)
        assertEquals(uidA, b.getString("uid"))
        val set = b.getJSONObject("set")
        assertEquals(setOf("name", "abv"), set.keySet())
        assertEquals("Ny", set.getString("name"))
        assertTrue(set.isNull("abv"))
        assertFalse(b.has("images_add"))
    }

    @Test fun pushImagesAndDelete() {
        val json = JSONObject(ServerJson.push(1, listOf(
            ServerBeer(uid = uidA, collectionId = 1, pendingAdd = listOf("a.jpg"), pendingRemove = listOf("b.jpg")),
            ServerBeer(uid = uidB, collectionId = 1, pendingDelete = true, dirty = "name"),
        ), emptyList()))
        val beers = json.getJSONArray("beers")
        assertEquals("a.jpg", beers.getJSONObject(0).getJSONArray("images_add").getString(0))
        assertEquals("b.jpg", beers.getJSONObject(0).getJSONArray("images_remove").getString(0))
        assertFalse(beers.getJSONObject(0).has("set"))
        assertTrue(beers.getJSONObject(1).getBoolean("delete"))
        assertFalse(beers.getJSONObject(1).has("set"))
    }

    @Test fun pushTastingTypes() {
        val text = ServerJson.push(1, emptyList(), listOf(
            ServerTasting(beerUid = uidA, userId = 1, collectionId = 1, count = 2, wish = true, date = "", rating = 4.5, dirty = "count,wish,date,rating"),
            ServerTasting(beerUid = uidB, userId = 1, collectionId = 1, pendingDelete = true),
        ))
        assertTrue(text, "\"count\":2," in text || "\"count\":2}" in text)
        val t = JSONObject(text).getJSONArray("tastings")
        val set = t.getJSONObject(0).getJSONObject("set")
        assertEquals(uidA, t.getJSONObject(0).getString("beer_uid"))
        assertEquals(true, set.get("wish"))
        assertEquals("", set.getString("date"))
        assertEquals(4.5, set.getDouble("rating"), 0.0)
        assertTrue(t.getJSONObject(1).getBoolean("delete"))
    }

    @Test fun pushCarriesUserId() {
        val t = JSONObject(ServerJson.push(1, emptyList(), listOf(
            ServerTasting(beerUid = uidA, userId = 1, collectionId = 1, rating = 4.0, dirty = "rating"),
            ServerTasting(beerUid = uidA, userId = 2, collectionId = 1, pendingDelete = true),
        ))).getJSONArray("tastings")
        assertEquals(1L, t.getJSONObject(0).getLong("user_id"))
        assertEquals(2L, t.getJSONObject(1).getLong("user_id"))
    }

    @Test fun parsePushRejected() {
        val r = ServerJson.parsePush("""{"rev":9,"rejected":[{"uid":"u","reason":"has_other_tastings"},{"beer_uid":"v","reason":"unknown_beer"}]}""")
        assertEquals(9L, r.rev)
        assertEquals(listOf(Rejected("u", "has_other_tastings"), Rejected("v", "unknown_beer")), r.rejected)
    }

    @Test fun parseMeAndLogin() {
        val me = ServerJson.parseMe("""{"user":{"id":1,"username":"allan","display_name":"Lord Allan","is_admin":true},
            "collections":[{"id":3,"name":"Magnum Opus","members":[{"id":1,"display_name":"Lord Allan"},{"id":2,"display_name":"Lord Puddi"}]}]}""")
        assertEquals(User(1, "allan", "Lord Allan", true), me.user)
        assertEquals(listOf(ServerCollection(3, "Magnum Opus", 0, "1\tLord Allan\n2\tLord Puddi")), me.collections)
        val (token, user) = ServerJson.parseLogin("""{"token":"abc","user":{"id":2,"username":"puddi","display_name":"Lord Puddi","is_admin":false}}""")
        assertEquals("abc", token)
        assertEquals(2L, user.id)
        assertFalse(user.canProxy)
        assertTrue(ServerJson.parseLogin("""{"token":"t","user":{"id":2,"username":"puddi","display_name":"P","is_admin":false,"can_proxy":true}}""").second.canProxy)
    }

    @Test fun errorCode() {
        assertEquals("bad_login", ServerJson.errorCode("""{"ok":false,"error":"bad_login"}"""))
        assertNull(ServerJson.errorCode("<html>500</html>"))
    }

    @Test fun parsesTagsAndBuyAgainWithNull() {
        val t = { extra: String -> """{"beer_uid":"$uidA","user_id":1,"rating":4,"notes":"","date":"","place":"","lat":null,"lng":null,"count":1,"price":null,"currency":"","wish":false,"deleted":false,"rev":3$extra}""" }
        val p = ServerJson.parsePull("""{"rev":3,"beers":[],"tastings":[${t(",\"tags\":\"citrus\",\"buy_again\":null")},${t(",\"tags\":\"\",\"buy_again\":false").replace(uidA, uidB)}]}""", 1)
        assertEquals("citrus", p.tastings[0].tags)
        assertNull(p.tastings[0].buyAgain)
        assertEquals(false, p.tastings[1].buyAgain)
        // a 2.1 server sends neither
        assertNull(ServerJson.parsePull("""{"rev":3,"beers":[],"tastings":[${t("")}]}""", 1).tastings[0].buyAgain)
    }

    @Test fun pushesTagsAndBuyAgainNullExplicitly() {
        val set = JSONObject(ServerJson.push(1, emptyList(), listOf(
            ServerTasting(beerUid = uidA, userId = 1, collectionId = 1, tags = "citrus,dry", buyAgain = null, dirty = "tags,buy_again"),
        ))).getJSONArray("tastings").getJSONObject(0).getJSONObject("set")
        assertEquals("citrus,dry", set.getString("tags"))
        assertTrue(set.has("buy_again"))
        assertTrue(set.isNull("buy_again"))
    }

    @Test fun meNamesTheServersAiService() {
        val base = """{"user":{"id":1,"username":"a","display_name":"A","is_admin":false},"collections":[]"""
        assertEquals("Gemini", ServerJson.parseMe("$base,\"ai\":\"Gemini\"}").ai)
        assertEquals(null, ServerJson.parseMe("$base,\"ai\":null}").ai)
        assertEquals(null, ServerJson.parseMe("$base}").ai) // a 2.2 server
    }

    @Test fun parsesTheServersLabel() {
        val l = ServerJson.parseLabel("""{"ok":true,"label":{"name":"Pils","brewery":"Carlsberg","style":"","country":"DK","abv":4.6,"ibu":null,"size":"33 cl"}}""")
        assertEquals(dk.hopdiary.data.Vision.Label("Pils", "Carlsberg", "", "DK", 4.6, null, "33 cl"), l)
    }

    @Test fun serverAiErrorsBecomeVisionErrors() {
        assertTrue(ServerJson.aiError(ApiError(502, "ai_bad_key")) is dk.hopdiary.data.Vision.BadKey)
        assertTrue(ServerJson.aiError(ApiError(502, "ai_quota")) is dk.hopdiary.data.Vision.Quota)
        assertTrue(ServerJson.aiError(ApiError(429, "ai_limit")) is dk.hopdiary.data.Vision.DailyLimit)
        assertTrue(ServerJson.aiError(ApiError(502, "ai_failed")) is ApiError)
    }

    @Test fun meSaysWhereBeersCanBeSentAndWhatWaits() {
        val s = ServerJson.parseMe("""{"user":{"id":1,"username":"allan","display_name":"Lord Allan","is_admin":true},"ai":null,
            "collections":[{"id":3,"name":"Magnum Opus","owner_id":0,"owner":"","members":[],"guests":[{"id":9,"display_name":"Lord Bo"}]},
                {"id":4,"name":"Shared","owner_id":2,"owner":"Lord Puddi","members":[]},{"id":5,"name":"Allans","owner_id":1,"owner":"Lord Allan","members":[]}],
            "others":[{"id":6,"name":"Puddis","owner_id":2,"owner":"Lord Puddi"}],
            "requests":[{"id":7,"incoming":true,"user":"Lord Bo","owner":"Lord Allan","collection":"Allans","move":true,"status":"pending","n":12,"done":0,"kept":0}]}""").sending
        assertEquals(listOf(5L to false, 4L to true, 6L to true), s.targets(3, me = 1).map { it.target.id to it.approval })
        assertEquals(mapOf(9L to "Lord Bo"), s.guests[3])
        assertEquals(listOf(Request(7, true, "Lord Bo", "Lord Allan", "Allans", true, "pending", 12, 0, 0)), s.requests)
        val old = ServerJson.parseMe("""{"user":{"id":1,"username":"a","display_name":"A","is_admin":false},"collections":[{"id":3,"name":"X","members":[]},{"id":4,"name":"Y","members":[]}]}""").sending
        assertEquals(listOf(4L to false), old.targets(3, 1).map { it.target.id to it.approval }) // a 2.8 server
    }

    @Test fun requestBeersBecomeLines() = assertEquals(listOf("Ale · Rise · ★ 4 · 2024-05-04", "Two · ★ 3.5"), ServerJson.parseRequest(
        """{"ok":true,"beers":[{"name":"Ale","brewery":"Rise","style":"","rating":4,"date":"2024-05-04"},{"name":"Two","brewery":"","style":"","rating":3.5,"date":""}]}"""))
}
