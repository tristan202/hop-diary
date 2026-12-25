package dk.hopdiary.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import dk.hopdiary.data.server.ServerBeer
import dk.hopdiary.data.server.ServerCollection
import dk.hopdiary.data.server.ServerDao
import dk.hopdiary.data.server.ServerTasting

/** One beer. Numbers are null when not filled in (the old app used -1). [images] are file names in filesDir/images. */
@Entity(tableName = "beers")
data class Beer(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String = "",
    val brewery: String = "",
    val style: String = "",
    val country: String = "",
    val place: String = "",
    val rating: Double = 0.0,
    val date: String = "", // yyyy-MM-dd
    val abv: Double? = null,
    val ibu: Double? = null,
    val blg: Double? = null,
    val ebc: String = "",
    val price: Double? = null,
    val currency: String = "",
    val bottleSize: String = "",
    val count: Int = 1,
    val notes: String = "",
    val images: List<String> = emptyList(),
    @ColumnInfo(defaultValue = "") val barcode: String = "", // EAN/UPC, digits only
    val lat: Double? = null, // where it was tasted; from the phone's location or by looking up [place]
    val lng: Double? = null,
    val created: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "") val uid: String = java.util.UUID.randomUUID().toString(), // same beer on every phone (sync)
    @ColumnInfo(defaultValue = "0") val updated: Long = System.currentTimeMillis(), // last edit; the newest wins when syncing
    @ColumnInfo(defaultValue = "0") val wish: Boolean = false, // on the wishlist: not tasted yet, left out of stats, map, calendar and achievements
    @ColumnInfo(defaultValue = "") val tags: String = "", // flavor keys, comma-separated (Flavors)
    val buyAgain: Boolean? = null, // would buy again; null: not answered
    @ColumnInfo(defaultValue = "") val occasion: String = "", // tasted "private", with the "lodge", or "both"; "": not marked
) {
    val dupKey get() = listOf(name, brewery, date).joinToString("|").lowercase()

    companion object {
        val OCCASIONS = listOf("private", "lodge")
    }
}

/** Tasted privately, with the lodge, or both ways; the same rules as the web app's core/occasion.js. */
object Occasion {
    fun parse(v: String?) = v?.trim()?.takeIf { it in Beer.OCCASIONS || it == "both" }.orEmpty()

    fun has(v: String, o: String) = v == o || v == "both"

    /** [v] with [o] switched on or off. */
    fun toggle(v: String, o: String): String {
        val on = Beer.OCCASIONS.filter { has(v, it) != (it == o) }
        return if (on.size == 2) "both" else on.firstOrNull().orEmpty()
    }
}

class Converters {
    @TypeConverter fun fromList(v: List<String>) = v.joinToString("\n")
    @TypeConverter fun toList(v: String) = v.split("\n").filter { it.isNotEmpty() }
}

@Dao
interface BeerDao {
    @Query("SELECT * FROM beers")
    fun all(): Flow<List<Beer>>

    @Query("SELECT * FROM beers")
    suspend fun snapshot(): List<Beer>

    @Upsert suspend fun upsert(beer: Beer)
    @Insert suspend fun insertAll(beers: List<Beer>)
    @Delete suspend fun delete(beer: Beer)
    @Query("SELECT * FROM beers WHERE uid = :uid") suspend fun byUid(uid: String): Beer?
}

@Database(entities = [Beer::class, ServerCollection::class, ServerBeer::class, ServerTasting::class], version = 8)
@TypeConverters(Converters::class)
abstract class BeerDb : RoomDatabase() {
    abstract fun beers(): BeerDao
    abstract fun server(): ServerDao

    companion object {
        @Volatile private var instance: BeerDb? = null
        private val ADD_COORDS = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE beers ADD COLUMN lat REAL")
                db.execSQL("ALTER TABLE beers ADD COLUMN lng REAL")
            }
        }
        private val ADD_SYNC = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE beers ADD COLUMN uid TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE beers ADD COLUMN updated INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE beers SET uid = lower(hex(randomblob(16))), updated = created")
            }
        }
        private val ADD_WISH = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) = db.execSQL("ALTER TABLE beers ADD COLUMN wish INTEGER NOT NULL DEFAULT 0")
        }
        private val ADD_BARCODE = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) = db.execSQL("ALTER TABLE beers ADD COLUMN barcode TEXT NOT NULL DEFAULT ''")
        }
        // the server's collections live beside the phone's own beers; the beers table is not touched
        internal val ADD_SERVER = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) = SERVER_TABLES.forEach(db::execSQL)
        }
        // flavor words and "would buy again", on the phone's own beers and on server tastings alike
        internal val ADD_FLAVORS = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (t in listOf("beers", "server_tastings")) {
                    db.execSQL("ALTER TABLE $t ADD COLUMN tags TEXT NOT NULL DEFAULT ''")
                    db.execSQL("ALTER TABLE $t ADD COLUMN buyAgain INTEGER")
                }
            }
        }
        internal val ADD_OCCASION = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (t in listOf("beers", "server_tastings")) db.execSQL("ALTER TABLE $t ADD COLUMN occasion TEXT NOT NULL DEFAULT ''")
            }
        }
        fun get(ctx: Context) = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(ctx.applicationContext, BeerDb::class.java, "hopdiary.db").addMigrations(ADD_BARCODE, ADD_COORDS, ADD_SYNC, ADD_WISH, ADD_SERVER, ADD_FLAVORS, ADD_OCCASION).build().also { instance = it }
        }
    }
}

// copied from schemas/dk.hopdiary.data.BeerDb/6.json
private val SERVER_TABLES = listOf(
    "CREATE TABLE IF NOT EXISTS `server_collections` (`id` INTEGER NOT NULL, `name` TEXT NOT NULL, `rev` INTEGER NOT NULL, `members` TEXT NOT NULL, PRIMARY KEY(`id`))",
    "CREATE TABLE IF NOT EXISTS `server_beers` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `uid` TEXT NOT NULL, `collectionId` INTEGER NOT NULL, `name` TEXT NOT NULL, `brewery` TEXT NOT NULL, `style` TEXT NOT NULL, `country` TEXT NOT NULL, `abv` REAL, `ibu` REAL, `blg` REAL, `ebc` TEXT NOT NULL, `bottleSize` TEXT NOT NULL, `barcode` TEXT NOT NULL, `images` TEXT NOT NULL, `createdBy` INTEGER NOT NULL, `rev` INTEGER NOT NULL, `dirty` TEXT NOT NULL, `pendingAdd` TEXT NOT NULL, `pendingRemove` TEXT NOT NULL, `pendingDelete` INTEGER NOT NULL, `edits` INTEGER NOT NULL)",
    "CREATE UNIQUE INDEX IF NOT EXISTS `index_server_beers_uid` ON `server_beers` (`uid`)",
    "CREATE INDEX IF NOT EXISTS `index_server_beers_collectionId` ON `server_beers` (`collectionId`)",
    "CREATE TABLE IF NOT EXISTS `server_tastings` (`beerUid` TEXT NOT NULL, `userId` INTEGER NOT NULL, `collectionId` INTEGER NOT NULL, `rating` REAL NOT NULL, `notes` TEXT NOT NULL, `date` TEXT NOT NULL, `place` TEXT NOT NULL, `lat` REAL, `lng` REAL, `count` INTEGER NOT NULL, `price` REAL, `currency` TEXT NOT NULL, `wish` INTEGER NOT NULL, `rev` INTEGER NOT NULL, `dirty` TEXT NOT NULL, `pendingDelete` INTEGER NOT NULL, `edits` INTEGER NOT NULL, PRIMARY KEY(`beerUid`, `userId`))",
    "CREATE INDEX IF NOT EXISTS `index_server_tastings_collectionId` ON `server_tastings` (`collectionId`)",
)
