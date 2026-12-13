package tech.bogomolov.incomingsmsgateway;

import org.json.JSONException;
import org.json.JSONObject;

/** Interprets only the small in-memory success body; never persists its text. */
public final class Acknowledgement {
    private Acknowledgement() { }

    public static String classify(String body, boolean truncated) {
        if (truncated || body == null || body.isEmpty()) return "needs_review";
        try {
            JSONObject json = new JSONObject(body);
            if (Boolean.TRUE.equals(json.opt("ignored"))) return "needs_review";
            return Boolean.TRUE.equals(json.opt("accepted")) ? "app_accepted" : "needs_review";
        } catch (JSONException e) {
            return "needs_review";
        }
    }
}
