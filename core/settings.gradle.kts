// Lets :core build alone (gradle -p core test) without the Android SDK. Ignored by the root build.
pluginManagement {
    repositories { mavenCentral(); gradlePluginPortal() }
    plugins { id("org.jetbrains.kotlin.jvm") version "2.4.21" }
}
dependencyResolutionManagement { repositories { mavenCentral() } }
rootProject.name = "core"
