# 0013 Testing strategy

- Status: accepted
- Date: 2026-12-02

## Decision
- TDD with JUnit 5 for pure logic in `common` (aggregation, histograms, login codes, sessions,
  tokens, HMAC/key handling, permissions, adapter selection, router).
- Integration tests for MC/loader glue: dedicated-server smoke tests per target, contract tests,
  security tests, SSE lifecycle tests, missing/wrong-version/failing integration tests.
- Singleplayer: versioned manual checklist, automated where loaders support it.
- Vitest for UI logic; one Playwright E2E from M3.
- Bug fixes start with a failing test.
