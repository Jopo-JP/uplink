# 0014 SQLite driver and its packaging

- Status: accepted
- Date: 2026-12-04

## Context
The history (M4) is stored in SQLite in the world folder (ADR 0008). The candidate driver, xerial
`org.xerial:sqlite-jdbc`, bundles native libraries for many platforms (12 MB) and has no FML
manifest, so Forge and NeoForge ignore it as a nested jar. Fabric only nests Maven modules.
Relocating (shading) it is not possible: the native library is bound to the `org.sqlite` package.

A spike on all four targets (dedicated servers in `itzg/minecraft-server`) opened a database in
`<world>/uplink/`, enabled WAL, wrote and read: SQLite 3.54.1 loaded on Forge 1.20.1, NeoForge
21.1, Fabric 1.20.1 and Fabric 1.21.1.

A pure-Java alternative (H2) would avoid native code but needs the same packaging work, and an
SQLite file can be inspected and backed up with standard tools.

## Decision
- Use **xerial sqlite-jdbc** (3.54.1.0), never relocated.
- The Gradle subproject **`sqlite-library`** repackages it into `uplink-sqlite-jdbc-<version>.jar`:
  - manifest `FMLModType: GAMELIBRARY` and `Automatic-Module-Name: org.xerial.sqlitejdbc`, so
    (Neo)Forge loads it on the game layer;
  - a `fabric.mod.json` with id `org_xerial_sqlite-jdbc` (the id Loom generates), so a copy from
    another mod resolves to one;
  - only common natives: Linux glibc and musl, Windows, macOS, each x86_64 and aarch64
    (5.1 MB instead of 12 MB).
- Every target nests it: ModDevGradle(-Legacy) `jarJar(project(":sqlite-library"))` with
  version range `[3.54.1.0,)`, Loom `include(project(":sqlite-library"))`.
- The driver is loaded only on Uplink's writer thread; a missing or failing native library
  (`LinkageError`, `SQLException`) disables the history only (ADR 0008).

## Consequences
- Mod jars grow from about 0.5 MB to about 5.5 MB.
- Servers on other platforms (32-bit, ARMv7, FreeBSD, RISC-V) run without history.
- The native library is extracted to `java.io.tmpdir` (owner-readable) unless `org.sqlite.tmpdir`
  is set; documented for admins with a read-only or `noexec` tmp.
- Updating SQLite means bumping `sqlite-library`; Renovate tracks the upstream version.
