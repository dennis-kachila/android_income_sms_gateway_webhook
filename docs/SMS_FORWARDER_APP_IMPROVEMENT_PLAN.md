# Open source SMS forwarder improvement plan

Status: design brief. The Android app source is not in this repository. This plan is for a reusable forwarder that can serve any project with permission to process the device's SMS. SasaFlex is one optional integration example, not a built-in dependency or the app's purpose.

## Goal

Build an Android SMS forwarder whose operator can answer, for every observed message: Did the app capture it? Which rule matched? Was it queued? What was sent to which destination? What did the destination return? When will it retry? The answer must be visible on the phone and, where configured, through a self-hosted or project-owned diagnostics server.

A missed SasaFlex Pochi payment on 2 November 2026 illustrated the gap: the SMS format was supported, but historical phone delivery records and server request logs were unavailable, so the precise failure could not be established. The app must retain evidence without assuming that every destination is a payment system.

### Repeat case: missing Pochi receipt on 8 December 2026

The owner supplied a Pochi receipt SMS dated 09:43 EAT. Its text matches the configured Pochi incoming rule and the server parser. On investigation, its transaction code was absent from both the live backup1 `payment_receipts` table and its `audit_events`; it was also absent from the older primary receipt table. Other Pochi receipts reached the live server that day. One SMS dated 10:46 EAT was stored by the server at 15:14 EAT, showing that delayed delivery can occur. The missing receipt was later posted manually from the owner-supplied SMS into the live backup1 ledger as **unmatched**, with a separate recovery audit event. This recovery does **not** establish whether the phone failed to capture the SMS, no rule matched, a delivery remained queued, or a request failed before storage. Do not mistake the manual record for gateway delivery evidence.

The forwarder must make this exact investigation possible by transaction code: show the captured SMS and SIM, the matching-rule decision, every queued or attempted delivery, the HTTP status and application response, retry state, and the server acknowledgement. When a later message succeeds while an earlier message remains missing, keep the earlier item visible as a gap requiring attention rather than treating the latest heartbeat as proof that the queue is complete. Allow the operator to retry one failed or unacknowledged item; the destination should deduplicate by its transaction code. If the app never captured the SMS, report that as **no capture evidence**, not as a confirmed delivery failure. The server should expose a scoped receipt lookup for reconciliation without making raw SMS or secrets public.

## Project-neutral capabilities

1. **Durable SMS capture.** Save the SMS body, sender, subscription/SIM, device receive time, and capture ID in private local storage before forwarding. Track messages that match no rule. Survive process death, restart, reboot, and intermittent connectivity without silently losing the queue.
2. **Flexible rules.** Let an operator create, order, enable, pause, import, and test rules. Match by sender, SIM, text/regular expression, and other supported message metadata. Show why each rule matched or did not match. Support one message going to multiple destinations only when explicitly configured. Detect overlapping rules and warn about unintended duplicate forwarding.
3. **Configurable destinations.** Support ordinary HTTPS webhooks without project-specific code. Each destination defines URL, method, headers, timeout, payload template, content type, authentication/signing, success criteria, retry policy, and privacy settings. Templates can include SMS fields and stable message/correlation IDs. Keep secrets out of templates that are displayed or exported in plain text. Permit per-destination adapters for non-HTTP channels as separate modules later.
4. **Accurate delivery states.** Show `captured`, `unmatched`, `queued`, `sending`, `accepted`, `ignored`, `retrying`, `failed`, or `paused` for each message/destination pair. Keep each attempt's timestamp, endpoint label, request correlation ID, HTTP status, short response/error reason, and next retry time. An HTTP response is not automatically a successful business acknowledgement: the configured destination policy decides that. Treat a transport success separately from an application-level acceptance.
5. **Persistent retry queue.** Retry network errors, timeouts, and configured transient HTTP responses with bounded exponential backoff and jitter; honor `Retry-After` when present. Keep messages requiring attention after the retry limit. Allow selective retry, batch retry, and cancellation with clear audit history. Avoid repeated retries for a permanent authentication/configuration error until it is fixed. Use stable idempotency keys where the destination supports them.
6. **Phone-side history and search.** Keep a searchable, filterable timeline of observed messages and all attempts. Search by sender, extracted reference, rule, destination, date, and status. Offer detailed diagnostics for unmatched messages and a redacted support export. Let the operator set retention by age and size; protect unsent items from automatic deletion.
7. **Optional remote diagnostics.** Let an operator configure a separate, authenticated diagnostics destination. Upload capture, rule, attempt, acknowledgement, retry, permission, and health events when online. Queue logs independently of forwarded messages; a log outage must not block forwarding. Show last successful log sync and unsynced count. Allow diagnostics to be disabled for projects that require local-only operation.
8. **Health and notifications.** Display last SMS observed, last successful delivery per destination, last diagnostics sync, pending/failed counts, active SIM, permissions, background-work status, and network state. Alert when a rule is disabled, SIM changes, permissions are revoked, messages back up, or a configured health threshold is crossed. Support optional heartbeat targets, but distinguish `app is alive` from `messages are being delivered`.
9. **Operator tools.** Provide a dry-run rule tester for pasted sample SMS, destination configuration validation, a non-production test send, queue inspection, backup/restore, and a copyable redacted support report. Import should warn about changed SIMs, URLs, and missing secrets. Never silently send a test SMS to production.
10. **Privacy and security.** Protect local SMS and credentials with Android-supported secure storage. Require HTTPS by default; never disable certificate checks for convenience. Keep secrets and full SMS bodies out of routine diagnostic events, notifications, and default exports. Make remote logging opt-in, show exactly which metadata it sends, and allow redaction and retention controls. Do not send SMS to third-party analytics or crash reporters. Respect Android permission and background-execution requirements for the targeted OS versions.
11. **Open source usability.** Publish a clear license, contributor guide, reproducible build instructions, configuration examples for generic webhooks, and a documented plugin/adapter interface. Keep project-specific examples in separate sample profiles. Support localization and accessibility of key delivery/diagnostic screens.

## Local and remote log model

Use one stable capture ID per SMS, one delivery ID per destination, and one attempt ID per HTTP attempt. Use a correlation ID across phone and server logs. Store the phone's capture time and the server's receipt time separately so clock drift is visible. A log entry should describe an observed event, not infer that an unseen SMS did or did not arrive.

Remote diagnostics should use an open, documented event schema and protocol so any project can implement its own receiver. Include app version, anonymous device installation ID, rule/destination IDs, event type, capture/delivery/attempt IDs, timestamps, attempt number, outcome category, HTTP status, short error code, and queue metrics. Exclude raw SMS, full phone numbers, authorization headers, signing keys, and tokens by default. If a project needs more data, make the extra fields explicit and opt-in.

Upload event batches with stable event IDs and require an acknowledgement identifying stored events. Retry only unacknowledged events. Give the server an idempotent append-only design, configurable retention, authenticated access, rate limits, and an operator timeline. The forwarder should expose a generic read-only reconciliation interface only when a destination provides one; it must not assume that every server stores payment receipts.

## Architecture once source is available

- Inspect the fork's license, supported Android versions, permissions, architecture, build scripts, and existing rule/queue behavior. Preserve working features outside the requested scope.
- Separate SMS capture, matching, payload rendering, signing/authentication, transport, response classification, retry scheduling, local storage, remote diagnostics, and UI behind testable interfaces.
- Use durable local records and Android's supported persistent background work mechanism with connectivity constraints and reboot recovery. Do not depend on a foreground screen or an unrestricted background process.
- Define a destination profile schema with versioned migration, secret references, test examples, and per-profile acknowledgement policy. Generic webhooks should work without writing code; specialized adapters may extend the interface.
- Keep diagnostics transport independent from message transport. A destination can acknowledge a message even if diagnostics upload is delayed, and diagnostics can report a delivery failure even if the destination is unavailable.

## Test matrix before an APK is released

| Scenario | Expected result |
| --- | --- |
| Plain SMS, multipart SMS, malformed text, special characters | Captured without crash or silent truncation; matching decision visible. |
| Multiple rules, overlapping rules, multiple destinations | Predictable routing; warning for accidental duplication; separate status per destination. |
| No rule matches | Searchable unmatched record; no HTTP request. |
| No network, app killed, phone rebooted | Durable queue and eventual retry when allowed by Android. |
| HTTP 200/201/202 with different response bodies | Outcome follows the destination's configured acknowledgement policy, not status alone. |
| Duplicate request or timeout after server accepted | Stable idempotency key where supported; visible retry outcome. |
| HTTP 400, 401, 403, 408, 429, 5xx, timeout, TLS failure | Correct retry or attention classification and attempt history. |
| Diagnostics endpoint offline while destination works | Forwarding continues; logs upload later without duplication. |
| Destination offline while diagnostics works | Message remains queued; failure visible locally and remotely. |
| Partial diagnostics batch acknowledgement | Only unacknowledged events retry; no duplicate stored event. |
| SIM changed, permission revoked, background restriction | Clear local warning and health status. |
| Several messages arrive at once or across midnight/timezone change | All distinct messages retained; capture and server times remain distinct. |
| An earlier payment is absent while later SMS deliveries and heartbeats succeed | Search by reference shows its capture, rule, queue, attempt, and acknowledgement state, or explicitly shows no capture evidence; the missing item remains actionable. |
| A payment arrives hours late and is retried after a possible prior acceptance | Original SMS time and server time are both retained; retry is visible and the destination stores the transaction code only once. |
| Backup/import on another phone | Rules restore; SIM and secret review required before activation. |
| History export and notification | No raw SMS or secrets unless explicitly requested and confirmed. |

Run unit tests for matching, payload rendering, signing, acknowledgement policies, retry scheduling, and storage. Run device/emulator tests for SMS reception, process death, reboot, offline/online transitions, permissions, and dual SIM where supported. Use mock servers for all response classes and a test endpoint for end-to-end verification.

## Optional SasaFlex integration profile

The existing Pochi and personal M-PESA rules, JSON payloads, HMAC `x-signature`, endpoint URLs, and heartbeat are documented in [POCHI_SMS_GATEWAY_SETUP.md](./POCHI_SMS_GATEWAY_SETUP.md). Ship these as example profiles or optional imports, never hard-code them into the app. For this profile, HTTP 200 with `accepted: true` is accepted, including `duplicate: true`; HTTP 202 with `ignored: true` requires review for an expected payment; 401 indicates a signing/configuration problem. Keep payment ingestion separate from optional diagnostics. Any SasaFlex server-side diagnostics work must target the currently authorized backup1 database; do not switch to primary without owner instruction.

## APK and rollout

1. Obtain the app's source or a fork, its license, and target device/Android versions. Confirm whether the fork can be redistributed and installed alongside or over the existing app.
2. Build a debug APK and test generic webhook and optional SasaFlex profiles on a test device with non-production endpoints.
3. Produce a signed release APK only after the owner supplies or creates a signing key kept outside Git. Record APK checksum, version code, source commit, minimum Android version, and installation steps.
4. Export old rules, test the new app without double forwarding to live destinations, then compare local delivery history with destination records before retiring the old app.

## Acceptance criteria

- A user can configure a new HTTPS project and prove its delivery behavior without changing app code.
- Every captured SMS has a visible local matching and delivery timeline; remote diagnostics can show the same timeline when enabled and synced.
- Network and temporary server failures do not silently lose messages; permanent failures produce clear alerts.
- Logs distinguish an observed failure from missing evidence and do not expose SMS content or secrets by default.
- The tested APK, source commit, build instructions, sample profiles, and diagnostics schema are delivered together.

## Implementation status (12 December 2026)

The fork now has a first bounded Spec Kit feature in [specs/001-delivery-journal](../specs/001-delivery-journal/spec.md): local capture evidence, unmatched messages, queued deliveries, attempt outcomes, and phone-side history. Remote diagnostics, application acknowledgement policy, selective retry, retention controls, and signed release rollout remain in the roadmap. The source checkout alone does not update the installed phone app. A test-device rollout is required before these records can explain production gaps.

The first feature is in [PR #1](https://github.com/dennis-kachila/android_income_sms_gateway_webhook/pull/1). [GitHub Actions run 48977651893](https://github.com/dennis-kachila/android_income_sms_gateway_webhook/actions/runs/48977651893) passed the JVM and API 30 emulator suites. The emulator run caught and verified a fix for legacy rules without IDs, which must continue forwarding. A 20-message test on the actual SMS phone, including an app restart and a real test webhook, is still required before installing this build for production use.
