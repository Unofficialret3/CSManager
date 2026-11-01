plugins {
    application
    id("org.openjfx.javafxplugin") version "0.1.0"
}

dependencies {
    implementation(project(":persistence"))
}

application {
    mainClass.set("io.github.unofficialret3.cssim.viewer.ViewerApp")
    applicationDefaultJvmArgs = listOf("--enable-native-access=javafx.graphics")
}

// Same convention as batch/build.gradle.kts and engine/build.gradle.kts: Gradle's
// default JavaExec/application working directory is this project directory, not the
// repo root, so ViewerApp resolves its optional gameplan-tactics directory (roadmap I,
// P8d) through this property rather than a bare relative path.
tasks.named<JavaExec>("run") {
    systemProperty("cssim.dataDir", rootProject.layout.projectDirectory.dir("data").asFile.absolutePath)
}

// org.openjfx.javafxplugin only patches the task literally named "run" with the
// --module-path/--add-modules args JavaFX needs when launched via classpath; every
// other JavaExec task we register below (matchRun, batchRun, the *SmokeCheck tasks)
// opens a real javafx.application.Application and needs the same treatment, or the
// JVM refuses to start with "JavaFX runtime components are missing".
fun JavaExec.fixJavaFxModulePath() {
    doFirst {
        val javafxJars = classpath.filter { it.name.startsWith("javafx-") }
        classpath = classpath - javafxJars
        jvmArgs("--module-path", javafxJars.asPath, "--add-modules", "javafx.controls,javafx.graphics")
    }
}

// Explicit opt-in: this check opens a real window and is not part of headless CI.
tasks.register<JavaExec>("desktopSmokeCheck") {
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("io.github.unofficialret3.cssim.viewer.ViewerSmokeCheck")
    systemProperty("cssim.dataDir", rootProject.layout.projectDirectory.dir("data").asFile.absolutePath)
    if (project.hasProperty("viewerSnapshot")) args(project.property("viewerSnapshot").toString())
    if (project.hasProperty("viewerSnapshot2")) args(project.property("viewerSnapshot2").toString())
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    fixJavaFxModulePath()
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
    implementation(project(":manager"))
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
    fixJavaFxModulePath()
}

// Opens a real window and checks small runs; intentionally excluded from headless CI.
tasks.register<JavaExec>("batchDesktopSmokeCheck") {
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("io.github.unofficialret3.cssim.viewer.BatchWorkbenchSmokeCheck")
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    if (project.hasProperty("batchSnapshot")) args(project.property("batchSnapshot").toString())
    fixJavaFxModulePath()
}

// Real configured IGL dialogs; separate from historical no-plan rendering fixtures.
tasks.register<JavaExec>("tacticsDesktopSmokeCheck") {
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("io.github.unofficialret3.cssim.viewer.ViewerTacticsSmokeCheck")
    systemProperty("cssim.dataDir", rootProject.layout.projectDirectory.dir("data").asFile.absolutePath)
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    fixJavaFxModulePath()
}

// Full-match desktop uses the shared batch MatchSession, not the legacy round owner.
tasks.register<JavaExec>("matchRun") {
    dependsOn(tasks.classes)
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("io.github.unofficialret3.cssim.viewer.MatchApp")
    if (project.hasProperty("matchPool")) systemProperty("cssim.matchPool", project.property("matchPool").toString())
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    fixJavaFxModulePath()
}

tasks.register<JavaExec>("matchDesktopSmokeCheck") {
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("io.github.unofficialret3.cssim.viewer.MatchDesktopSmokeCheck")
    systemProperty("cssim.matchPool", "diagnostic")
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    fixJavaFxModulePath()
}

tasks.named<JavaExec>("matchDesktopSmokeCheck") {
    if (project.hasProperty("matchSnapshot")) args(project.property("matchSnapshot").toString())
}

// Preliminary playable month (Etappe E); real window, so it is not part of headless CI.
tasks.register<JavaExec>("managerRun") {
    dependsOn(tasks.classes)
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("io.github.unofficialret3.cssim.viewer.ManagerApp")
    if (project.hasProperty("matchPool")) systemProperty("cssim.matchPool", project.property("matchPool").toString())
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    fixJavaFxModulePath()
}

// Opt-in real-window acceptance of the manager flow (S2.6); needs a desktop session.
tasks.register<JavaExec>("managerDesktopSmokeCheck") {
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("io.github.unofficialret3.cssim.viewer.ManagerDesktopSmokeCheck")
    systemProperty("cssim.matchPool", "diagnostic")
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    if (project.hasProperty("managerSnapshot")) args(project.property("managerSnapshot").toString())
    fixJavaFxModulePath()
}

// Opt-in real-window check of the large world (calendar, invitations, history tabs); needs a desktop session.
tasks.register<JavaExec>("largeWorldDesktopSmokeCheck") {
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("io.github.unofficialret3.cssim.viewer.LargeWorldDesktopSmokeCheck")
    systemProperty("cssim.matchPool", "diagnostic")
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    fixJavaFxModulePath()
}

// Opt-in: writes a PNG of every manager tab to build/ui-shots (or -PuiShotsDir=...), for layout review.
tasks.register<JavaExec>("uiShots") {
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("io.github.unofficialret3.cssim.viewer.UiShots")
    systemProperty("cssim.matchPool", if (project.hasProperty("uiShotsPool")) project.property("uiShotsPool").toString() else "diagnostic")
    args(if (project.hasProperty("uiShotsDir")) project.property("uiShotsDir").toString() else layout.buildDirectory.dir("ui-shots").get().asFile.absolutePath,
         if (project.hasProperty("uiShotsWeeks")) project.property("uiShotsWeeks").toString() else "3",
         if (project.hasProperty("uiShotsPlay")) project.property("uiShotsPlay").toString() else "0",
         if (project.hasProperty("uiShotsMatch")) "match" else if (project.hasProperty("uiShotsProfile")) "profile" else "-")
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    fixJavaFxModulePath()
}

// Opt-in real-window check of the first screen (new-career dialog on a primary stage without a scene).
tasks.register<JavaExec>("startupDesktopSmokeCheck") {
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("io.github.unofficialret3.cssim.viewer.StartupDesktopSmokeCheck")
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    fixJavaFxModulePath()
}

// Opt-in real-window check of the first things a player does (training reason, offers with feedback, an Instant series).
tasks.register<JavaExec>("uiFlowDesktopSmokeCheck") {
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("io.github.unofficialret3.cssim.viewer.UiFlowDesktopSmokeCheck")
    systemProperty("cssim.matchPool", "diagnostic")
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    fixJavaFxModulePath()
}
