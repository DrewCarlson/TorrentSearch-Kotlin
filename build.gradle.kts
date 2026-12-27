plugins {
    alias(libs.plugins.multiplatform)
    alias(libs.plugins.serialization)
    alias(libs.plugins.dokka)
    //alias(libs.plugins.kotlinter)
    alias(libs.plugins.mavenPublish)
    alias(libs.plugins.poko)
}

allprojects {
    repositories {
        mavenCentral()
        google()
    }
}

version = System.getenv("GITHUB_REF")?.substringAfter("refs/tags/v", version.toString()) ?: version

kotlin {
    @OptIn(org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation::class)
    abiValidation()
    jvm()
    js {
        browser {
            testTask {
                useMocha {
                    timeout = "10000"
                }
            }
        }
        nodejs {
            testTask {
                useMocha {
                    timeout = "10000"
                }
            }
        }
    }
    macosArm64()
    mingwX64()
    linuxX64()
    linuxArm64()

    iosX64()
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        all {
            explicitApi()
            languageSettings.optIn("kotlin.RequiresOptIn")
            languageSettings.optIn("kotlinx.coroutines.ExperimentalCoroutinesApi")
        }

        commonMain {
            dependencies {
                api(libs.coroutines.core)
                api(libs.ktor.client.core)
                implementation(libs.serialization.json)
                implementation(libs.ktsoup.core)
            }
        }
        commonTest {
            dependencies {
                implementation(libs.coroutines.test)
                implementation(kotlin("test"))
                implementation(libs.ktor.client.mock)
            }
        }
        jvmTest {
            dependencies {
                implementation(kotlin("test"))
                implementation(kotlin("test-junit"))
                implementation(libs.ktor.client.okhttp)
                implementation(libs.ktor.client.logging)
            }
        }
        jsTest {
            dependencies {
                implementation(kotlin("test"))
                implementation(kotlin("test-js"))
                implementation(libs.ktor.client.js)
            }
        }

        val mingwX64Test = getByName("mingwX64Test")
        val macosArm64Test = getByName("macosArm64Test")
        val linuxX64Test = getByName("linuxX64Test")
        configure(listOf(mingwX64Test, macosArm64Test, linuxX64Test)) {
            dependencies {
                implementation(libs.ktor.client.curl)
            }
        }

        iosTest {
            dependencies {
                implementation(libs.ktor.client.darwin)
            }
        }
    }
}

dokka {
    moduleName = "TorrentSearch"
}
