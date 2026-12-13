# Acknowledgement contract

For a rule with `require_json_ack=false`, any HTTP status from 200 through 299 completes the worker and records `http_delivered`.

For `require_json_ack=true`, a 2xx response with a JSON object containing top-level Boolean `accepted: true` completes the worker and records `app_accepted`. `duplicate: true` does not negate acceptance. A 2xx response with `ignored: true`, `accepted: false`, missing `accepted`, malformed JSON, or an oversized body completes transport but records `needs_review`. It is not automatically retried. Other HTTP statuses retain current retry/failure behavior.

The parser reads a bounded success body and never persists it. The operator confirms any manual retry, since the destination may already have processed the first request.
