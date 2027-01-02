package app.aaru.data.di

import app.aaru.api.AaruClient
import app.aaru.api.ChatAttachments
import app.aaru.api.ChatThread
import app.aaru.api.ChatTurns
import app.aaru.api.generated.DefaultApi
import app.aaru.data.assistant.Assistant
import app.aaru.data.assistant.AssistantKeeper
import app.aaru.data.assistant.ChatFiles
import app.aaru.data.assistant.ChatFilesKeeper
import app.aaru.data.assistant.ChatPicks
import app.aaru.data.assistant.Chats
import app.aaru.data.assistant.ChatsKeeper
import app.aaru.data.assistant.DeviceChatPicks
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

    @Binds
    abstract fun chats(chats: ChatsKeeper): Chats

    @Binds
    @IntoSet
    abstract fun chatsHeld(chats: ChatsKeeper): SessionScoped

    @Binds
    abstract fun files(files: ChatFilesKeeper): ChatFiles

    @Binds
    abstract fun picks(picks: DeviceChatPicks): ChatPicks

    companion object {
        @Provides
        @Singleton
        fun thread(api: DefaultApi, @ApiUrl url: HttpUrl, http: OkHttpClient): ChatThread =
            ChatThread(api, ChatTurns(url, http))

        @Provides
        @Singleton
        fun attachments(thread: ChatThread, @ApiUrl url: HttpUrl, http: OkHttpClient): ChatAttachments =
            ChatAttachments(thread, AaruClient.chatUploads(url, http))
    }
}
