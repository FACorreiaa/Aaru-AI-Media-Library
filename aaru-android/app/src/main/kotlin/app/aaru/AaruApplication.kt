package app.aaru

import android.app.Application
import android.content.res.Configuration
import androidx.lifecycle.ProcessLifecycleOwner
import app.aaru.data.session.OpenedReporter
import app.aaru.widgets.WidgetUpdates
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import okhttp3.OkHttpClient

@HiltAndroidApp
class AaruApplication : Application() {
    @Inject
    lateinit var opened: OpenedReporter

    @Inject
    lateinit var http: Lazy<OkHttpClient>

    @Inject
    lateinit var widgets: WidgetUpdates

    override fun onCreate() {
        super.onCreate()
        loadImagesWith { http.get() }
        opened.start(ProcessLifecycleOwner.get())
        widgets.start()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        widgets.restyled(newConfig)
    }
}
