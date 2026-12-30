package app.aaru.data.books

import app.aaru.api.generated.DefaultApi
import app.aaru.data.CallResult
import app.aaru.data.call
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/** The user's reading this year (BOOK-002). */
public interface BooksYear {
    /** How many books were finished since January, where the user is. Only the server knows when each one was. */
    public suspend fun read(): CallResult<Int>
}

internal class BooksYearRepository @Inject constructor(private val api: DefaultApi, private val clock: Clock) :
    BooksYear {
    override suspend fun read(): CallResult<Int> = call({
        api.getStats(year = LocalDate.now(clock).year, tz = clock.zone.id)
    }) { it.body()?.totals?.booksFinished }
}
