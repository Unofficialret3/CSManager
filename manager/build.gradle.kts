plugins { application }
dependencies {
    implementation(project(":engine"))
    implementation(project(":batch"))
}
application { mainClass.set("io.github.unofficialret3.cssim.manager.season.SeasonRunner") }
tasks.processResources { from(rootProject.file("data/manager")) { into("manager") } }
