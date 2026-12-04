plugins {
    kotlin("jvm") version "2.4.21"
    application
}

// The version of the LionWeb JVM artifacts to test: either a version published on Maven Central,
// or a version (typically a snapshot) published to the local Maven repository
// by running `./gradlew publishToMavenLocal` in a checkout of lionweb-jvm.
val lionwebJvmVersion: String =
    (findProperty("lionwebJvmVersion") as String?)?.takeIf { it.isNotBlank() } ?: "1.6.2"

repositories {
    mavenLocal {
        content { includeGroup("io.lionweb") }
    }
    mavenCentral()
}

dependencies {
    implementation("io.lionweb:lionweb-2024.1-core:$lionwebJvmVersion")
    implementation("io.lionweb:lionweb-2024.1-client:$lionwebJvmVersion")
    // provides WebSocketDeltaChannel, the WebSocket binding of the delta protocol
    implementation("io.lionweb:lionweb-2024.1-server:$lionwebJvmVersion")
    implementation("org.java-websocket:Java-WebSocket:1.6.0")
}

application {
    mainClass.set("io.lionweb.integration.delta.CliClientKt")
}
