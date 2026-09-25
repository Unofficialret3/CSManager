plugins {
    application
    id("org.openjfx.javafxplugin") version "0.1.0"
}

application {
    mainClass.set("io.github.unofficialret3.cssim.tools.mapeditor.MapEditorApp")
    applicationDefaultJvmArgs = listOf("--enable-native-access=javafx.graphics")
}

// Same convention as engine/build.gradle.kts: lets tests round-trip against the real
// bundled map files without depending on the test task's working directory.
tasks.test {
    systemProperty("cssim.dataDir", rootProject.layout.projectDirectory.dir("data").asFile.absolutePath)
}

// Explicit opt-in: this check opens a real window and is not part of headless CI.
tasks.register<JavaExec>("desktopSmokeCheck") {
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("io.github.unofficialret3.cssim.tools.mapeditor.MapEditorSmokeCheck")
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

// Batch-regenerates every data/maps/*.json map's stamped MapAnalysis file under
// data/maps/analysis/ - run after any change to the analyzer or to a bundled map.
tasks.register<JavaExec>("regenerateMapAnalysis") {
    dependsOn(tasks.classes)
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("io.github.unofficialret3.cssim.tools.mapeditor.RegenerateAnalysisCli")
    args(
        rootProject.layout.projectDirectory.dir("data/maps").asFile.absolutePath,
        rootProject.layout.projectDirectory.dir("data/maps/analysis").asFile.absolutePath
    )
}

dependencies {
    implementation(project(":engine"))
}

javafx {
    version = "25.0.4"
    modules = listOf("javafx.controls", "javafx.graphics")
}
