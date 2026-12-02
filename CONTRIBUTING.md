# Contributing

Thanks for your interest! Uplink is in early development; please open an issue before starting
larger work.

## Setup

- Java: JDK 17, 21 and 25 available to Gradle toolchains
- Node.js 24 and pnpm (version pinned in `package.json`)

```sh
pnpm install   # installs commitlint and the lefthook git hooks
```

## Commits

We use [Conventional Commits](https://www.conventionalcommits.org/) and keep commits **small and
focused** — one logical change per commit. Every commit is checked by commitlint.

```
feat(common): add tiered aggregation for gauges
fix(web): keep SSE connection after token refresh
docs(adr): record histogram bucket versioning
```

Types: `feat`, `fix`, `docs`, `refactor`, `perf`, `test`, `build`, `ci`, `chore`, `revert`.

## Pull requests

1. Branch from `main`, open a **draft** PR early.
2. Squash `fixup!` commits yourself (`git rebase -i --autosquash main`); PRs are merged with
   **rebase merge**, so every commit ends up on `main`.
3. Mark the PR ready for review; CI must pass (`ci-ok`).

## Design decisions

Read [`docs/plan.md`](docs/plan.md) and the [ADRs](docs/adr/). Changing a decision requires a new
ADR.

## Language

Code, commits, issues and docs are in English.
