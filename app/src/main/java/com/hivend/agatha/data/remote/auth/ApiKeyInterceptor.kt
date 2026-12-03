package com.hivend.agatha.data.remote.auth

import okhttp3.Interceptor
import okhttp3.Response

/** Encabezado con el que el backend identifica a la app (MOBILE_AUTH_GUIDE.md § 1). */
const val API_KEY_HEADER = "X-API-Key"

/**
 * Único punto por donde la key de la app sale hacia el backend: agrega [API_KEY_HEADER] a toda
 * petición del cliente compartido y avisa a [accessMonitor] del código de cada respuesta.
 *
 * La key viene fija en la build (`BuildConfig.AGATHA_API_KEY`, inyectada al compilar desde
 * local.properties o el CI, nunca desde el repositorio). Si la build no la trae, la petición sale
 * sin el encabezado: mientras el backend no la exija responde igual, y cuando la exija responderá
 * 401, que [accessMonitor] convierte en el aviso de actualizar la app.
 */
class ApiKeyInterceptor(
    private val apiKey: String,
    private val accessMonitor: ApiAccessMonitor,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val request = if (apiKey.isBlank()) {
            original
        } else {
            original.newBuilder().header(API_KEY_HEADER, apiKey).build()
        }
        val response = chain.proceed(request)
        accessMonitor.onResponse(request.url.encodedPath, response.code)
        return response
    }
}
