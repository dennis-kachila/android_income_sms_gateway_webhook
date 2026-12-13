# Feature Specification: Application acknowledgement and selective retry

**Feature Branch**: `codex/sms-ack-retry`  
**Created**: 2026-12-12  
**Status**: Draft  
**Input**: Continue the SMS forwarder improvement plan after the delivery journal.

## User Scenarios & Testing

### User Story 1 - Distinguish transport from acceptance (Priority: P1)

An operator can choose whether a rule regards any successful HTTP response as complete or requires an explicit application acknowledgement. The history shows the difference, so an ignored payment is not mistaken for one stored by the destination.

**Independent Test**: Configure a rule requiring acknowledgement, send to a test destination returning accepted, ignored, and malformed success bodies, and inspect each result.

**Acceptance Scenarios**:

1. **Given** an existing rule without an acknowledgement setting, **when** its destination returns HTTP 2xx, **then** delivery retains its current transport-success behavior.
2. **Given** a rule requiring explicit acknowledgement, **when** the destination returns a success body with `accepted: true`, **then** the delivery appears as application accepted, including a duplicate acknowledgement.
3. **Given** a rule requiring explicit acknowledgement, **when** the destination returns `ignored: true` or an unrecognizable success body, **then** history marks the delivery for review and does not silently treat it as accepted.

### User Story 2 - Retry one unresolved delivery (Priority: P1)

From a captured SMS in phone history, an operator can choose one failed or review-needed delivery, confirm its destination, and enqueue one new attempt. The original SMS and prior attempts stay in history.

**Independent Test**: Fail one of two deliveries for one SMS, retry only that delivery, and verify only one new work item and linked attempt appear.

**Acceptance Scenarios**:

1. **Given** a terminal failed or review-needed delivery with an unchanged enabled rule, **when** the operator confirms retry, **then** exactly one work item is queued for that delivery.
2. **Given** a delivery already accepted, queued, or retrying, **when** history is opened, **then** it offers no manual retry.
3. **Given** a missing, disabled, or changed destination rule, **when** retry is requested, **then** the app refuses to send and explains that configuration must be reviewed.

## Edge Cases

- A successful HTTP status with malformed, oversized, or empty response is not application acceptance under the strict policy.
- Two quick taps cannot enqueue duplicate work for the same delivery.
- A retry may reach a server that already accepted the first request; the confirmation warns about duplicate processing and the destination should deduplicate.
- A strict-policy response that needs review is terminal, not automatically retried without an operator decision.

## Requirements

### Functional Requirements

- **FR-001**: Rules MUST have a backward-compatible acknowledgement policy, with current HTTP 2xx behavior as the default.
- **FR-002**: An opt-in policy MUST recognize an explicit `accepted: true` response and distinguish `ignored: true` or missing acceptance from success.
- **FR-003**: The app MUST retain the HTTP status, acknowledgement outcome, and prior attempts in private local history without storing a raw response body or secrets.
- **FR-004**: An operator MUST be able to retry one eligible delivery from history after confirmation.
- **FR-005**: A retry MUST use the currently configured rule only if the rule is enabled and its destination has not changed; otherwise it MUST be blocked.
- **FR-006**: Repeated retry taps MUST not enqueue duplicate work; a retry MUST preserve the same capture and delivery identity.
- **FR-007**: Existing payload templates, signing, non-2xx retry behavior, and legacy rule imports MUST remain compatible.

### Key Entities

- **Acknowledgement policy**: Per-rule interpretation of a successful HTTP response.
- **Delivery**: Existing journal entry with a terminal outcome or a new queued attempt.
- **Attempt**: Existing journal record for one actual HTTP request.

## Success Criteria

### Measurable Outcomes

- **SC-001**: All accepted, ignored, and malformed test responses yield distinguishable history outcomes.
- **SC-002**: One confirmed retry adds exactly one new queued work item and preserves previous attempts.
- **SC-003**: Existing JVM and emulator forwarding suites pass unchanged or with explicit compatibility updates.

## Assumptions

- The explicit acknowledgement format is JSON with a top-level boolean `accepted`; `ignored` can be reported separately. Other destination schemas may be added later.
- Manual retry is an operator action on the phone. Server-side reconciliation and remote diagnostics remain separate features.
- The current rule supplies the latest authentication and template configuration; changing its destination blocks retry of an old delivery.
