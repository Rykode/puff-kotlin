plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
    `maven-publish`
}

group = "rykode.puff"

android {
    namespace = "rykode.puff"
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig { minSdk = 24 }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    testOptions { unitTests.isIncludeAndroidResources = true }
    publishing { singleVariant("release") { withSourcesJar() } }
}

dependencies {
    api(platform("androidx.compose:compose-bom:2026.11.01"))
    api("androidx.compose.foundation:foundation")
    api("androidx.compose.ui:ui")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("org.robolectric:robolectric:4.16")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

publishing {
    publications {
        register<MavenPublication>("release") {
            artifactId = "puff"
            afterEvaluate { from(components["release"]) }
            pom {
                name = "Puff"
                description = "An animation system for Jetpack Compose apps."
                url = "https://github.com/Rykode/puff-kotlin"
                licenses {
                    license {
                        name = "MIT"
                        url = "https://github.com/Rykode/puff-kotlin/blob/main/LICENSE"
                    }
                }
            }
        }
    }
    // The release job puts this folder on the maven branch.
    repositories { maven(layout.buildDirectory.dir("maven")) { name = "branch" } }
}
