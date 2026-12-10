import java.net.URI
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

val backendEnv = Properties().apply {
    providers.fileContents(rootProject.layout.projectDirectory.file(".env"))
        .asText.orNull?.reader()?.use { load(it) }
}

fun backendUrl(name: String, fallback: String = ""): String {
    val value = (providers.environmentVariable(name).orNull ?: backendEnv.getProperty(name) ?: fallback)
        .trim().removeSurrounding("\"").removeSurrounding("'")
    if (value.isEmpty()) return fallback

    val url = runCatching { URI(value) }.getOrNull()
    require(url != null && url.scheme in listOf("http", "https") && url.host != null &&
        url.port in -1..65535 && url.port != 0 && url.userInfo == null &&
        url.path in listOf("", "/") && url.query == null && url.fragment == null
    ) {
        "$name must be an HTTP(S) base URL without a path, query or credentials."
    }
    return value
}

val debugBackend = backendUrl("BACKEND_DEBUG_URL", "http://localhost:8000")
val releaseBackend = backendUrl("BACKEND_RELEASE_URL")

android {
    namespace = "com.example.sudosym"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.sudosym"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            buildConfigField("String", "BACKEND_URL", "\"$debugBackend\"")
        }
        release {
            buildConfigField("String", "BACKEND_URL", "\"$releaseBackend\"")
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        buildConfig = true
        viewBinding = true
    }
}

abstract class GenerateNetworkSecurityConfig : DefaultTask() {
    @get:Input
    abstract val backendUrl: Property<String>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        val address = backendUrl.get()
        require(address.isNotBlank()) {
            "Set BACKEND_RELEASE_URL in the project .env or environment before building release."
        }
        val uri = URI(address)
        val cleartextHost = if (uri.scheme == "http") {
            """
            |    <domain-config cleartextTrafficPermitted="true">
            |        <domain>${uri.host.removeSurrounding("[", "]")}</domain>
            |    </domain-config>
            """.trimMargin()
        } else {
            ""
        }
        val file = outputDirectory.file("xml/network_security_config.xml").get().asFile
        file.parentFile.mkdirs()
        file.writeText(
            """
            |<?xml version="1.0" encoding="utf-8"?>
            |<network-security-config>
            |    <base-config cleartextTrafficPermitted="false" />
            |$cleartextHost
            |</network-security-config>
            """.trimMargin()
        )
    }
}

androidComponents {
    onVariants { variant ->
        val task = tasks.register<GenerateNetworkSecurityConfig>(
            "generate${variant.name.replaceFirstChar { it.uppercaseChar() }}NetworkSecurityConfig"
        ) {
            backendUrl.set(if (variant.buildType == "debug") debugBackend else releaseBackend)
            outputDirectory.set(layout.buildDirectory.dir("generated/backend/${variant.name}"))
        }
        variant.sources.res?.addGeneratedSourceDirectory(task, GenerateNetworkSecurityConfig::outputDirectory)
    }
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)

    implementation(libs.okhttp)
    implementation(libs.retrofit)
    implementation(libs.converter.gson)

    // UI и корутины
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    // Эти обычно уже есть в новом проекте. Нужны для AppCompatActivity и FloatingActionButton
    implementation(libs.androidx.appcompat.v170)
    implementation(libs.material.v1120)
}
