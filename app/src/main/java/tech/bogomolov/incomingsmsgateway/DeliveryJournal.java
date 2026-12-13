package tech.bogomolov.incomingsmsgateway;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.text.DateFormat;
import java.util.Date;
import java.util.List;

/** App-private evidence of what the receiver observed and what HTTP delivery did. */
public final class DeliveryJournal extends SQLiteOpenHelper {
    private static final String NAME = "delivery_journal.db";
    private static final int VERSION = 2;
    private final Context context;

    public DeliveryJournal(Context context) {
        super(context, NAME, null, VERSION);
        this.context = context.getApplicationContext();
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE captures (id TEXT PRIMARY KEY, sender TEXT NOT NULL, body TEXT NOT NULL, sim TEXT NOT NULL, sent_at INTEGER NOT NULL, observed_at INTEGER NOT NULL, state TEXT NOT NULL)");
        db.execSQL("CREATE TABLE deliveries (id TEXT PRIMARY KEY, capture_id TEXT NOT NULL, rule_id TEXT NOT NULL, destination TEXT NOT NULL, destination_fingerprint TEXT, state TEXT NOT NULL, queued_at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE attempts (id INTEGER PRIMARY KEY AUTOINCREMENT, delivery_id TEXT NOT NULL, attempted_at INTEGER NOT NULL, attempt_number INTEGER NOT NULL, outcome TEXT NOT NULL, http_status INTEGER)");
        db.execSQL("CREATE INDEX idx_captures_observed ON captures(observed_at DESC)");
        db.execSQL("CREATE INDEX idx_deliveries_capture ON deliveries(capture_id)");
        db.execSQL("CREATE INDEX idx_attempts_delivery ON attempts(delivery_id, attempted_at DESC)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            // Existing deliveries stay visible. Their unknown original URL
            // prevents a manual retry until a new capture records a fingerprint.
            db.execSQL("ALTER TABLE deliveries ADD COLUMN destination_fingerprint TEXT");
        }
    }

    public static String stableId(String... values) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String value : values) {
                byte[] bytes = (value == null ? "" : value).getBytes(StandardCharsets.UTF_8);
                digest.update((byte) (bytes.length >>> 24));
                digest.update((byte) (bytes.length >>> 16));
                digest.update((byte) (bytes.length >>> 8));
                digest.update((byte) bytes.length);
                digest.update(bytes);
            }
            byte[] hash = digest.digest();
            StringBuilder result = new StringBuilder();
            for (byte b : hash) result.append(String.format(java.util.Locale.US, "%02x", b & 0xff));
            return result.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public String capture(String sender, String body, String sim, long sentAt, long observedAt) {
        String id = stableId(sender, body, sim, Long.toString(sentAt));
        ContentValues values = new ContentValues();
        values.put("id", id);
        values.put("sender", sender);
        values.put("body", body);
        values.put("sim", sim);
        values.put("sent_at", sentAt);
        values.put("observed_at", observedAt);
        values.put("state", "unmatched");
        getWritableDatabase().insertWithOnConflict("captures", null, values, SQLiteDatabase.CONFLICT_IGNORE);
        return id;
    }

    public String queue(String captureId, String ruleId, String destination, long queuedAt) {
        return queue(captureId, ruleId, destination, null, queuedAt);
    }

    public String queue(String captureId, String ruleId, String destination,
                        String destinationFingerprint, long queuedAt) {
        String id = stableId(captureId, ruleId);
        ContentValues values = new ContentValues();
        values.put("id", id);
        values.put("capture_id", captureId);
        values.put("rule_id", ruleId);
        values.put("destination", destination);
        values.put("destination_fingerprint", destinationFingerprint);
        values.put("state", "queued");
        values.put("queued_at", queuedAt);
        long inserted = getWritableDatabase().insertWithOnConflict("deliveries", null, values, SQLiteDatabase.CONFLICT_IGNORE);
        ContentValues capture = new ContentValues();
        capture.put("state", "matched");
        getWritableDatabase().update("captures", capture, "id=?", new String[]{captureId});
        return inserted == -1 ? null : id;
    }

    public void attempt(String deliveryId, int attemptNumber, String outcome, int httpStatus) {
        if (deliveryId == null) return; // Legacy queued jobs have no journal ID.
        SQLiteDatabase db = getWritableDatabase();
        ContentValues attempt = new ContentValues();
        attempt.put("delivery_id", deliveryId);
        attempt.put("attempted_at", System.currentTimeMillis());
        attempt.put("attempt_number", attemptNumber);
        try (Cursor prior = db.rawQuery("SELECT COALESCE(MAX(attempt_number), 0) FROM attempts WHERE delivery_id=?",
                new String[]{deliveryId})) {
            if (prior.moveToFirst()) attempt.put("attempt_number", Math.max(attemptNumber, prior.getInt(0) + 1));
        }
        attempt.put("outcome", outcome);
        if (httpStatus >= 0) attempt.put("http_status", httpStatus);
        db.insertOrThrow("attempts", null, attempt);
        ContentValues delivery = new ContentValues();
        delivery.put("state", outcome);
        db.update("deliveries", delivery, "id=?", new String[]{deliveryId});
    }

    public void setState(String deliveryId, String state) {
        if (deliveryId == null) return;
        ContentValues values = new ContentValues();
        values.put("state", state);
        getWritableDatabase().update("deliveries", values, "id=?", new String[]{deliveryId});
    }

    public Capture getCapture(String captureId) {
        try (Cursor cursor = getReadableDatabase().query("captures",
                new String[]{"id", "sender", "body", "sim", "sent_at", "observed_at", "state"},
                "id=?", new String[]{captureId}, null, null, null)) {
            if (!cursor.moveToFirst()) return null;
            return new Capture(cursor.getString(0), cursor.getString(1), cursor.getString(2),
                    cursor.getString(3), cursor.getLong(4), cursor.getLong(5), cursor.getString(6));
        }
    }

    public List<Delivery> deliveriesForCapture(String captureId) {
        List<Delivery> result = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query("deliveries",
                new String[]{"id", "capture_id", "rule_id", "destination", "destination_fingerprint", "state"},
                "capture_id=?", new String[]{captureId}, null, null, "queued_at ASC")) {
            while (cursor.moveToNext()) result.add(new Delivery(cursor.getString(0), cursor.getString(1),
                    cursor.getString(2), cursor.getString(3), cursor.getString(4), cursor.getString(5)));
        }
        return result;
    }

    public Delivery getDelivery(String deliveryId) {
        try (Cursor cursor = getReadableDatabase().query("deliveries",
                new String[]{"id", "capture_id", "rule_id", "destination", "destination_fingerprint", "state"},
                "id=?", new String[]{deliveryId}, null, null, null)) {
            if (!cursor.moveToFirst()) return null;
            return new Delivery(cursor.getString(0), cursor.getString(1), cursor.getString(2),
                    cursor.getString(3), cursor.getString(4), cursor.getString(5));
        }
    }

    public boolean reserveRetry(String deliveryId) {
        ContentValues values = new ContentValues();
        values.put("state", "queued");
        return getWritableDatabase().update("deliveries", values,
                "id=? AND state IN ('failed','queue_failed','needs_review')",
                new String[]{deliveryId}) == 1;
    }

    public List<Capture> search(String query, int limit) {
        List<Capture> result = new ArrayList<>();
        String where = null;
        String[] args = null;
        if (query != null && !query.trim().isEmpty()) {
            where = "sender LIKE ? ESCAPE '\\' OR body LIKE ? ESCAPE '\\' OR state LIKE ? ESCAPE '\\'";
            String term = "%" + query.trim().replace("\\", "\\\\")
                    .replace("%", "\\%").replace("_", "\\_") + "%";
            args = new String[]{term, term, term};
        }
        try (Cursor cursor = getReadableDatabase().query("captures",
                new String[]{"id", "sender", "body", "sim", "sent_at", "observed_at", "state"},
                where, args, null, null, "observed_at DESC", Integer.toString(limit))) {
            while (cursor.moveToNext()) {
                result.add(new Capture(cursor.getString(0), cursor.getString(1), cursor.getString(2),
                        cursor.getString(3), cursor.getLong(4), cursor.getLong(5), cursor.getString(6)));
            }
        }
        return result;
    }

    public List<String> details(String captureId) {
        List<String> lines = new ArrayList<>();
        try (Cursor deliveries = getReadableDatabase().query("deliveries",
                new String[]{"id", "rule_id", "destination", "state"}, "capture_id=?",
                new String[]{captureId}, null, null, "queued_at ASC")) {
            while (deliveries.moveToNext()) {
                String deliveryId = deliveries.getString(0);
                lines.add(context.getString(R.string.history_rule_line, deliveries.getString(1),
                        deliveries.getString(2), label(deliveries.getString(3))));
                try (Cursor attempts = getReadableDatabase().query("attempts",
                        new String[]{"attempted_at", "attempt_number", "outcome", "http_status"},
                        "delivery_id=?", new String[]{deliveryId}, null, null, "attempted_at ASC")) {
                    while (attempts.moveToNext()) {
                        String when = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                .format(new Date(attempts.getLong(0)));
                        String status = attempts.isNull(3) ? "" : " · HTTP " + attempts.getInt(3);
                        lines.add(context.getString(R.string.history_attempt_line, attempts.getInt(1),
                                when, label(attempts.getString(2)), status));
                    }
                }
            }
        }
        return lines;
    }

    public String label(String state) {
        if ("unmatched".equals(state)) return context.getString(R.string.history_state_unmatched);
        if ("matched".equals(state)) return context.getString(R.string.history_state_matched);
        if ("queued".equals(state)) return context.getString(R.string.history_state_queued);
        if ("retrying".equals(state)) return context.getString(R.string.history_state_retrying);
        if ("failed".equals(state)) return context.getString(R.string.history_state_failed);
        if ("queue_failed".equals(state)) return context.getString(R.string.history_state_queue_failed);
        if ("http_delivered".equals(state)) return context.getString(R.string.history_state_http_delivered);
        if ("app_accepted".equals(state)) return context.getString(R.string.history_state_app_accepted);
        if ("needs_review".equals(state)) return context.getString(R.string.history_state_needs_review);
        return state;
    }

    public static final class Delivery {
        public final String id, captureId, ruleId, destination, destinationFingerprint, state;
        Delivery(String id, String captureId, String ruleId, String destination,
                 String destinationFingerprint, String state) {
            this.id = id; this.captureId = captureId; this.ruleId = ruleId;
            this.destination = destination; this.destinationFingerprint = destinationFingerprint;
            this.state = state;
        }

        public boolean canRetry() {
            return "failed".equals(state) || "queue_failed".equals(state) || "needs_review".equals(state);
        }
    }

    public static final class Capture {
        public final String id, sender, body, sim, state;
        public final long sentAt, observedAt;
        Capture(String id, String sender, String body, String sim, long sentAt, long observedAt, String state) {
            this.id = id; this.sender = sender; this.body = body; this.sim = sim;
            this.sentAt = sentAt; this.observedAt = observedAt; this.state = state;
        }
    }
}
