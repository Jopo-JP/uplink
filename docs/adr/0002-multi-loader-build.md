# 0002 Multi-loader / multi-version build

- Status: accepted (after the M1 spike, 2026-12-02)
- Date: 2026-12-02

## Context
Initial targets: MC 1.20.1 Forge + Fabric, MC 1.21.1 NeoForge + Fabric; later 1.21.x and 26.x
(Java 25, unobfuscated, new Fabric Loom plugin). One codebase, small team.

Options considered: Stonecutter + Modstitch; Stonecutter + Architectury Loom; Stonecutter with
the official loader plugins and one build script per loader; MultiLoader template without
Stonecutter.

The plan originally proposed Modstitch. The spike found that Modstitch has had no stable release
since 0.5.12 (early 2025), only `-unstable` builds, and its recommended Stonecutter template still
targets Stonecutter 0.6. The official Stonecutter 0.10 multiloader template, in contrast, is
maintained, targets Gradle 9.9 and up to MC 26.x, and uses the official plugins directly.

## Decision
- **Stonecutter 0.10** with **one build script per loader**, using the official plugins directly:
  - `build.fabric.gradle.kts`: Fabric Loom via `dev.kikugie.loom-back-compat` (picks the remapping
    or non-remapping Loom variant per MC version, needed for 26.x).
  - `build.neoforge.gradle.kts`: ModDevGradle (`net.neoforged.moddev`).
  - `build.forge.gradle.kts`: ModDevGradle Legacy (`net.neoforged.moddev.legacyforge`).
- Versions and per-target dependency versions live in `stonecutter.properties.toml`; loader
  differences in sources use Stonecutter comments (`//? if fabric {`).
- `common/` is a plain Java project compiled with `--release 17` and unit-tested on its own. Its
  sources are added to every target's main source set, so they are compiled into each mod jar
  without jar-in-jar.
- The Gradle daemon runs on **Java 25** (`gradle/gradle-daemon-jvm.properties`), required by
  Stonecutter 0.10; targets compile with toolchains 17 (1.20.1) and 21 (1.21.1).

## Consequences
- The spike built all four jars and started a dedicated server on each target with Uplink loaded.
- No dependency on an abstraction layer that lags behind loader plugins; the cost is some
  duplication between the three build scripts.
- Architectury Loom remains a fallback if a loader plugin combination breaks.
- Contributors and CI need JDK 25 available for the Gradle daemon.
