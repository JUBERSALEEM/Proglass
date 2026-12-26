// ProGlass — root build script.
// Versions pinned for a reproducible Play Store build:
//   Android Gradle Plugin 8.7.3 · Kotlin 2.0.21 · Compose BOM 2024.10.01
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
