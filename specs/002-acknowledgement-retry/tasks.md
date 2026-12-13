# Tasks: Application acknowledgement and selective retry

**Input**: [spec.md](./spec.md), [plan.md](./plan.md), [research.md](./research.md), [data-model.md](./data-model.md), [acknowledgement contract](./contracts/acknowledgement.md)

## Phase 1: Foundation

- [x] T001 [US1] Add backward-compatible acknowledgement setting to `ForwardingConfig.java` and its editor/resources; verify old rule loading.
- [x] T002 [US1] Add bounded success-response reading and pure acknowledgement classification in `Request.java` or a small helper; test accepted, ignored, malformed, and oversized responses.

## Phase 2: User Story 1 — application acknowledgement

- [x] T003 [US1] Pass policy through `SmsBroadcastReceiver.java`, `RequestWorker.java`, and `FailedMessage.java` while preserving old defaults and retry behavior.
- [x] T004 [US1] Record `app_accepted` and `needs_review` outcomes in `DeliveryJournal.java` and display localized labels in `HistoryActivity.java`.
- [x] T005 [US1] Run JVM and Android tests for config round-trip and outcome persistence.

## Phase 3: User Story 2 — selective retry

- [x] T006 [US2] Add atomic eligible-delivery reservation and delivery lookup in `DeliveryJournal.java`; test rapid duplicate reservation.
- [x] T007 [US2] Add a safe retry coordinator that checks current rule identity, enabled state, and destination before constructing one WorkManager job.
- [x] T008 [US2] Add per-delivery retry and confirmation UI in `HistoryActivity.java` with English/Russian strings.
- [x] T009 [US2] Remove only the corresponding legacy failed-store entry after a successful selective enqueue, preserving bulk retry behavior.
- [x] T010 [US2] Verify single-item retry, changed/disabled rule refusal, and existing forwarding tests on the emulator.

## Phase 4: Convergence

- [x] T011 Review current code against FR-001–FR-007 and SC-001–SC-003, document real-device limits, and update the improvement plan.

## Dependencies

T001 and T002 precede T003–T005. T006 precedes T007–T010. T011 follows all implementation and CI checks. The two user stories can be verified separately using the quickstart scenarios.
