package tech.bogomolov.incomingsmsgateway;

import android.annotation.SuppressLint;
import android.util.Log;

import androidx.annotation.NonNull;

import org.apache.http.conn.ssl.AllowAllHostnameVerifier;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.KeyManagementException;
import java.security.NoSuchAlgorithmException;
import java.util.Iterator;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.net.ssl.HttpsURLConnection;

import tech.bogomolov.incomingsmsgateway.SSLSocketFactory.TLSSocketFactory;

public class Request {

    private final String payload;
    private boolean ignoreSsl = false;
    private boolean useChunkedMode = true;
    private String error = null;
    private int responseCode = -1;
    private boolean captureSuccessBody = false;
    private boolean responseTruncated = false;
    private String responseBody;

    private HttpURLConnection connection;

    public static final String RESULT_SUCCESS = "success";
    public static final String RESULT_ERROR = "error";
    public static final String RESULT_RETRY = "error_retry";

    public Request(String urlString, String payload) {
        this.payload = payload;

        URL url;
        try {
            url = new URL(urlString);
        } catch (MalformedURLException e) {
            Log.e("SmsGateway", "malformed destination URL");
            this.error = RESULT_ERROR;
            return;
        }

        try {
            this.connection = (HttpURLConnection) url.openConnection();
        } catch (IOException e) {
            Log.e("SmsGateway", "open connection error: " + e.getClass().getSimpleName());
            this.error = RESULT_ERROR;
            return;
        }

        this.connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
    }

    public void setJsonHeaders(String headers) {
        JSONObject headersObj;
        try {
            headersObj = new JSONObject(headers);
            Iterator<String> keys = headersObj.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                if (headersObj.get(key) instanceof JSONObject) {
                    Log.e("SmsGateway", "only string supported in json");
                    continue;
                }

                this.connection.setRequestProperty(key, (String) headersObj.get(key));
            }
        } catch (JSONException e) {
            Log.e("SmsGateway", "invalid header configuration");
            this.error = RESULT_ERROR;
        }
    }

    public static String convertByteToHexadecimal(@NonNull byte[] byteArray) {
        StringBuilder hex = new StringBuilder();
        for (byte i : byteArray) {
            hex.append(String.format("%02x", i));
        }
        return hex.toString();
    }

    public static String computeHmacSha256Hex(@NonNull String secret, @NonNull String body)
            throws NoSuchAlgorithmException, InvalidKeyException {
        String algorithm = "HmacSHA256";
        SecretKeySpec secretKeySpec =
                new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), algorithm);
        Mac mac = Mac.getInstance(algorithm);
        mac.init(secretKeySpec);
        return convertByteToHexadecimal(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
    }

    public void setSignatureHeader(@NonNull String secret, @NonNull String body) {
        try {
            this.connection.setRequestProperty("X-Signature", computeHmacSha256Hex(secret, body));
        } catch (NoSuchAlgorithmException | InvalidKeyException | IllegalArgumentException e) {
            // IllegalArgumentException covers an empty secret, which SecretKeySpec
            // rejects — never let a bad signing config crash the delivery path.
            Log.e("SmsGateway", "HMAC signature error: " + e.getClass().getSimpleName());
        }
    }


    public void setIgnoreSsl(boolean ignoreSsl) {
        this.ignoreSsl = ignoreSsl;
    }

    public void setUseChunkedMode(boolean useChunkedMode) {
        this.useChunkedMode = useChunkedMode;
    }

    // HTTP status of the last execute(), or -1 if the request never got a response
    // (malformed URL, connection failure, or not yet executed).
    public int getResponseCode() {
        return this.responseCode;
    }

    public void setCaptureSuccessBody(boolean captureSuccessBody) {
        this.captureSuccessBody = captureSuccessBody;
    }

    public String getResponseBody() {
        return responseBody;
    }

    public boolean isResponseTruncated() {
        return responseTruncated;
    }

    /** Returns null if a response exceeds the in-memory acknowledgement limit. */
    static String readBoundedSuccessBody(InputStream stream) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[512];
        int count;
        while ((count = stream.read(buffer)) != -1) {
            if (bytes.size() + count > 4096) return null;
            bytes.write(buffer, 0, count);
        }
        return new String(bytes.toByteArray(), StandardCharsets.UTF_8);
    }

    @SuppressLint({"AllowAllHostnameVerifier"})
    public String execute() {
        if (this.error != null) {
            return this.error;
        }

        String result = RESULT_SUCCESS;

        try {
            if (this.connection instanceof HttpsURLConnection) {
                ((HttpsURLConnection) this.connection).setSSLSocketFactory(
                        new TLSSocketFactory(this.ignoreSsl)
                );

                if (this.ignoreSsl) {
                    ((HttpsURLConnection) this.connection).setHostnameVerifier(new AllowAllHostnameVerifier());
                }
            }

            this.connection.setDoOutput(true);
            if (this.useChunkedMode) {
                this.connection.setChunkedStreamingMode(0);
            } else {
                // Content-Length must be the UTF-8 byte count, not the char count, or a
                // payload with multi-byte characters gets truncated server-side.
                this.connection.setFixedLengthStreamingMode(
                        this.payload.getBytes(StandardCharsets.UTF_8).length);
            }

            OutputStream out = new BufferedOutputStream(this.connection.getOutputStream());

            BufferedWriter writer;
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.KITKAT) {
                writer = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8));
            } else {
                writer = new BufferedWriter(new OutputStreamWriter(out));
            }

            writer.write(this.payload);
            writer.flush();
            writer.close();
            out.close();

            // getResponseCode() does not throw on 4xx/5xx, so read it first.
            // The actual error body (if any) is exposed via getErrorStream(), not
            // getInputStream() — reading getInputStream() on a non-2xx response throws.
            this.responseCode = this.connection.getResponseCode();

            boolean isSuccess = this.responseCode >= 200 && this.responseCode < 300;
            if (isSuccess) {
                // Once the server returned 2xx, a body-read error is ambiguous;
                // the strict policy will mark it for review rather than re-send.
                try (InputStream responseStream = this.connection.getInputStream()) {
                    if (responseStream != null && captureSuccessBody) {
                        responseBody = readBoundedSuccessBody(responseStream);
                        responseTruncated = responseBody == null;
                    }
                } catch (IOException e) {
                    if (!captureSuccessBody) throw e;
                    responseTruncated = true;
                }
            } else {
                InputStream responseStream = this.connection.getErrorStream();
                if (responseStream != null) new BufferedInputStream(responseStream).close();
            }

            if (!isSuccess) {
                Log.e("SmsGateway", "response code: " + this.responseCode);
                result = RESULT_RETRY;
            }
        } catch (NoSuchAlgorithmException e) {
            Log.e("SmsGateway", "SSL algorithm error: " + e.getClass().getSimpleName());
            result = RESULT_ERROR;
        } catch (KeyManagementException e) {
            Log.e("SmsGateway", "SSL factory error: " + e.getClass().getSimpleName());
            result = RESULT_ERROR;
        } catch (IOException e) {
            Log.e("SmsGateway", "IO error: " + e.getClass().getSimpleName());
            result = RESULT_RETRY;
        } finally {
            if (this.connection != null) {
                this.connection.disconnect();
            }
        }

        return result;
    }
}
