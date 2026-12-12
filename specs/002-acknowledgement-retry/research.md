# Research decisions

- **Policy**: A Boolean opt-in rule field is sufficient for the first explicit acknowledgement format. Existing rules remain HTTP 2xx based. Alternative arbitrary JSONPath configuration would add unbounded parsing and UI complexity without a second real destination contract.
- **Response**: Read a small bounded UTF-8 success body when strict acknowledgement is enabled. A larger or malformed body is review-needed. Do not write response text into logs or the journal.
- **Retry**: Reconstruct from the current configured rule only if the rule still exists, is enabled, and its URL matches the original journal destination. Capture body and send timestamp are already in private storage. No endpoint secrets are copied into the journal.
- **Race control**: Atomically change a terminal delivery to queued in SQLite before enqueueing. A second tap sees queued and cannot enqueue again. If enqueue fails, mark queue_failed.
- **Existing failed store**: A selective retry removes only a matching old failed record after successful enqueue; bulk retry remains available for legacy records.
