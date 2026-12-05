package com.hivend.agatha.data.remote.auth

import kotlinx.serialization.Serializable
import retrofit2.http.GET

/** Comprobación de la key de la app (MOBILE_AUTH_GUIDE.md § 5). */
interface AuthApi {

    /** 200 `{"principal": "mobile"}` si la key sirve; 401 si esta versión ya no es aceptada. */
    @GET("api/auth/me")
    suspend fun me(): AuthPrincipalDto
}

@Serializable
data class AuthPrincipalDto(val principal: String)
