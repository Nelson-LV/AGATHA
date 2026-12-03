package com.hivend.agatha.data.remote.auth

import android.util.Log
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lo que el backend dice de la key de esta build (MOBILE_AUTH_GUIDE.md § 4):
 *
 * - `401 UNAUTHORIZED`: falta la key o ya no sirve (p. ej. se rotó y esta versión quedó vieja).
 *   No se arregla reintentando, así que [updateRequired] pasa a true y la app pide actualizarla.
 * - `403 FORBIDDEN`: la key es buena pero la ruta no está permitida para la app. Es un error de
 *   integración: se registra con la ruta para avisar a backend.
 * - Una respuesta 2xx confirma que la key sirve y apaga el aviso.
 *
 * Ninguno de los dos entra a la cola sin conexión: [com.hivend.agatha.data.remote.isRetryable]
 * ya trata todo 4xx distinto de 408 y 429 como definitivo.
 */
@Singleton
class ApiAccessMonitor internal constructor(
    private val logIntegrationError: (String) -> Unit,
) {

    @Inject constructor() : this({ message -> Log.e(TAG, message) })

    private val _updateRequired = MutableStateFlow(false)

    /** true desde que el backend rechazó la key de esta build con un 401. */
    val updateRequired: StateFlow<Boolean> = _updateRequired.asStateFlow()

    fun onResponse(path: String, code: Int) {
        when {
            code == 401 -> _updateRequired.value = true
            code == 403 -> logIntegrationError(
                "403 FORBIDDEN en $path: la key es válida pero la ruta no está permitida para la app. Avisar a backend.",
            )
            code in 200..299 -> _updateRequired.value = false
        }
    }

    private companion object {
        const val TAG = "AgathaApiKey"
    }
}
