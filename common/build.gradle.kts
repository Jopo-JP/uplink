plugins {
    `java-library`
    id("com.diffplug.spotless") version "8.12.0"
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(17)
    }
}

tasks.withType<JavaCompile>().configureEach {
    // Keep the core usable on every target, including Java 17 (MC 1.20.1).
    options.release = 17
}

repositories {
    mavenCentral()
}

dependencies {
    // Provided by Minecraft at runtime (lowest versions across targets: MC 1.20.1).
    compileOnly("com.google.code.gson:gson:2.10")
    compileOnly("org.slf4j:slf4j-api:2.0.1")
    testImplementation("com.google.code.gson:gson:2.10")
    testImplementation("org.slf4j:slf4j-api:2.0.1")
    testRuntimeOnly("org.slf4j:slf4j-simple:2.0.1")
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    // The mod nests SQLite (sqlite-library, ADR 0014); common only uses java.sql and tests with it.
    testRuntimeOnly("org.xerial:sqlite-jdbc:3.54.1.0")
    // Contract tests: validates responses against the OpenAPI 3.1 spec in api/.
    testImplementation("com.networknt:json-schema-validator:3.0.9")
}

// The OpenAPI spec is on the test classpath (`classpath:openapi.yaml`) for the contract tests.
sourceSets.test {
    resources.srcDir(rootProject.file("api"))
}

tasks.test {
    useJUnitPlatform()
}

// Only the pure-Java core is auto-formatted. palantir-java-format rewrites Stonecutter comments
// (`//? if fabric {` -> `// ? if fabric {`), so `src/` is not formatted by Spotless.
spotless {
    java {
        palantirJavaFormat("2.103.0")
        removeUnusedImports()
        trimTrailingWhitespace()
        endWithNewline()
    }
    kotlinGradle {
        ktlint("1.8.0")
    }
}

// Uplink's real API with simulated server data, for web development and the Playwright tests:
// `./gradlew :common:devServer` (see DevApiServer).
tasks.register<JavaExec>("devServer") {
    group = "application"
    description = "Runs Uplink's API with simulated server data on :25585 (control port :25586)."
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass = "io.github.jopojp.uplink.dev.DevApiServer"
}
