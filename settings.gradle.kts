pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
        maven("https://maven.fabricmc.net/") { name = "FabricMC" }
        maven("https://maven.neoforged.net/releases/") { name = "NeoForged" }
        maven("https://maven.kikugie.dev/releases") { name = "KikuGie Releases" }
    }
}

plugins {
    id("dev.kikugie.stonecutter") version "0.10.1"
    // Applies the right Fabric Loom variant per Minecraft version (remapping before 26.1).
    id("dev.kikugie.loom-back-compat") version "0.4.3"
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

stonecutter {
    create(rootProject) {
        /**
         * Creates `versions/{mc}-{loader}` projects, each built by `build.{loader}.gradle.kts`.
         */
        fun match(mc: String, vararg loaders: String) {
            for (loader in loaders) version("$mc-$loader", mc).buildscript("build.$loader.gradle.kts")
        }

        match("1.20.1", "forge", "fabric")
        match("1.21.1", "neoforge", "fabric")
        vcsVersion = "1.20.1-forge"
    }
}

// Pure Java core without Minecraft classes (see docs/adr/0002).
include("common")
include("sqlite-library")

rootProject.name = "uplink"
