package app.seerah.userdata

/**
 * Four ascending reader text sizes corresponding to `SeerahTextSizeControl` options.
 *
 * @property wireName Canonical serialized value in `display-settings.json`.
 * @property scaleFactor Multiplier applied on top of base reading typography sizes.
 */
enum class ReaderTextSize(val wireName: String, val scaleFactor: Float) {
    SMALL("small", 0.85f),
    MEDIUM("medium", 1.0f),
    LARGE("large", 1.18f),
    EXTRA_LARGE("extra-large", 1.38f),
}

/** Locally persisted visual display settings, stored separately from `explore-session.json`. */
data class DisplaySettings(val readerTextSize: ReaderTextSize = ReaderTextSize.MEDIUM)
