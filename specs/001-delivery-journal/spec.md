# Feature Specification: SMS delivery journal

**Feature Branch**: `codex/sms-delivery-journal`
**Created**: 2026-12-12
**Status**: Draft
**Input**: Begin the SMS Forwarder improvement plan, starting with evidence for missing SMS deliveries.

## User Scenarios & Testing

### User Story 1 - Inspect a captured SMS (Priority: P1)

An operator can inspect each SMS the app observed, including sender, device receive time, SIM, and whether any rule matched. A message with no matching rule remains visible instead of disappearing.

**Independent Test**: Receive matching and nonmatching sample messages, reopen the app, and find both in local history.

**Acceptance Scenarios**:

1. **Given** an incoming SMS, **when** the receiver processes it, **then** a durable capture record exists before any webhook is queued.
2. **Given** no enabled rule matches, **when** the operator opens history, **then** the message appears as unmatched.
3. **Given** a matching rule, **when** the operator opens history, **then** the linked delivery and its latest state are visible.

### User Story 2 - Inspect delivery attempts (Priority: P1)

An operator can see whether a queued message was accepted, retried, or failed, with a timestamp and HTTP status when available.

**Independent Test**: Send a sample SMS to a test endpoint returning success, transient failure, and permanent failure; inspect the resulting attempt history.

**Acceptance Scenarios**:

1. **Given** a matching SMS, **when** delivery is queued, **then** the app records the delivery before enqueuing background work.
2. **Given** an HTTP response, **when** the attempt completes, **then** the status and outcome are recorded without storing secret headers or response bodies.
3. **Given** a process restart, **when** history is reopened, **then** previous captures and attempts remain available.

### Edge Cases

- If a transaction code is absent from history, the app shows no capture evidence; it does not claim delivery failed.
- Duplicate broadcasts must not create duplicate capture records for the same received SMS.
- A new SMS may succeed while an older one remains unresolved; the older record remains visible.

## Requirements

### Functional Requirements

- **FR-001**: The app MUST save each observed SMS in private persistent storage before evaluating forwarding rules.
- **FR-002**: The app MUST record the rule match result, including unmatched messages.
- **FR-003**: The app MUST record each delivery's queued state and each attempted delivery's outcome, timestamp, and HTTP status when present.
- **FR-004**: The app MUST provide a phone-side history view for captured messages and delivery details.
- **FR-005**: The app MUST avoid exposing raw SMS or signing secrets in routine logs or exported diagnostic data.
- **FR-006**: Existing rules, payloads, signing, and retry behavior MUST continue to work.

### Key Entities

- **Capture**: One observed SMS, sender, body, SIM, SMS send time, device receive time, stable ID.
- **Delivery**: One capture routed to one configured destination, with rule ID and current state.
- **Attempt**: One outbound request's time, HTTP status, and outcome.

## Success Criteria

### Measurable Outcomes

- **SC-001**: In a 20-message device test, all 20 received broadcasts are visible in history after app restart.
- **SC-002**: A missing reference can be distinguished as unmatched, queued, retrying, failed, accepted, or no capture evidence in under one minute.
- **SC-003**: The current forwarding tests continue to pass.

## Assumptions

- This first change is local to the Android app. Remote diagnostics and reconciliation are separate later features in the improvement plan.
- The phone owner has permission to process SMS on the device.
