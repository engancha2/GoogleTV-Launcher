// Fake TV apps used only to test the launcher in an emulator (not part of the launcher).
// Build:  ../../gradlew -p . assembleDebug     Install: see README in this folder.
pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositories { google(); mavenCentral() }
}
rootProject.name = "DemoApps"
include(":app")
