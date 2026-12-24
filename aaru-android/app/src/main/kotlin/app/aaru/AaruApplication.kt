package app.aaru

import android.app.Application
import androidx.lifecycle.ProcessLifecycleOwner
import app.aaru.data.session.OpenedReporter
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

    override fun onCreate() {
        super.onCreate()
        loadImagesWith { http.get() }
        opened.start(ProcessLifecycleOwner.get())
    }
}
