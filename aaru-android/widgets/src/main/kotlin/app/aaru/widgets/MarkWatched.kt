package app.aaru.widgets

import android.content.Context
import android.widget.Toast
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.action.ActionCallback
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.aaru.api.generated.models.ContinueEntry
import app.aaru.api.generated.models.EpisodeRef
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Marks the episode the check stood beside, whatever the widget shows by now.
 *
 * This runs in a broadcast, and Android ends an app whose broadcast takes ten seconds, as a save can on a
 * network that hangs. So [MarkWorker] does it, and does it again if it was cut off.
 */
internal class MarkWatched : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val item = checkNotNull(parameters[ITEM])
        val season = checkNotNull(parameters[SEASON])
        val number = checkNotNull(parameters[NUMBER])
        val input = Data
            .Builder()
            .putString(ITEM.name, item)
            .putInt(SEASON.name, season)
            .putInt(NUMBER.name, number)
            .build()
        val mark = OneTimeWorkRequestBuilder<MarkWorker>().setInputData(input).build()
        // A second tap on the way adds nothing.
        WorkManager
            .getInstance(context)
            .enqueueUniqueWork("widgets mark $item $season $number", ExistingWorkPolicy.KEEP, mark)
    }

    companion object {
        val ITEM = ActionParameters.Key<String>("item")
        val SEASON = ActionParameters.Key<Int>("season")
        val NUMBER = ActionParameters.Key<Int>("number")

        fun of(card: ContinueEntry): ActionParameters = actionParametersOf(
            ITEM to card.libraryItemId.toString(),
            SEASON to card.next.season,
            NUMBER to card.next.number
        )
    }
}

/** Not held back for a network: a change is saved now or not at all, here as in the app. */
internal class MarkWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val item = UUID.fromString(inputData.getString(MarkWatched.ITEM.name))
        val episode = EpisodeRef(
            inputData.getInt(MarkWatched.SEASON.name, 0),
            inputData.getInt(MarkWatched.NUMBER.name, 0)
        )
        if (!applicationContext.widgetEntry.widgets().markWatched(item, episode)) {
            withContext(Dispatchers.Main) {
                Toast.makeText(applicationContext, R.string.widget_not_saved, Toast.LENGTH_LONG).show()
            }
        }
        return Result.success()
    }
}
