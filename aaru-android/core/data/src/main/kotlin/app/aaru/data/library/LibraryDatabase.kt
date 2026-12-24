package app.aaru.data.library

import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.RoomDatabase
import androidx.room3.Transaction
import androidx.room3.Upsert
import app.aaru.data.home.CachedPart
import app.aaru.data.home.HomeDao

/** One library item as the server gave it, kept whole: the app reads the shelf from memory. */
@Entity(tableName = "entry")
internal data class CachedEntry(@PrimaryKey val id: String, val json: String)

/** The one row that says how far the entries beside it are synced. */
@Entity(tableName = "sync")
internal data class CachedSync(val token: String, @PrimaryKey val row: Int = 0)

@Dao
internal abstract class LibraryDao {
    @Query("SELECT json FROM entry")
    abstract suspend fun entries(): List<String>

    @Query("SELECT token FROM sync")
    abstract suspend fun token(): String?

    /** Entries and token change together: a token ahead of its entries would hide what is missing. */
    @Transaction
    open suspend fun save(changed: List<CachedEntry>, deleted: List<String>, token: String?) {
        upsert(changed)
        deleted.forEach { delete(it) }
        if (token == null) deleteToken() else upsert(CachedSync(token))
    }

    @Transaction
    open suspend fun clear() {
        deleteEntries()
        deleteToken()
    }

    @Upsert
    protected abstract suspend fun upsert(entries: List<CachedEntry>)

    @Upsert
    protected abstract suspend fun upsert(sync: CachedSync)

    @Query("DELETE FROM entry WHERE id = :id")
    protected abstract suspend fun delete(id: String)

    @Query("DELETE FROM entry")
    protected abstract suspend fun deleteEntries()

    @Query("DELETE FROM sync")
    protected abstract suspend fun deleteToken()
}

/** A cache and nothing more: a new version starts it empty, and the next sync fills it. */
@Database(entities = [CachedEntry::class, CachedSync::class, CachedPart::class], version = 2, exportSchema = false)
internal abstract class LibraryDatabase : RoomDatabase() {
    abstract fun library(): LibraryDao

    abstract fun home(): HomeDao
}
