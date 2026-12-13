package tech.bogomolov.incomingsmsgateway;

import android.content.Context;

import androidx.work.Data;

/** Operator-initiated retry of one journaled delivery. */
public final class DeliveryRetry {
    private DeliveryRetry() { }

    interface Enqueuer {
        void enqueue(Context context, Data data);
    }

    public enum Result {
        QUEUED, NOT_ELIGIBLE, RULE_UNAVAILABLE, DESTINATION_UNVERIFIED,
        DESTINATION_CHANGED, QUEUE_FAILED
    }

    public static Result retry(Context context, String deliveryId) {
        return retry(context, deliveryId, RequestWorker::enqueue);
    }

    static Result retry(Context context, String deliveryId, Enqueuer enqueuer) {
        try (DeliveryJournal journal = new DeliveryJournal(context)) {
            DeliveryJournal.Delivery delivery = journal.getDelivery(deliveryId);
            if (delivery == null || !delivery.canRetry()) return Result.NOT_ELIGIBLE;
            DeliveryJournal.Capture capture = journal.getCapture(delivery.captureId);
            if (capture == null) return Result.NOT_ELIGIBLE;
            if (delivery.destinationFingerprint == null) return Result.DESTINATION_UNVERIFIED;

            ForwardingConfig rule = null;
            for (ForwardingConfig candidate : ForwardingConfig.getAll(context)) {
                String key = candidate.getKey();
                if (key == null || key.isEmpty()) {
                    key = DeliveryJournal.stableId("legacy-rule", candidate.getSender(),
                            candidate.getUrl(), candidate.getTemplate(), candidate.getHeaders());
                }
                if (delivery.ruleId.equals(key)) {
                    rule = candidate;
                    break;
                }
            }
            if (rule == null || !rule.getIsSmsEnabled()) return Result.RULE_UNAVAILABLE;
            if (!delivery.destinationFingerprint.equals(
                    DeliveryJournal.stableId("destination", rule.getUrl()))) {
                return Result.DESTINATION_CHANGED;
            }

            Data data;
            try {
                data = RequestWorker.dataForConfig(rule, capture.sender, capture.sim,
                        capture.body, capture.sentAt, delivery.id);
            } catch (RuntimeException e) {
                return Result.RULE_UNAVAILABLE;
            }
            if (!journal.reserveRetry(delivery.id)) return Result.NOT_ELIGIBLE;
            try {
                enqueuer.enqueue(context, data);
            } catch (RuntimeException e) {
                journal.setState(delivery.id, "queue_failed");
                return Result.QUEUE_FAILED;
            }
            FailedMessage.removeByDeliveryId(context, delivery.id);
            return Result.QUEUED;
        }
    }
}
