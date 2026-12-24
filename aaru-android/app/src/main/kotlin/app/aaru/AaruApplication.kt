package app.aaru

import android.app.Application
import androidx.lifecycle.ProcessLifecycleOwner
import app.aaru.data.session.OpenedReporter
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class AaruApplication : Application() {
    @Inject
    lateinit var opened: OpenedReporter

    override fun onCreate() {
        super.onCreate()
        opened.start(ProcessLifecycleOwner.get())
    }
}
