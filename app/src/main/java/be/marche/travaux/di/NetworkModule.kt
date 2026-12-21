package be.marche.travaux.di

import be.marche.travaux.BuildConfig
import be.marche.travaux.data.auth.SessionManager
import be.marche.travaux.data.remote.AuthInterceptor
import be.marche.travaux.data.remote.TaskApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    /** Responses can gain fields later: ignore the ones the app does not know. */
    @Provides
    @Singleton
    fun provideJson(): Json = Json { ignoreUnknownKeys = true }

    /** No HTTP logging: the requests carry the team code, the password and the token. */
    @Provides
    @Singleton
    fun provideOkHttpClient(sessions: SessionManager): OkHttpClient =
        OkHttpClient.Builder().addInterceptor(AuthInterceptor(sessions)).build()

    @Provides
    @Singleton
    fun provideTaskApi(client: OkHttpClient, json: Json): TaskApi =
        createTaskApi(BuildConfig.API_URL, client, json)
}

fun createTaskApi(baseUrl: String, client: OkHttpClient, json: Json): TaskApi =
    Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json; charset=utf-8".toMediaType()))
        .build()
        .create(TaskApi::class.java)
