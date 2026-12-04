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
) {
    val dupKey get() = listOf(name, brewery, date).joinToString("|").lowercase()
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

@Database(entities = [Beer::class], version = 5)
@TypeConverters(Converters::class)
abstract class BeerDb : RoomDatabase() {
    abstract fun beers(): BeerDao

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
        fun get(ctx: Context) = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(ctx.applicationContext, BeerDb::class.java, "hopdiary.db").addMigrations(ADD_BARCODE, ADD_COORDS, ADD_SYNC, ADD_WISH).build().also { instance = it }
        }
    }
}
