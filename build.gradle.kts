// AGP 9 has Kotlin support built in, so there is no kotlin-android plugin here.
// Declaring the Compose compiler plugin also aligns the Kotlin version for the whole build.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
