package tech.bogomolov.incomingsmsgateway;

import static org.junit.Assert.assertEquals;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class AcknowledgementTest {
    @Test public void acceptedAndDuplicateAreAccepted() {
        assertEquals("app_accepted", Acknowledgement.classify("{\"accepted\":true}", false));
        assertEquals("app_accepted", Acknowledgement.classify("{\"accepted\":true,\"duplicate\":true}", false));
    }

    @Test public void ignoredAndAmbiguousStayForReview() {
        assertEquals("needs_review", Acknowledgement.classify("{\"ignored\":true}", false));
        assertEquals("needs_review", Acknowledgement.classify("{\"accepted\":true,\"ignored\":true}", false));
        assertEquals("needs_review", Acknowledgement.classify("{\"accepted\":\"true\"}", false));
        assertEquals("needs_review", Acknowledgement.classify("not json", false));
        assertEquals("needs_review", Acknowledgement.classify("{\"accepted\":true}", true));
    }
}
