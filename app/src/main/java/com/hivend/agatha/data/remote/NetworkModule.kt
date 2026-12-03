package com.hivend.agatha.data.remote

import com.hivend.agatha.BuildConfig
import com.hivend.agatha.data.remote.alerts.AlertsApi
import com.hivend.agatha.data.remote.auth.API_KEY_HEADER
import com.hivend.agatha.data.remote.auth.ApiAccessMonitor
import com.hivend.agatha.data.remote.auth.ApiKeyInterceptor
import com.hivend.agatha.data.remote.auth.AuthApi
import com.hivend.agatha.data.remote.dashboard.DashboardApi
import com.hivend.agatha.data.remote.devices.DevicesApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create

/**
 * Cliente HTTP compartido hacia el backend de AGATHA. Base: [BuildConfig.AGATHA_API_BASE_URL]
 * (solo HTTPS: Android bloquea el tráfico en claro desde la API 28 y la app no lo habilita).
 *
 * Cada API vive en su subpaquete (`data/remote/dashboard`, `data/remote/alerts`…) con su
 * interfaz Retrofit, sus DTOs y sus mappers, y se registra aquí con un `@Provides`: hoy la API
 * de tablero ([DashboardApi], gráficas de HU-4.2 y de "Ver sensores") y la de gestión de
 * alertas ([AlertsApi]: lista, detalle, clasificación, etiqueta y observaciones). Los
 * repositorios llaman a la API dentro de [apiCall] para recibir un [ApiResult] en lugar de
 * excepciones.
 *
 * Toda petición lleva la key de la app (`X-API-Key`, MOBILE_AUTH_GUIDE.md) desde un único
 * punto, [ApiKeyInterceptor]; la key sale de [BuildConfig.AGATHA_API_KEY] y nunca se escribe en
 * el log.
 */
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        // Un null donde la app espera un valor con default usa el default en vez de fallar (guía §10).
        coerceInputValues = true
    }

    @Provides
    @Singleton
    fun provideApiKeyInterceptor(accessMonitor: ApiAccessMonitor): ApiKeyInterceptor =
        ApiKeyInterceptor(BuildConfig.AGATHA_API_KEY, accessMonitor)

    @Provides
    @Singleton
    fun provideOkHttpClient(apiKeyInterceptor: ApiKeyInterceptor): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor(apiKeyInterceptor)
        .apply {
            if (BuildConfig.DEBUG) {
                // Va después del de la key para ver la petición tal como sale; la key se tapa
                // aunque alguien suba el nivel a HEADERS o BODY.
                addInterceptor(
                    HttpLoggingInterceptor()
                        .setLevel(HttpLoggingInterceptor.Level.BASIC)
                        .apply { redactHeader(API_KEY_HEADER) },
                )
            }
        }
        .build()

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient, json: Json): Retrofit = Retrofit.Builder()
        .baseUrl(BuildConfig.AGATHA_API_BASE_URL)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    @Provides
    @Singleton
    fun provideDashboardApi(retrofit: Retrofit): DashboardApi = retrofit.create()

    @Provides
    @Singleton
    fun provideAlertsApi(retrofit: Retrofit): AlertsApi = retrofit.create()

    @Provides
    @Singleton
    fun provideDevicesApi(retrofit: Retrofit): DevicesApi = retrofit.create()

    @Provides
    @Singleton
    fun provideAuthApi(retrofit: Retrofit): AuthApi = retrofit.create()
}
