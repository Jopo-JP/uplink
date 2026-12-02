# 0010 Integration isolation and versioning

- Status: accepted
- Date: 2026-12-02

## Decision
- Integrations live in this repo behind a provider interface without mod-specific assumptions;
  public API later.
- Compile per MC version against that version's mod; at runtime select an adapter by the
  **explicitly tested** installed versions.
- Load adapter classes only after detecting the mod. Catch `Exception` and `LinkageError`, never
  `VirtualMachineError`; failure disables only that integration with log + UI warning.
- CI tests integrations only on targets where they exist.
- First integration: Flux Networks 7.2.1.15 (Forge 1.20.1). Visibility follows network
  ownership/membership.
