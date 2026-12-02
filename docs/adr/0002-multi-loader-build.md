# 0002 Multi-loader / multi-version build

- Status: proposed (confirmed or replaced by the M1 spike)
- Date: 2026-12-02

## Context
Initial targets: MC 1.20.1 Forge + Fabric, MC 1.21.1 NeoForge + Fabric; later 1.21.x and 26.x
(Java 25, unobfuscated, new Fabric Loom plugin). One codebase, small team.

Options: Stonecutter + Modstitch; Stonecutter + Architectury Loom; MultiLoader template without
Stonecutter (one branch/folder per MC version).

## Decision
Use **Stonecutter + Modstitch** (Fabric Loom, ModDevGradle, ModDevGradle-Legacy for Forge 1.20.1).
A `common` module in pure Java is compiled with `--release 17`; Gradle toolchains per target
(17 / 21 / 25). Fallback: Stonecutter + Architectury Loom, only after isolating a concrete
Modstitch failure.

## Consequences
- M1 must prove all four targets build in one Gradle project.
- Integrations compile per MC version against that version's mod artifact.
- 26.x will need version-dependent build logic (non-remapping Loom, renamed Fabric API).
