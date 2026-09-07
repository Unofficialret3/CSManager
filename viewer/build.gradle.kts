plugins {
    id("org.openjfx.javafxplugin") version "0.1.0"
}

dependencies {
    implementation(project(":engine"))
}

javafx {
    version = "25.0.4"
    modules = listOf("javafx.controls", "javafx.graphics")
}
