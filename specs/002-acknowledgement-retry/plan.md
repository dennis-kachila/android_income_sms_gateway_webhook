# Implementation Plan: Application acknowledgement and selective retry

**Branch**: `codex/sms-ack-retry` | **Date**: 2026-12-12 | **Spec**: [spec.md](./spec.md)

## Summary

Add an opt-in JSON acknowledgement policy to forwarding rules and preserve the existing HTTP 2xx default. Record the interpreted outcome in the delivery journal. Let the phone operator retry one terminal delivery only after checking the current rule and confirming the action.

## Technical Context

**Language/Version**: Java 17  
**Primary Dependencies**: Android SDK 33, WorkManager 2.7.1, org.json  
**Storage**: Existing SharedPreferences rule JSON and app-private SQLite delivery journal, migrated to schema version 2 for destination fingerprints  
**Testing**: JUnit and Android emulator tests  
**Target Platform**: Android API 14+  
**Project Type**: Android app  
**Performance Goals**: Read at most 4 KiB of a success response for acknowledgement; retry one item without scanning the entire journal  
**Constraints**: No raw response bodies in journal/logs, preserve existing rule defaults and non-2xx retry behavior  
**Scale/Scope**: One rule setting, worker response handling, journal state, phone history retry action

## Constitution Check

- Existing rules default to HTTP 2xx success and retain payload/signing/retry semantics.
- Uses current Android APIs and dependencies; no server dependency is added.
- New strings are added to English and Russian resources.
- Raw response and configured secrets are not stored in the journal.
- One terminal delivery can transition to queued only once before the next attempt.

## Research

See [research.md](./research.md). A bounded response read is needed only for the opt-in policy. The current `FailedMessage` bulk retry facility is separate; selective retry reconstructs payload from the active rule after checking destination identity.

## Data Model

See [data-model.md](./data-model.md). New outcome states fit the existing TEXT columns. A version 2 migration adds the original destination fingerprint so selective retry can refuse a changed URL. Pre-migration rows remain visible but cannot be manually retried because their original URL cannot be verified. The rule JSON gets one optional policy field with a default.

## Interface Contract

See [contracts/acknowledgement.md](./contracts/acknowledgement.md). The default treats 2xx as transport delivered. The opt-in policy accepts only a top-level JSON boolean `accepted: true`; `ignored: true` and other 2xx bodies become review-needed. Existing non-2xx handling is unchanged.

## Quickstart

See [quickstart.md](./quickstart.md). Use a test endpoint for accepted, ignored, malformed, and failed responses. Verify one manual retry and refusal after changing a rule destination.

## Project Structure

```text
app/src/main/java/tech/bogomolov/incomingsmsgateway/
  ForwardingConfig.java, ForwardingConfigDialog.java, Request.java,
  RequestWorker.java, SmsBroadcastReceiver.java, DeliveryJournal.java,
  HistoryActivity.java, FailedMessage.java
app/src/main/res/layout/dialog_config_edit_form.xml
app/src/main/res/values/strings.xml
app/src/main/res/values-ru/strings.xml
app/src/test/ and app/src/androidTest/
```

**Structure Decision**: Extend the existing app classes and journal, keeping the UI within the current rule editor and history screen.

## Complexity Tracking

No constitution exceptions.
