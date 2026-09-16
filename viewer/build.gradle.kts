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
    if (project.hasProperty("viewerSnapshot2")) args(project.property("viewerSnapshot2").toString())
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

// Every repository map is packaged and indexed, including user-created maps.
val viewerMaps = rootProject.fileTree("data/maps") { include("*.json") }
val generateMapIndex = tasks.register("generateMapIndex") {
    inputs.files(viewerMaps)
    val index = layout.buildDirectory.file("generated/map-index/maps/index.txt")
    outputs.file(index)
    doLast {
        val destination = index.get().asFile
        destination.parentFile.mkdirs()
        destination.writeText(viewerMaps.files.sortedBy { it.name }.joinToString("\n", postfix = "\n") { it.name })
    }
}
tasks.processResources {
    dependsOn(generateMapIndex)
    from(viewerMaps) { into("maps") }
    from(layout.buildDirectory.dir("generated/map-index"))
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
