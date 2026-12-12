# Implementation Plan: SMS delivery journal

**Branch**: `codex/sms-delivery-journal` | **Date**: 2026-12-12 | **Spec**: [spec.md](./spec.md)

## Summary

Add a private, durable local journal to the existing SMS receiver and WorkManager delivery path. Show observed messages and their attempts in an operator history screen. Keep webhook configuration and delivery semantics intact.

## Technical Context

**Language/Version**: Java 17 source compatibility
**Primary Dependencies**: Android SDK 33, AndroidX WorkManager 2.7.1
**Storage**: App-private SQLite database
**Testing**: JUnit JVM tests and Android instrumented tests
**Target Platform**: Android API 14+
**Project Type**: Android mobile app
**Performance Goals**: One synchronous capture insert before forwarding; small bounded history queries
**Constraints**: Work across process death and offline periods; do not expose SMS in routine logs
**Scale/Scope**: One app, existing receiver/worker plus new history UI

## Constitution Check

- Preserve stored rule format and webhook payloads: pass.
- Keep a bounded change and no server dependency: pass.
- Use existing test levels and Android API compatibility: pass.
- Add localized strings to all values locales: pass after implementation.

## Research

Existing receiver schedules one WorkManager job per matched rule. Existing `FailedMessage` only stores terminal failures when a rule opts in. WorkManager persists jobs but does not retain a searchable SMS/rule/HTTP timeline. SQLiteOpenHelper is available on the minimum SDK and avoids new dependencies. Request exposes HTTP status but currently discards the response body, so this feature labels 2xx as HTTP delivered, not application accepted.

## Data Model

- `captures`: stable ID, sender, body, SIM, SMS timestamp, observed timestamp, match state.
- `deliveries`: ID, capture ID, rule key, destination host, state, queued timestamp.
- `attempts`: delivery ID, attempt number, timestamp, outcome, HTTP status.
- A capture is saved before rule evaluation. A matched delivery is saved before WorkManager enqueue. Attempt rows are appended by the worker. Stable IDs link each stage.

## Interface Contract

The local history screen is private to this app. It lists recent captures and shows linked delivery/attempt details. Search matches sender, body/reference, and state. It does not transmit data. HTTP 2xx is described as transport delivery pending application-specific acknowledgement policy.

## Quickstart

1. Build and install debug app on a test device.
2. Configure one test webhook rule and send a matching SMS; history shows capture, rule, queued delivery, then HTTP outcome.
3. Send an unmatched SMS; history shows unmatched with no delivery.
4. Make endpoint return 503, restart app, and confirm attempt and retry state remain visible.

## Project Structure

`app/src/main/java/tech/bogomolov/incomingsmsgateway/` gains journal storage and history Activity. Existing receiver, worker, and request classes are updated. Android test folder gains journal persistence tests.

## Complexity Tracking

No constitution violations.
