package app.seerah.telemetry

import javax.inject.Qualifier

/** Deployment channel targeted by compile-time [TelemetryEndpointConfig]. */
enum class TelemetryChannel {
    TEST,
    STABLE,
}

/** Compile-time telemetry & feedback endpoint settings fixed per build type in `:app`. */
data class TelemetryEndpointConfig(
    val baseUrl: String,
    val channel: TelemetryChannel,
    val appVersion: String,
    val appVersionCode: Int,
) {
    init {
        require(baseUrl.startsWith("https://") || baseUrl.startsWith("http://localhost")) {
            "Telemetry baseUrl must use HTTPS: $baseUrl"
        }
        require(baseUrl.endsWith("/")) { "Telemetry baseUrl must end with '/': $baseUrl" }
        require(appVersion.isNotBlank()) { "Telemetry appVersion must not be blank." }
        require(appVersionCode > 0) { "Telemetry appVersionCode must be positive." }
    }
}

/** Qualifies the hardened [okhttp3.OkHttpClient] shared by `:core:telemetry` and signed Feedback sends. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class TelemetryConnection
