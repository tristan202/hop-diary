package dk.hopdiary.data.server

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Local copies of the server's collections. [dirty] lists the API field names changed here and not yet confirmed by the
 * server; [edits] counts local changes, so a confirmation only clears a row nobody touched while the push was on its way.
 */
@Entity(tableName = "server_collections")
data class ServerCollection(
    @PrimaryKey val id: Long, // the server's id
    val name: String,
    val rev: Long = 0, // pull marker
    val members: String = "", // "<id>\t<display name>" per line
)

@Entity(tableName = "server_beers", indices = [Index(value = ["uid"], unique = true), Index("collectionId")])
data class ServerBeer(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uid: String,
    val collectionId: Long,
    val name: String = "",
    val brewery: String = "",
    val style: String = "",
    val country: String = "",
    val abv: Double? = null,
    val ibu: Double? = null,
    val blg: Double? = null,
    val ebc: String = "",
    val bottleSize: String = "",
    val barcode: String = "",
    val images: List<String> = emptyList(),
    val createdBy: Long = 0,
    val rev: Long = 0,
    val dirty: String = "",
    val pendingAdd: List<String> = emptyList(),
    val pendingRemove: List<String> = emptyList(),
    val pendingDelete: Boolean = false,
    val edits: Int = 0,
)

@Entity(tableName = "server_tastings", primaryKeys = ["beerUid", "userId"], indices = [Index("collectionId")])
data class ServerTasting(
    val beerUid: String,
    val userId: Long,
    val collectionId: Long,
    val rating: Double = 0.0,
    val notes: String = "",
    val date: String = "",
    val place: String = "",
    val lat: Double? = null,
    val lng: Double? = null,
    val count: Int = 1,
    val price: Double? = null,
    val currency: String = "",
    val wish: Boolean = false,
    @ColumnInfo(defaultValue = "") val tags: String = "",
    val buyAgain: Boolean? = null,
    @ColumnInfo(defaultValue = "") val occasion: String = "",
    val rev: Long = 0,
    val dirty: String = "",
    val pendingDelete: Boolean = false,
    val edits: Int = 0,
)

@Dao
interface ServerDao {
    @Query("SELECT * FROM server_collections ORDER BY name") fun collections(): Flow<List<ServerCollection>>
    @Query("SELECT * FROM server_collections ORDER BY name") suspend fun collectionsNow(): List<ServerCollection>
    @Query("SELECT * FROM server_beers WHERE collectionId = :c") fun beers(c: Long): Flow<List<ServerBeer>>
    @Query("SELECT * FROM server_beers WHERE collectionId = :c") suspend fun beersNow(c: Long): List<ServerBeer>
    @Query("SELECT * FROM server_tastings WHERE collectionId = :c") fun tastings(c: Long): Flow<List<ServerTasting>>
    @Query("SELECT * FROM server_tastings WHERE collectionId = :c") suspend fun tastingsNow(c: Long): List<ServerTasting>
    @Query("SELECT * FROM server_collections WHERE id = :id") suspend fun collection(id: Long): ServerCollection?
    @Query("SELECT * FROM server_beers") suspend fun allBeersNow(): List<ServerBeer>
    @Query("SELECT * FROM server_tastings") suspend fun allTastingsNow(): List<ServerTasting>
    @Query("SELECT * FROM server_beers WHERE uid = :uid") suspend fun beer(uid: String): ServerBeer?
    @Query("SELECT * FROM server_tastings WHERE beerUid = :uid AND userId = :user") suspend fun tasting(uid: String, user: Long): ServerTasting?

    @Upsert suspend fun upsertCollection(c: ServerCollection)
    @Upsert suspend fun upsertCollections(c: List<ServerCollection>)
    @Upsert suspend fun upsertBeer(b: ServerBeer)
    @Upsert suspend fun upsertBeers(b: List<ServerBeer>)
    @Upsert suspend fun upsertTasting(t: ServerTasting)
    @Upsert suspend fun upsertTastings(t: List<ServerTasting>)

    @Query("DELETE FROM server_beers WHERE uid IN (:uids)") suspend fun deleteBeers(uids: List<String>)
    @Query("DELETE FROM server_tastings WHERE beerUid IN (:uids)") suspend fun deleteTastingsOf(uids: List<String>)
    @Query("DELETE FROM server_tastings WHERE beerUid = :uid AND userId = :user") suspend fun deleteTasting(uid: String, user: Long)
    @Query("DELETE FROM server_collections WHERE id NOT IN (:keep)") suspend fun dropCollectionsExcept(keep: List<Long>)
    @Query("DELETE FROM server_beers WHERE collectionId NOT IN (:keep)") suspend fun dropBeersExcept(keep: List<Long>)
    @Query("DELETE FROM server_tastings WHERE collectionId NOT IN (:keep)") suspend fun dropTastingsExcept(keep: List<Long>)

    @Query("DELETE FROM server_collections") suspend fun clearCollections()
    @Query("DELETE FROM server_beers") suspend fun clearBeers()
    @Query("DELETE FROM server_tastings") suspend fun clearTastings()

    @Transaction suspend fun clearAll() { clearTastings(); clearBeers(); clearCollections() }
}
