plugins {
    application
}

dependencies {
    implementation(project(":engine"))
}

application {
    mainClass.set("io.github.unofficialret3.cssim.batch.Main")
}

// Same convention as engine/build.gradle.kts: lets tests round-trip against the real
// bundled data files (e.g. data/tactics/mid-push-t.json) without depending on the
// test task's working directory.
tasks.test {
    systemProperty("cssim.dataDir", rootProject.layout.projectDirectory.dir("data").asFile.absolutePath)
}

// Bundle the demo map and weapon table so installed distributions also work outside
// the repository (same reasoning as viewer/build.gradle.kts).
tasks.processResources {
    from(rootProject.file("data/maps/arena_01.json")) { into("maps") }
    from(rootProject.file("data/maps/control_01.json")) { into("maps") }
    from(rootProject.file("data/weapons.json"))
    from(rootProject.file("data/ai_weights.json"))
    from(rootProject.file("data/roles.json"))
    from(rootProject.file("data/rosters")) { into("rosters") }
}
