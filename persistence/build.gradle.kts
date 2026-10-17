evaluationDependsOn(":manager")
val managerTestOutput = project(":manager").extensions.getByType<SourceSetContainer>()["test"].output

plugins { application }

application { mainClass.set("io.github.unofficialret3.cssim.persistence.CareerCli") }

dependencies {
    implementation(project(":manager"))
    implementation(project(":batch"))
    implementation(project(":engine"))
    // The only JDBC dependency of the project; engine and manager stay free of it (DECISIONS.md).
    implementation("org.xerial:sqlite-jdbc:3.47.1.0")
}

dependencies {
    // Real-state fixtures (scripted funded career, codec fixtures) live in the manager tests.
    testImplementation(managerTestOutput)
    testImplementation(project(":engine"))
}

tasks.withType<Test> { jvmArgs("--enable-native-access=ALL-UNNAMED") }

// The large-world save, history and resume tests keep a whole 1,800-series season in memory.
tasks.withType<Test> { maxHeapSize = "2g" }
