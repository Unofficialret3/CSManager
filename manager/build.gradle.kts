plugins { application }
dependencies {
    implementation(project(":engine"))
    implementation(project(":batch"))
}
application { mainClass.set("io.github.unofficialret3.cssim.manager.season.SeasonRunner") }
tasks.processResources { from(rootProject.file("data/manager")) { into("manager") } }

// The large-world lifecycle tests keep a whole season (about 1,800 series) in memory; the on-demand calibration sweeps run several careers at once.
tasks.withType<Test> { maxHeapSize = System.getenv("TEST_HEAP") ?: "2g" }
