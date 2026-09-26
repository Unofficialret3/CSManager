// engine is the deterministic simulation core.
// It must never gain a `project(...)` dependency on batch, viewer, or anything else -
// see CLAUDE.md and roadmap.md 1.1 / Teil 2. No dependencies are declared here on purpose.

tasks.test {
    // Lets tests resolve the repo's data/ directory (e.g. data/maps/arena_01.json)
    // without relying on the test JVM's working directory, which differs between
    // gradlew and IDE test runners.
    systemProperty("cssim.dataDir", rootProject.layout.projectDirectory.dir("data").asFile.absolutePath)
}

// Bundle MidRoundWeights' default coefficients as a classpath resource so
// MidRoundWeights.DEFAULT resolves at class-init time regardless of working
// directory — same processResources-from(data/...) mechanism batch/viewer already
// use to bundle data/ content, just engine's first use of it (engine otherwise only
// reads data/ through the cssim.dataDir test-time system property above).
tasks.processResources {
    from(rootProject.file("data/ai/igl-caller-weights.json")) { into("ai") }
}
