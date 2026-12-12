# Verification quickstart

1. Configure a test rule with JSON acknowledgement required and a non-production endpoint.
2. Return 200 `{"accepted":true}` and verify `app_accepted` appears in history.
3. Return 202 `{"ignored":true}` and verify `needs_review` appears without automatic retry.
4. Return 200 empty or malformed JSON and verify `needs_review`.
5. Retry one review-needed delivery after confirmation. Verify one new queued job and appended attempt; a second quick tap is refused.
6. Change or disable the rule, then verify history refuses manual retry of an old failed item.
7. Load an old rule without the policy field and verify its 2xx behavior is unchanged.
