package app.aaru.di

import app.aaru.BuildConfig
import app.aaru.data.di.ApiUrl
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/** Which server this flavor talks to. */
@Module
@InstallIn(SingletonComponent::class)
internal object ServerModule {
    @Provides
    @ApiUrl
    fun url(): HttpUrl = BuildConfig.API_URL.toHttpUrl()
}
