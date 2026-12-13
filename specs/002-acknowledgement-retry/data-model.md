# Data model

## Forwarding rule

Add `require_json_ack` Boolean to stored JSON, default `false` when absent. Existing exports/imports use the same rule JSON.

## Journal delivery

Existing `deliveries` row retains capture ID, rule ID, destination, and state. Schema version 2 adds a nullable SHA-256 fingerprint of the rule URL at capture time. New states: `app_accepted` and `needs_review`. `http_delivered`, `failed`, `queue_failed`, and `retrying` remain. A manual retry reuses the row and sets it to `queued` only from a terminal eligible state after checking the fingerprint against the enabled current rule. Existing rows migrate without a fingerprint and remain visible; manual retry is blocked for those rows because their original URL cannot be verified.

## Journal attempt

Each actual HTTP request gets an existing attempt row with timestamp, number, HTTP status, and interpreted outcome. No raw response or credentials are stored. Later retries append rather than replace prior attempts.
