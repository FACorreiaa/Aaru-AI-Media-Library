package app.aaru.data.home

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Upsert
import app.aaru.api.AaruJson
import app.aaru.api.generated.models.CalendarEntry
import app.aaru.api.generated.models.DiscoverRow
import app.aaru.api.generated.models.Stats
import app.aaru.api.generated.models.StreakState
import app.aaru.api.generated.models.Tonight
import app.aaru.api.generated.models.UpNext
import app.aaru.api.generated.models.WatchingItem
import app.aaru.data.session.attempt
import javax.inject.Inject
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer

/** One part of Home as the server gave it, by name. */
@Entity(tableName = "home")
internal data class CachedPart(@PrimaryKey val name: String, val json: String)

@Dao
internal interface HomeDao {
    @Query("SELECT * FROM home")
    suspend fun parts(): List<CachedPart>

    @Upsert
    suspend fun save(part: CachedPart)

    @Query("DELETE FROM home WHERE name = :name")
    suspend fun delete(name: String)

    @Query("DELETE FROM home")
    suspend fun clear()
}

/** The last Home on the device, so it opens before the network answers, and without it. */
internal class HomeCache @Inject constructor(private val dao: HomeDao) {
    class Part<T>(val name: String, val json: KSerializer<T>)

    /** A part that cannot be read is only missing: the rest still opens. */
    suspend fun load(): HomeParts {
        val stored = attempt { dao.parts() }.orEmpty().associate { it.name to it.json }
        suspend fun <T> read(part: Part<T>): T? =
            stored[part.name]?.let { attempt { AaruJson.decodeFromString(part.json, it) } }
        return HomeParts(
            read(upNext),
            read(airing),
            read(week),
            read(discover),
            read(tonight),
            read(watching),
            read(streak)
        )
    }

    /** An answer holding something this version does not know cannot be written, and an older one must not stay for it. */
    suspend fun <T> save(part: Part<T>, value: T) {
        attempt { dao.save(CachedPart(part.name, AaruJson.encodeToString(part.json, value))) }
            ?: attempt { dao.delete(part.name) }
    }

    suspend fun clear() {
        attempt { dao.clear() }
    }

    companion object {
        val upNext = Part("up next", UpNext.serializer())
        val airing = Part("airing", ListSerializer(CalendarEntry.serializer()))
        val watching = Part("watching", ListSerializer(WatchingItem.serializer()))
        val week = Part("week", Stats.serializer())
        val discover = Part("discover", ListSerializer(DiscoverRow.serializer()))
        val tonight = Part("tonight", Tonight.serializer())
        val streak = Part("streak", StreakState.serializer())
    }
}
