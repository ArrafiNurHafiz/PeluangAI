import java.net.URI

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Same public HTTPS origin as FastAPI; no database or AI credentials belong in the APK.
val publicOrigin = providers.environmentVariable("PUBLIC_ORIGIN").orElse("").get()
if (publicOrigin.isNotEmpty()) {
    val url = runCatching { URI(publicOrigin) }.getOrNull()
    require(url != null && url.scheme == "https" && url.host != null && url.userInfo == null &&
        (url.port == -1 || (url.port in 1..65535 && url.port != 443)) &&
        publicOrigin == "https://${url.host.lowercase()}" + if (url.port == -1) "" else ":${url.port}") {
        "PUBLIC_ORIGIN harus berupa origin HTTPS huruf kecil tanpa kredensial, path, atau port default."
    }
}

android {
    namespace = "id.peluang"
    compileSdk = 35
    defaultConfig {
        applicationId = "id.peluang"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.0.0-beta.2"
        buildConfigField("String", "PUBLIC_ORIGIN", "\"$publicOrigin\"")
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions.unitTests.isIncludeAndroidResources = true
}

tasks.withType<Test>().configureEach {
    systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
    maxHeapSize = "1g"
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    val compose = platform("androidx.compose:compose-bom:2025.04.01")
    implementation(compose)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("com.squareup.okhttp3:okhttp-tls:4.12.0")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation(compose)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
