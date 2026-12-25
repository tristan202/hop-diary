package dk.hopdiary.data

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dk.hopdiary.data.server.ServerBeer
import dk.hopdiary.data.server.ServerTasting
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val name = "migration-test.db"

    @get:Rule val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), BeerDb::class.java)

    @Test fun migrate5to6KeepsLocalBeers() {
        helper.createDatabase(name, 5).use { db ->
            db.execSQL(
                """INSERT INTO beers (id, name, brewery, style, country, place, rating, date, abv, ibu, blg, ebc, price, currency, bottleSize,
                   count, notes, images, barcode, lat, lng, created, uid, updated, wish)
                   VALUES (7, 'Orval', 'Orval', 'Trappist', 'Belgien', 'Bar', 4.5, '2024-05-01', 6.2, 36, NULL, '', 35, 'DKK', '33 cl',
                   2, 'god', 'a.jpg' || char(10) || 'b.jpg', '5410', 55.6, 12.5, 1000, 'u-1', 2000, 1)""",
            )
        }
        helper.runMigrationsAndValidate(name, 6, true, BeerDb.ADD_SERVER).use { db ->
            db.query("SELECT name, images, wish, lat, uid, updated, count FROM beers WHERE id = 7").use { c ->
                c.moveToFirst()
                assertEquals("Orval", c.getString(0))
                assertEquals("a.jpg\nb.jpg", c.getString(1))
                assertEquals(1, c.getInt(2))
                assertEquals(55.6, c.getDouble(3), 0.0)
                assertEquals("u-1", c.getString(4))
                assertEquals(2000L, c.getLong(5))
                assertEquals(2, c.getInt(6))
            }
            for (t in listOf("server_beers", "server_tastings", "server_collections")) {
                db.query("SELECT COUNT(*) FROM $t").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
            }
        }
    }

    @Test fun serverTablesAcceptRows() = runBlocking {
        helper.createDatabase(name, 5).close()
        helper.runMigrationsAndValidate(name, 8, true, BeerDb.ADD_SERVER, BeerDb.ADD_FLAVORS, BeerDb.ADD_OCCASION).close()
        val db = Room.databaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, BeerDb::class.java, name)
            .addMigrations(BeerDb.ADD_SERVER, BeerDb.ADD_FLAVORS, BeerDb.ADD_OCCASION).build()
        try {
            val dao = db.server()
            dao.upsertBeer(ServerBeer(uid = "u", collectionId = 1, name = "Pils", images = listOf("x.jpg"), dirty = "name", edits = 1))
            dao.upsertTasting(ServerTasting(beerUid = "u", userId = 2, collectionId = 1, rating = 3.5))
            assertEquals(listOf("x.jpg"), dao.beer("u")!!.images)
            assertEquals(3.5, dao.tasting("u", 2)!!.rating, 0.0)
        } finally { db.close() }
    }

    @Test fun migrate6to7KeepsRowsWithoutFlavors() {
        helper.createDatabase(name, 6).use { db ->
            db.execSQL("INSERT INTO beers (id, name, brewery, style, country, place, rating, date, ebc, currency, bottleSize, count, notes, images, created) " +
                "VALUES (1, 'Pils', '', '', '', '', 3, '', '', '', '', 1, '', '', 0)")
            db.execSQL("INSERT INTO server_tastings (beerUid, userId, collectionId, rating, notes, date, place, count, currency, wish, rev, dirty, pendingDelete, edits) " +
                "VALUES ('u', 2, 1, 4, 'god', '', '', 1, '', 0, 9, '', 0, 0)")
        }
        helper.runMigrationsAndValidate(name, 7, true, BeerDb.ADD_FLAVORS).use { db ->
            for (t in listOf("beers", "server_tastings")) db.query("SELECT tags, buyAgain FROM $t").use { c ->
                c.moveToFirst()
                assertEquals("", c.getString(0))
                assertEquals(true, c.isNull(1))
            }
        }
    }

    @Test fun migrate7to8KeepsRowsUnmarked() {
        helper.createDatabase(name, 7).use { db ->
            db.execSQL("INSERT INTO beers (id, name, brewery, style, country, place, rating, date, ebc, currency, bottleSize, count, notes, images, created, tags) " +
                "VALUES (1, 'Pils', '', '', '', 'Hjemme', 3, '', '', '', '', 1, '', '', 0, 'dry')")
            db.execSQL("INSERT INTO server_tastings (beerUid, userId, collectionId, rating, notes, date, place, count, currency, wish, rev, dirty, pendingDelete, edits, tags) " +
                "VALUES ('u', 2, 1, 3, 'god', '', 'Hjemme', 1, '', 0, 9, '', 0, 0, 'dry')")
        }
        helper.runMigrationsAndValidate(name, 8, true, BeerDb.ADD_OCCASION).use { db ->
            for (t in listOf("beers", "server_tastings")) db.query("SELECT occasion, place, tags, rating FROM $t").use { c ->
                c.moveToFirst()
                assertEquals("", c.getString(0))
                assertEquals("Hjemme", c.getString(1))
                assertEquals("dry", c.getString(2))
                assertEquals(3.0, c.getDouble(3), 0.0)
            }
        }
    }
}
