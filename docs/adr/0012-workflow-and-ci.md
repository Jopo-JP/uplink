# 0012 Workflow, CI and releases

- Status: accepted
- Date: 2026-12-02

## Decision
- Conventional Commits, small and logical; commitlint on every commit (lefthook + CI).
- Draft PR → ready → **rebase merge** into protected `main`; no required reviews; `ci-ok` required.
- GitHub Actions: drafts run commitlint only; ready PRs run job-level path-filtered checks, all
  aggregated by an always-running `ci-ok`; release PRs run the full matrix. `contents: read` by
  default, SHA-pinned actions, no self-hosted runners, no secrets for forks.
- release-please (customised texts) maintains a release PR. Because `GITHUB_TOKEN` events do not
  start workflows (except `workflow_dispatch`), the release-please workflow dispatches CI on the
  release-PR branch and builds/uploads all JARs (`uplink-<v>+mc<mc>-<loader>.jar`) in its own job
  when a release was created. No personal access token is needed.
- Renovate, CodeQL, Gradle wrapper validation.
