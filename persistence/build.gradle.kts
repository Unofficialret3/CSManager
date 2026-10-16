dependencies {
    implementation(project(":manager"))
    implementation(project(":batch"))
    implementation(project(":engine"))
    // The only JDBC dependency of the project; engine and manager stay free of it (DECISIONS.md).
    implementation("org.xerial:sqlite-jdbc:3.47.1.0")
}

tasks.withType<Test> { jvmArgs("--enable-native-access=ALL-UNNAMED") }
