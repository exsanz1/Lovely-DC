plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.google.services) apply false
}

// Keep Gradle build caches/outputs outside D:\CODE so Windows ReadOnly folder attributes
// on D:\CODE never cause AccessDeniedException during incremental task cleanup.
val externalBuildRoot = file("${System.getProperty("user.home")}/.gradle-builds/LdrCoupleWidget")
layout.buildDirectory.set(file("$externalBuildRoot/root"))

subprojects {
    layout.buildDirectory.set(file("$externalBuildRoot/${project.name}"))
}
