# AGENTS.md

Guidance for coding agents (and humans) working on Uplink. `CLAUDE.md` imports this file.

## What this is

Uplink is a Minecraft mod (Forge 1.20.1, Fabric, NeoForge 1.21.1; more later) that serves a
browser dashboard and an HTTP API from inside the Minecraft server. Read
[`docs/plan.md`](docs/plan.md) first: it is the source of truth for scope, decisions and the
current status / next steps. Decisions are recorded in [`docs/adr/`](docs/adr/).

## Language

Everything in the repo is **English**: code, comments, commit messages, PRs, issues, docs, UI
strings.

## Repository layout (target)

```
docs/            plan, ADRs, checklists (later: Zudoku site)
common/          pure Java (no Minecraft classes), compiled with --release 17
sqlite-library/  repackaged sqlite-jdbc nested in every mod jar (ADR 0014)
src/             Minecraft/loader glue, versioned via Stonecutter comments
versions/        generated Stonecutter target projects (build output only)
web/             React + Vite + TS dashboard, shadcn/ui, i18next (product context: web/PRODUCT.md)
api/             OpenAPI spec (spec-first)
```

## Hard rules

- **Spec-first API:** change `api/openapi.yaml` before or together with the implementation.
- **Default-deny authorization:** every endpoint declares a role/scope. Never add a route that
  bypasses the central check. SSE connections are re-authorized before every send.
- **Never block the server tick thread** with I/O (DB, network). Use the writer thread / queues.
- **Integrations are isolated:** load adapter classes only after detecting the mod; catch
  `Exception` and `LinkageError`, never `VirtualMachineError`; failure disables only that
  integration.
- **Secrets:** never log or export tokens, session IDs or `instance.key`. Store only HMAC hashes.
- **No client-only Minecraft classes** in shared entrypoints; features start on the logical server.
- **Server restarts on the production server (192.168.7.13) only after asking the maintainer.**

## Workflow

- Branch from `main`, open a **draft PR**, mark ready when done. Merge method: **rebase merge**
  (every commit lands on `main`).
- **Conventional Commits**, small and logically separated (one concern per commit). Types:
  `feat fix docs refactor perf test build ci chore revert`. Suggested scopes: `common`, `mod`,
  `fabric`, `forge`, `neoforge`, `web`, `api`, `docs`, `ci`, `deps`, `integration-<mod>`.
- No `fixup!`/`wip` commits on `main`: `git rebase -i --autosquash main` before marking ready.
- Reference issues in PRs (`Closes #12`). Keep `docs/plan.md` §0 (status) current when a
  milestone step finishes.
- Commits end with the co-author trailer if an agent wrote them.

## Testing

- TDD (JUnit 5) for logic in `common`. Integration/smoke/contract tests for Minecraft glue.
- **Contract tests** (`ApiContractTest`) run the real router and web server against
  `api/openapi.yaml`: routes and spec must list the same operations with the same access, and
  responses must match their schemas. New routes go into `ApiRoutes`, new events into `api/sse.md`.
- **End-to-end tests** (`web/e2e/`, Playwright) run the real web UI against `DevApiServer`: the
  real API with simulated server data. Its control port plays the game's part (`/link`,
  `/players`, `/lag`), so login by code works without Minecraft.
- Bug fixes start with a failing test.
- Singleplayer has a manual checklist: [`docs/checklists/singleplayer.md`](docs/checklists/singleplayer.md).

## Commands

```sh
pnpm install                         # installs commitlint + lefthook (git hooks)
pnpm exec commitlint --from origin/main   # check commit messages

./gradlew build                      # builds all targets (incl. the web UI via pnpm) + common tests
./gradlew build -Puplink.skipWeb=true   # faster: jars without the web UI (API only)
./gradlew :common:test               # core unit tests only
./gradlew :common:spotlessApply      # format common/ (palantir-java-format) and build scripts there
./gradlew :1.20.1-forge:runServer    # dev server for one target (run/<target>/)
./gradlew "Set active project to 1.21.1-fabric"   # switch Stonecutter target in the IDE
./gradlew "Reset active project"     # back to the VCS version (1.20.1-forge) before committing
./gradlew :common:devServer          # real API with simulated data on :25585 (control :25586)
pnpm --filter @uplink/web dev       # web UI on :5173, proxies /api to a dev server on :25580
                                     # (UPLINK_API=http://127.0.0.1:25585 for the simulated one)
pnpm --filter @uplink/web e2e       # Playwright: starts devServer and Vite, desktop + phone
pnpm --filter @uplink/web api       # regenerate web/src/api/schema.d.ts after changing the spec
pnpm --filter @uplink/web lint      # Biome; also: typecheck, test, build
scripts/smoke-test.sh 1.20.1-forge versions/1.20.1-forge/build/libs/uplink-<v>+mc1.20.1-forge.jar
                                     # dedicated server in Docker: /uplink, health, clean stop
```

Targets: `1.20.1-forge`, `1.20.1-fabric`, `1.21.1-neoforge`, `1.21.1-fabric`. Versions live in
`stonecutter.properties.toml`. The Gradle daemon needs JDK 25; targets compile with 17/21.
`src/` is not auto-formatted: palantir-java-format would rewrite Stonecutter comments
(`//? if fabric {`). Keep its style close to `common/` by hand.
**Always commit with the VCS version active** (`1.20.1-forge`), otherwise versioned comments are
committed in the wrong state.

## Environment notes (maintainer's dev server)

- JDKs via SDKMAN (8, 17, 21, 25); Gradle toolchains are configured globally.
- Headless client tests: `xvfb-run -a ./gradlew runClient`.
- Docker available for `itzg/minecraft-server` smoke tests.
