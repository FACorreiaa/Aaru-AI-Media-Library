package app.aaru.data.di

import app.aaru.api.AaruClient
import app.aaru.api.VoiceUploads
import app.aaru.data.session.SessionScoped
import app.aaru.data.voice.DeviceReplySpeaker
import app.aaru.data.voice.DeviceVoiceRecorder
import app.aaru.data.voice.ReplySpeaker
import app.aaru.data.voice.Voice
import app.aaru.data.voice.VoiceKeeper
import app.aaru.data.voice.VoiceRecorder
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Singleton
import okhttp3.HttpUrl
import okhttp3.OkHttpClient

@Module
@InstallIn(SingletonComponent::class)
internal abstract class VoiceModule {
    @Binds
    abstract fun voice(voice: VoiceKeeper): Voice

    @Binds
    @IntoSet
    abstract fun forgets(voice: VoiceKeeper): SessionScoped

    @Binds
    abstract fun recorder(recorder: DeviceVoiceRecorder): VoiceRecorder

    @Binds
    abstract fun speaker(speaker: DeviceReplySpeaker): ReplySpeaker

    companion object {
        @Provides
        @Singleton
        fun uploads(@ApiUrl url: HttpUrl, http: OkHttpClient): VoiceUploads = AaruClient.voice(url, http)
    }
}
