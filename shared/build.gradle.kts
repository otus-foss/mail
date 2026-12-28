plugins {
    id("otus.kmp-app")
    alias(libs.plugins.kotlinSerialization)
    alias(appLibs.plugins.sqldelight)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material)
            implementation(libs.compose.ui)
            implementation(libs.compose.resources)
            implementation(libs.navigation.event.compose)
            implementation(libs.kotlinx.datetime)
            implementation(libs.otus.models)
            api(libs.otus.jmap)
            api(libs.otus.avatar)
            api(libs.otus.avatar.ui)
            api(libs.otus.storage)
            api(libs.otus.dateformat)
            api(libs.otus.designsystem)
            api(libs.otus.settings)
            api(libs.otus.accounts)
            api(libs.otus.jmap.push)
            implementation(libs.otus.jscontact)
            implementation(libs.otus.jmap.calendars)
            implementation(libs.otus.jmap.contacts)
            implementation(libs.ktor.client.core)
            implementation(appLibs.ktor.network)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.io)
            implementation(appLibs.sqldelight.runtime)
        }
        androidMain.dependencies { implementation(libs.ktor.client.okhttp) }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
            implementation(appLibs.sqldelight.native.driver)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.ktor.client.mock)
            implementation(libs.kotlinx.coroutines.test)
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.robolectric)
            implementation(appLibs.sqldelight.sqlite.driver)
            // MailPageSaverTest lists every kind of page through sealedSubclasses.
            implementation(kotlin("reflect"))
        }
    }
}

// The tests in com.otusfoss.mail.live drive the server these -Dotus.live.* properties name; without
// them they are skipped. See docs/live-servers.md.
val liveServer = providers.systemPropertiesPrefixedBy("otus.live.")
tasks.withType<Test>().configureEach {
    systemProperties(liveServer.get())
    // The tests share one server's accounts, so they run one after another.
    if (liveServer.get().isNotEmpty()) maxParallelForks = 1
}

// The device's copy of each login's mail. SqlMailCache in core/cache reads and writes it.
sqldelight {
    databases {
        create("MailDatabase") {
            packageName.set("com.otusfoss.mail.core.cache")
        }
    }
}

// Data files Mail ships with, such as its changelog and the sender list Inbox categories start from.
compose.resources { packageOfResClass = "com.otusfoss.mail.resources" }
