# Tasks: SMS delivery journal

## Phase 1: Foundation

- [x] T001 Create app-private journal schema and persistence API for captures, deliveries, and attempts.
- [x] T002 Add stable capture/delivery IDs to receiver and worker data without changing webhook payloads.

## Phase 2: Operator history

- [x] T003 Add a private history screen with search and delivery details.
- [x] T004 Add localized strings and menu navigation.

## Phase 3: Verification

- [x] T005 Add Android tests for matched, unmatched, and persisted attempt records.
- [x] T006 Run unit tests and debug build; record device-test limits. GitHub Actions run 48977651893 passed JVM and API 30 emulator suites on 2026-12-12. A real phone, live SMS, and the 20-message restart check remain untested until a test device is available.
