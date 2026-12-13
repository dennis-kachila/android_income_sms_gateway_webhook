# Verification quickstart

1. Configure a test rule with JSON acknowledgement required and a non-production endpoint.
2. Return 200 `{"accepted":true}` and verify `app_accepted` appears in history.
3. Return 202 `{"ignored":true}` and verify `needs_review` appears without automatic retry.
4. Return 200 empty or malformed JSON and verify `needs_review`.
5. Retry one review-needed delivery after confirmation. Verify one new queued job and appended attempt; a second quick tap is refused.
6. Change or disable the rule, then verify history refuses manual retry of an old failed item.
7. Load an old rule without the policy field and verify its 2xx behavior is unchanged.

## APK smoke test

The pull request's `Tests` workflow builds `app-debug.apk` and uploads it as the `sms-forwarder-debug-apk` artifact. Download the artifact ZIP, extract the APK, and install it on a test phone. Configure a non-production webhook and a test sender before granting SMS access. Verify a real incoming SMS appears in History, the webhook receives it once, and its acknowledgement changes the visible outcome. Then force a review-needed response and confirm that retry queues only that one delivery. Keep the existing production forwarder disabled during this test to prevent duplicate forwarding.

The debug APK uses Android's debug signing key. It is suitable for testing and cannot upgrade an installation signed with a different key. A release APK needs a private signing key kept outside Git and a version bump.
