plugins {
    application
}

dependencies {
    implementation(project(":engine"))
}

application {
    mainClass.set("io.github.unofficialret3.cssim.batch.Main")
}
