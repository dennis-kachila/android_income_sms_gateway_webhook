package tech.bogomolov.incomingsmsgateway;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class DeliveryJournalTest {
    private Context context;

    @Before public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        context.deleteDatabase("delivery_journal.db");
    }

    @After public void tearDown() {
        context.deleteDatabase("delivery_journal.db");
    }

    @Test public void unmatchedCapturePersistsAfterReopen() {
        String id;
        try (DeliveryJournal journal = new DeliveryJournal(context)) {
            id = journal.capture("M-PESA", "UL123ABC Confirmed", "sim1", 1234, 5678);
            assertEquals(id, journal.capture("M-PESA", "UL123ABC Confirmed", "sim1", 1234, 9000));
        }
        try (DeliveryJournal journal = new DeliveryJournal(context)) {
            assertEquals(1, journal.search("UL123ABC", 20).size());
            assertEquals("unmatched", journal.search("UL123ABC", 20).get(0).state);
            assertTrue(journal.details(id).isEmpty());
        }
    }

    @Test public void deliveryAndHttpAttemptRemainLinked() {
        try (DeliveryJournal journal = new DeliveryJournal(context)) {
            String capture = journal.capture("M-PESA", "UL456DEF", "sim2", 1, 2);
            String delivery = journal.queue(capture, "rule-a", "example.com", 3);
            assertNotNull(delivery);
            assertNull(journal.queue(capture, "rule-a", "example.com", 4));
            journal.attempt(delivery, 1, "retrying", 503);
            journal.attempt(delivery, 2, "http_delivered", 200);
            assertEquals("matched", journal.search("UL456DEF", 20).get(0).state);
            assertEquals(3, journal.details(capture).size());
            assertTrue(journal.details(capture).get(2).contains("HTTP 200"));
            journal.setState(delivery, "failed");
            assertEquals(3, journal.details(capture).size());
        }
    }

    @Test public void terminalDeliveryCanBeReservedOnlyOnce() {
        try (DeliveryJournal journal = new DeliveryJournal(context)) {
            String capture = journal.capture("M-PESA", "UL789XYZ", "sim1", 1, 2);
            String fingerprint = DeliveryJournal.stableId("destination", "https://example.com/hook");
            String delivery = journal.queue(capture, "rule-1", "example.com", fingerprint, 3);
            journal.attempt(delivery, 1, "needs_review", 202);
            assertEquals(fingerprint, journal.getDelivery(delivery).destinationFingerprint);
            assertTrue(journal.reserveRetry(delivery));
            assertTrue(!journal.reserveRetry(delivery));
            journal.attempt(delivery, 1, "app_accepted", 200);
            assertEquals(3, journal.details(capture).size());
            assertEquals("app_accepted", journal.getDelivery(delivery).state);
            assertTrue(!journal.reserveRetry(delivery));
        }
    }

    @Test public void versionOneJournalUpgradesWithoutLosingEvidence() {
        SQLiteDatabase old = context.openOrCreateDatabase("delivery_journal.db", Context.MODE_PRIVATE, null);
        old.execSQL("CREATE TABLE captures (id TEXT PRIMARY KEY, sender TEXT NOT NULL, body TEXT NOT NULL, sim TEXT NOT NULL, sent_at INTEGER NOT NULL, observed_at INTEGER NOT NULL, state TEXT NOT NULL)");
        old.execSQL("CREATE TABLE deliveries (id TEXT PRIMARY KEY, capture_id TEXT NOT NULL, rule_id TEXT NOT NULL, destination TEXT NOT NULL, state TEXT NOT NULL, queued_at INTEGER NOT NULL)");
        old.execSQL("CREATE TABLE attempts (id INTEGER PRIMARY KEY AUTOINCREMENT, delivery_id TEXT NOT NULL, attempted_at INTEGER NOT NULL, attempt_number INTEGER NOT NULL, outcome TEXT NOT NULL, http_status INTEGER)");
        old.execSQL("INSERT INTO captures VALUES ('capture-1','M-PESA','ULOLD','sim1',1,2,'matched')");
        old.execSQL("INSERT INTO deliveries VALUES ('delivery-1','capture-1','rule-1','example.com','failed',3)");
        old.setVersion(1);
        old.close();

        try (DeliveryJournal journal = new DeliveryJournal(context)) {
            assertEquals(1, journal.search("ULOLD", 10).size());
            assertEquals(1, journal.deliveriesForCapture("capture-1").size());
            assertNull(journal.getDelivery("delivery-1").destinationFingerprint);
            assertEquals("failed", journal.getDelivery("delivery-1").state);
        }
    }
}
