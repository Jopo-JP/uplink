// xerial sqlite-jdbc, repackaged so every loader can nest it in the mod jar (ADR 0014):
// - FML library manifest: (Neo)Forge ignores nested jars without one.
// - fabric.mod.json with the id Loom would generate, so duplicates from other mods resolve.
// - Only common native platforms (Linux glibc/musl, Windows, macOS; x86_64 and aarch64).
// Never relocated: the native library is bound to the org.sqlite package.
import org.gradle.kotlin.dsl.support.serviceOf

plugins {
    `java-library`
}

val sqliteVersion = "3.54.1.0"
group = "io.github.jopojp.uplink"
version = sqliteVersion

repositories {
    mavenCentral()
}

val upstream by configurations.creating { isTransitive = false }

dependencies {
    upstream("org.xerial:sqlite-jdbc:$sqliteVersion")
}

java {
    toolchain { languageVersion = JavaLanguageVersion.of(17) }
}

tasks.jar {
    archiveBaseName = "uplink-sqlite-jdbc"
    // Locals inside the task block, so the configuration cache does not capture the script.
    val archives = serviceOf<ArchiveOperations>()
    val upstreamFiles = upstream.elements
    from(upstreamFiles.map { files -> files.map { archives.zipTree(it.asFile) } }) {
        exclude("META-INF/MANIFEST.MF")
        exclude("org/sqlite/native/FreeBSD/**", "org/sqlite/native/Linux-Android/**")
        exclude(
            "org/sqlite/native/Linux/arm/**",
            "org/sqlite/native/Linux/armv6/**",
            "org/sqlite/native/Linux/armv7/**",
            "org/sqlite/native/Linux/x86/**",
            "org/sqlite/native/Linux/ppc64/**",
            "org/sqlite/native/Linux/riscv64/**",
            "org/sqlite/native/Linux-Musl/x86/**",
            "org/sqlite/native/Windows/x86/**",
            "org/sqlite/native/Windows/armv7/**",
        )
    }
    from(
        resources.text.fromString(
            """{"schemaVersion":1,"id":"org_xerial_sqlite-jdbc","version":"$sqliteVersion","name":"SQLite JDBC"}""",
        ),
    ) {
        rename { "fabric.mod.json" }
    }
    manifest {
        attributes(
            "FMLModType" to "GAMELIBRARY",
            "Automatic-Module-Name" to "org.xerial.sqlitejdbc",
            "Implementation-Title" to "sqlite-jdbc",
            "Implementation-Version" to sqliteVersion,
            "Multi-Release" to "true",
        )
    }
}
