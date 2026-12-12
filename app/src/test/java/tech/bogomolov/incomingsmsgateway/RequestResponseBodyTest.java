package tech.bogomolov.incomingsmsgateway;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

public class RequestResponseBodyTest {
    @Test public void readsSmallSuccessBody() throws Exception {
        String body = "{\"accepted\":true}";
        assertEquals(body, Request.readBoundedSuccessBody(
                new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8))));
    }

    @Test public void rejectsOversizedSuccessBody() throws Exception {
        byte[] body = new byte[4097];
        assertNull(Request.readBoundedSuccessBody(new ByteArrayInputStream(body)));
    }
}
