package tech.bogomolov.incomingsmsgateway;

import static org.junit.Assert.assertEquals;

import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.work.Data;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicInteger;

@RunWith(AndroidJUnit4.class)
public class DeliveryRetryTest {
    private Context context;
    private ForwardingConfig rule;
    private String deliveryId;

    @Before public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        context.deleteDatabase("delivery_journal.db");
        context.getSharedPreferences(context.getString(R.string.key_phones_preference), Context.MODE_PRIVATE)
                .edit().clear().commit();
        FailedMessage.clear(context);
        rule = new ForwardingConfig(context);
        rule.setSender("M-PESA");
        rule.setUrl("https://example.com/hook");
        rule.setTemplate(ForwardingConfig.getDefaultJsonTemplate());
        rule.setHeaders(ForwardingConfig.getDefaultJsonHeaders());
        rule.setRetriesNumber(1);
        rule.save();
        try (DeliveryJournal journal = new DeliveryJournal(context)) {
            String captureId = journal.capture("M-PESA", "UL123ABC Confirmed", "sim1", 123, 456);
            deliveryId = journal.queue(captureId, rule.getKey(), "example.com",
                    DeliveryJournal.stableId("destination", rule.getUrl()), 789);
            journal.setState(deliveryId, "failed");
        }
    }

    @Test public void oneTerminalDeliveryQueuesOnceAndRemovesOnlyItsFailedRecord() {
        Data data = RequestWorker.dataForConfig(rule, "M-PESA", "sim1", "UL123ABC Confirmed", 123, deliveryId);
        FailedMessage.save(context, data);
        AtomicInteger enqueued = new AtomicInteger();
        DeliveryRetry.Enqueuer fake = (ctx, work) -> {
            assertEquals(deliveryId, work.getString(RequestWorker.DATA_DELIVERY_ID));
            enqueued.incrementAndGet();
        };
        assertEquals(DeliveryRetry.Result.QUEUED, DeliveryRetry.retry(context, deliveryId, fake));
        assertEquals(DeliveryRetry.Result.NOT_ELIGIBLE, DeliveryRetry.retry(context, deliveryId, fake));
        assertEquals(1, enqueued.get());
        assertEquals(0, FailedMessage.getCount(context));
    }

    @Test public void changedOrDisabledRuleCannotReceiveOldMessage() {
        rule.setUrl("https://example.com/other");
        rule.save();
        AtomicInteger enqueued = new AtomicInteger();
        DeliveryRetry.Enqueuer fake = (ctx, work) -> enqueued.incrementAndGet();
        assertEquals(DeliveryRetry.Result.DESTINATION_CHANGED,
                DeliveryRetry.retry(context, deliveryId, fake));
        rule.setUrl("https://example.com/hook");
        rule.setIsSmsEnabled(false);
        rule.save();
        assertEquals(DeliveryRetry.Result.RULE_UNAVAILABLE,
                DeliveryRetry.retry(context, deliveryId, fake));
        assertEquals(0, enqueued.get());
    }

    @Test public void enqueueFailureReturnsDeliveryToRetryableState() {
        assertEquals(DeliveryRetry.Result.QUEUE_FAILED,
                DeliveryRetry.retry(context, deliveryId, (ctx, work) -> {
                    throw new IllegalStateException("test enqueue failure");
                }));
        try (DeliveryJournal journal = new DeliveryJournal(context)) {
            assertEquals("queue_failed", journal.getDelivery(deliveryId).state);
        }
    }
}
