import dev.kikugie.stonecutter.controller.task.StonecutterTaskMutexService

plugins {
    // ModDevGradle for legacy Forge (1.17 - 1.20.1).
    id("net.neoforged.moddev.legacyforge") version "2.0.149"
}

version = "${sc.properties["mod.version"]}+mc${sc.current.version}-forge"
base.archivesName = sc.properties["mod.id"]

val requiredJava = JavaVersion.VERSION_17

sourceSets.main { java.srcDir(rootProject.file("common/src/main/java")) }

legacyForge {
    version = sc.properties["deps.forge"]

    mods {
        register(sc.properties["mod.id"]) {
            sourceSet(sourceSets.main.get())
        }
    }

    runs {
        register("client") {
            gameDirectory = rootProject.file("run/${sc.current.project}")
            client()
        }
        register("server") {
            gameDirectory = rootProject.file("run/${sc.current.project}")
            server()
            programArgument("--nogui")
        }
    }
}

java {
    withSourcesJar()
    targetCompatibility = requiredJava
    sourceCompatibility = requiredJava
    toolchain { languageVersion = JavaLanguageVersion.of(requiredJava.majorVersion) }
}

tasks {
    processResources {
        // The web UI (see webBundle in stonecutter.gradle.kts).
        dependsOn(":webBundle")
        from(rootProject.layout.buildDirectory.dir("web-bundle"))
        val props = mapOf(
            "id" to sc.properties["mod.id"],
            "name" to sc.properties["mod.name"],
            "version" to sc.properties["mod.version"],
            "description" to sc.properties["mod.description"],
            "minecraft" to sc.properties["mod.mc_compat"],
        )
        inputs.properties(props)
        filesMatching(listOf("META-INF/mods.toml", "uplink-build.properties")) { expand(props) }
        // pack.mcmeta stays in this jar only: Forge 1.20.1 warns about a mod pack without metadata.
        exclude("fabric.mod.json", "META-INF/neoforge.mods.toml")
    }

    named("createMinecraftArtifacts") {
        dependsOn("stonecutterGenerate")
        usesService(StonecutterTaskMutexService.create(gradle, name))
    }

    withType<Jar> {
        from(rootProject.file("LICENSE")) { rename { "${it}_uplink" } }
    }

    register<Copy>("buildAndCollect") {
        group = "build"
        description = "Builds the reobfuscated mod jar and copies it to build/libs/<version>/ in the root project."
        from(named<Jar>("reobfJar").flatMap { it.archiveFile })
        into(rootProject.layout.buildDirectory.dir("libs/${sc.properties["mod.version"]}"))
    }
}

repositories {
    // Flux Networks is published on CurseForge only.
    exclusiveContent {
        forRepository { maven("https://cursemaven.com") { name = "CurseMaven" } }
        filter { includeGroup("curse.maven") }
    }
}

// SQLite for the history: xerial sqlite-jdbc, repackaged by :sqlite-library (ADR 0014).
dependencies {
    // Integrations compile against the tested version; they are never bundled (ADR 0010).
    // Flux Networks 7.2.1.15 (FluxNetworks-1.20.1-7.2.1.15.jar, CurseForge file 5234697).
    "modCompileOnly"("curse.maven:flux-networks-248020:5234697")
    implementation(project(":sqlite-library"))
    "jarJar"(project(":sqlite-library"))
}
