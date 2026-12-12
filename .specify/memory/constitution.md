# SMS Gateway Constitution

## Core Principles

### I. Preserve forwarding behavior
Changes must keep existing user-configured rules, SMS matching, payload templates, HMAC signing, and WorkManager retry behavior compatible with stored configurations. New fields must have backward-compatible defaults.

### II. Keep changes focused
This is a small Android application. Prefer a bounded change over a broad architecture rewrite. Do not add a server dependency to the generic forwarder.

### III. Verify at the existing test level
Pure Java behavior receives JVM unit tests; Android persistence and UI behavior receive instrumented tests. Run the available unit suite and build; document device tests that cannot run locally.

### IV. Respect Android and privacy constraints
Support the repository's minimum Android API 14 unless a change is explicitly scoped to a newer API. Keep stored SMS and secrets private to the app. Preserve receiver permission controls and avoid duplicate SMS delivery.

### V. Keep localized UI complete
Every new user-facing string key belongs in English and each existing translated values directory, with an English placeholder where translation is unavailable.

## Development Workflow

Use the repository's Gradle wrapper with JDK 17 or newer. Review the existing `CLAUDE.md`, README, tests, and manifests before changing behavior. For a release, bump version code and name. Build a debug APK before proposing installation.

## Governance

This constitution summarizes existing guidance in `CLAUDE.md` and the codebase; it does not supersede user instructions. Amend it when project conventions change and record the reason.

**Version**: 1.0.0 | **Ratified**: 2026-12-12 | **Last Amended**: 2026-12-12
