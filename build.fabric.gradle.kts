plugins {
    // Applies the matching Fabric Loom variant for the Minecraft version.
    id("dev.kikugie.loom-back-compat")
}

version = "${sc.properties["mod.version"]}+mc${sc.current.version}-fabric"
base.archivesName = sc.properties["mod.id"]

val requiredJava: JavaVersion = when {
    sc.current.parsed >= "26.1" -> JavaVersion.VERSION_25
    sc.current.parsed >= "1.20.5" -> JavaVersion.VERSION_21
    else -> JavaVersion.VERSION_17
}

// Shared pure-Java core is compiled into every mod jar.
sourceSets.main { java.srcDir(rootProject.file("common/src/main/java")) }

dependencies {
    fun fapi(vararg modules: String) {
        for (it in modules) modImplementation(fabricApi.module(it, sc.properties["deps.fabric_api"]))
    }

    minecraft("com.mojang:minecraft:${sc.current.version}")
    loomx.applyMojangMappings()
    modImplementation("net.fabricmc:fabric-loader:${sc.properties["deps.fabric_loader"]}")
    fapi("fabric-api-base", "fabric-lifecycle-events-v1", "fabric-command-api-v2")
}

loom {
    runConfigs.all {
        preferGradleTask = true
        runDirectory = rootProject.file("run/${sc.current.project}")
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
            "loader" to Regex("\\d+\\.\\d+").find(sc.properties["deps.fabric_loader"])!!.value,
        )
        inputs.properties(props)
        filesMatching(listOf("fabric.mod.json", "uplink-build.properties")) { expand(props) }
        exclude("META-INF/mods.toml", "META-INF/neoforge.mods.toml", "pack.mcmeta")
    }

    withType<Jar> {
        from(rootProject.file("LICENSE")) { rename { "${it}_uplink" } }
    }

    register<Copy>("buildAndCollect") {
        group = "build"
        description = "Builds the mod jar and copies it to build/libs/<version>/ in the root project."
        from(loomx.modJar.flatMap { it.archiveFile })
        into(rootProject.layout.buildDirectory.dir("libs/${sc.properties["mod.version"]}"))
    }
}

// SQLite for the history: xerial sqlite-jdbc, repackaged by :sqlite-library (ADR 0014).
dependencies {
    implementation(project(":sqlite-library"))
    "include"(project(":sqlite-library"))
}
