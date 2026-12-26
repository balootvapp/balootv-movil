package app.balootv.movil.trakt.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

// Copiados de balootv/app/src/main/java/com/nuvio/tv/data/remote/dto/trakt/TraktAuthDtos.kt (la tele), con los mismos
// nombres de campo. El secreto va siempre presente y vacío: la app de Trakt es de tipo PKCE y no tiene.

@JsonClass(generateAdapter = true)
data class TraktDeviceCodeRequestDto(
    @Json(name = "client_id") val clientId: String,
)

@JsonClass(generateAdapter = true)
data class TraktDeviceCodeResponseDto(
    @Json(name = "device_code") val deviceCode: String,
    @Json(name = "user_code") val userCode: String,
    @Json(name = "verification_url") val verificationUrl: String,
    @Json(name = "expires_in") val expiresIn: Int,
    @Json(name = "interval") val interval: Int,
) {
    // El código de dispositivo es la mitad de una credencial: fuera de los registros.
    override fun toString() = "TraktDeviceCodeResponseDto(userCode=$userCode, expiresIn=$expiresIn, interval=$interval)"
}

@JsonClass(generateAdapter = true)
data class TraktDeviceTokenRequestDto(
    @Json(name = "code") val code: String,
    @Json(name = "client_id") val clientId: String,
    @Json(name = "client_secret") val clientSecret: String = "",
)

@JsonClass(generateAdapter = true)
data class TraktRefreshTokenRequestDto(
    @Json(name = "refresh_token") val refreshToken: String,
    @Json(name = "client_id") val clientId: String,
    @Json(name = "client_secret") val clientSecret: String = "",
    @Json(name = "redirect_uri") val redirectUri: String,
    @Json(name = "grant_type") val grantType: String = "refresh_token",
) {
    override fun toString() = "TraktRefreshTokenRequestDto(redirectUri=$redirectUri)"
}

@JsonClass(generateAdapter = true)
data class TraktTokenResponseDto(
    @Json(name = "access_token") val accessToken: String,
    @Json(name = "token_type") val tokenType: String,
    @Json(name = "expires_in") val expiresIn: Long,
    @Json(name = "refresh_token") val refreshToken: String,
    @Json(name = "scope") val scope: String? = null,
    @Json(name = "created_at") val createdAt: Long,
) {
    // Nunca con los tokens dentro.
    override fun toString() = "TraktTokenResponseDto(expiresIn=$expiresIn, createdAt=$createdAt)"
}
