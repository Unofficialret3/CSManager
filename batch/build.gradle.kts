plugins {
    application
}

dependencies {
    implementation(project(":engine"))
}

application {
    mainClass.set("io.github.unofficialret3.cssim.batch.Main")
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
