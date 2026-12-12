package tech.bogomolov.incomingsmsgateway;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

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
}
