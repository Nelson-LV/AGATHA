package com.hivend.agatha.data.remote.auth

import com.hivend.agatha.data.remote.apiCall
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/**
 * Al abrir la app pregunta al backend si la key de esta build sigue siendo válida
 * (`GET /api/auth/me`, MOBILE_AUTH_GUIDE.md § 5). No hace falta mirar el resultado: el
 * [ApiKeyInterceptor] ya le pasa el código a [ApiAccessMonitor], que enciende el aviso de
 * actualizar ante un 401. Sin conexión no pasa nada y se vuelve a comprobar en la próxima
 * apertura; las demás llamadas también lo detectan.
 */
@Singleton
class ApiKeyChecker @Inject constructor(
    private val authApi: AuthApi,
    private val json: Json,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun checkOnAppOpen() {
        scope.launch { apiCall(json) { authApi.me() } }
    }
}
