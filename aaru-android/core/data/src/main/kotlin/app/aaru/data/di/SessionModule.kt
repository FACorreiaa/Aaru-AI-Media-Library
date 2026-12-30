package app.aaru.data.di

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import app.aaru.api.AaruClient
import app.aaru.api.AccountExports
import app.aaru.api.ImportUploads
import app.aaru.api.generated.DefaultApi
import app.aaru.data.account.Account
import app.aaru.data.account.AccountRepository
import app.aaru.data.account.ExportRepository
import app.aaru.data.account.Exports
import app.aaru.data.auth.AuthRepository
import app.aaru.data.auth.EmailAuth
import app.aaru.data.session.EncryptedTokenStore
import app.aaru.data.session.KeystoreTokenCipher
import app.aaru.data.session.SessionManager
import app.aaru.data.session.SessionScoped
import app.aaru.data.session.TokenStore
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import okhttp3.HttpUrl
import okhttp3.OkHttpClient

/** The server's address, which each flavor of the app gives. */
@Qualifier
public annotation class ApiUrl

@Module
@InstallIn(SingletonComponent::class)
internal abstract class SessionBindings {
    /** Empty until a repository adds itself with `@IntoSet`. */
    @Multibinds
    abstract fun scoped(): Set<SessionScoped>

    @Binds
    abstract fun emailAuth(auth: AuthRepository): EmailAuth

    @Binds
    abstract fun exports(exports: ExportRepository): Exports

    @Binds
    abstract fun account(account: AccountRepository): Account
}

@Module
@InstallIn(SingletonComponent::class)
internal object SessionModule {
    @Provides
    @Singleton
    fun tokenStore(
        @ApplicationContext context: Context,
        @IoDispatcher io: CoroutineDispatcher,
        @ApplicationScope scope: CoroutineScope
    ): TokenStore = EncryptedTokenStore(
        PreferenceDataStoreFactory.create(scope = scope) { context.preferencesDataStoreFile("session") },
        KeystoreTokenCipher(),
        io
    )

    /** The one client everything shares, image loading and the socket included. Only the server gets the session. */
    @Provides
    @Singleton
    fun http(@ApiUrl url: HttpUrl, session: SessionManager): OkHttpClient =
        AaruClient.http(server = url, token = session::token, onUnauthorized = session::rejected)

    @Provides
    @Singleton
    fun api(@ApiUrl url: HttpUrl, http: OkHttpClient): DefaultApi = AaruClient.api(url, http)

    @Provides
    @Singleton
    fun exports(@ApiUrl url: HttpUrl, http: OkHttpClient): AccountExports = AaruClient.exports(url, http)

    @Provides
    @Singleton
    fun uploads(@ApiUrl url: HttpUrl, http: OkHttpClient): ImportUploads = AaruClient.uploads(url, http)
}
