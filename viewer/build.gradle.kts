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
    if (project.hasProperty("viewerSnapshot")) args(project.property("viewerSnapshot").toString())
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

// Bundle the demo maps so installed distributions also work outside the repository.
tasks.processResources {
    from(rootProject.file("data/maps/arena_01.json")) { into("maps") }
    from(rootProject.file("data/maps/control_01.json")) { into("maps") }
    from(rootProject.file("data/maps/combat_lab.json")) { into("maps") }
}

dependencies {
    implementation(project(":engine"))
    implementation(project(":batch"))
}

javafx {
    version = "25.0.4"
    modules = listOf("javafx.controls", "javafx.graphics")
}

// Optional statistics UI shares the batch runner and its bundled input resources.
tasks.register<JavaExec>("batchRun") {
    dependsOn(tasks.classes)
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("io.github.unofficialret3.cssim.viewer.BatchLauncher")
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

// Opens a real window and checks small runs; intentionally excluded from headless CI.
tasks.register<JavaExec>("batchDesktopSmokeCheck") {
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("io.github.unofficialret3.cssim.viewer.BatchWorkbenchSmokeCheck")
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    if (project.hasProperty("batchSnapshot")) args(project.property("batchSnapshot").toString())
}
