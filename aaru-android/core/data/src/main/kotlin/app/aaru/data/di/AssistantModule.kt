package app.aaru.data.di

import app.aaru.api.ChatThread
import app.aaru.api.ChatTurns
import app.aaru.api.generated.DefaultApi
import app.aaru.data.assistant.Assistant
import app.aaru.data.assistant.AssistantKeeper
import app.aaru.data.session.SessionScoped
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
internal abstract class AssistantModule {
    @Binds
    abstract fun assistant(assistant: AssistantKeeper): Assistant

    @Binds
    @IntoSet
    abstract fun forgets(assistant: AssistantKeeper): SessionScoped

    companion object {
        @Provides
        @Singleton
        fun thread(api: DefaultApi, @ApiUrl url: HttpUrl, http: OkHttpClient): ChatThread =
            ChatThread(api, ChatTurns(url, http))
    }
}
