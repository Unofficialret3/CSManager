plugins {
    application
    id("org.openjfx.javafxplugin") version "0.1.0"
}

application {
    mainClass.set("io.github.unofficialret3.cssim.viewer.ViewerApp")
    applicationDefaultJvmArgs = listOf("--enable-native-access=javafx.graphics")
}

// Explicit opt-in: this check opens a real window and is not part of headless CI.
tasks.register<JavaExec>("desktopSmokeCheck") {
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("io.github.unofficialret3.cssim.viewer.ViewerSmokeCheck")
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

// Bundle the demo map so installed distributions also work outside the repository.
tasks.processResources {
    from(rootProject.file("data/maps/arena_01.json")) { into("maps") }
}

dependencies {
    implementation(project(":engine"))
}

javafx {
    version = "25.0.4"
    modules = listOf("javafx.controls", "javafx.graphics")
}
