package com.example.officespacebooking;

import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.JsonReader;
import android.util.JsonToken;
import android.util.MalformedJsonException;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/** Reads a coursework test profile. Looking up a profile does not sign anyone in. */
public final class UserApiClient {

    private static final String BASE_URL = "http://10.240.72.28/comp2000/coursework/";
    private static final int TIMEOUT_MS = 10000;
    private static final Executor WORKER = Executors.newSingleThreadExecutor();
    private final Handler mainThread = new Handler(Looper.getMainLooper());

    public enum Role { EMPLOYEE, MANAGER }

    public enum Error {
        INVALID_INPUT, NOT_FOUND, ACCESS_DENIED, UNSUPPORTED_ROLE,
        INVALID_RESPONSE, TIMEOUT, NETWORK, SERVER
    }

    public interface Callback {
        void onSuccess(String username, Role role);
        void onError(Error error);
    }

    /** Network and JSON work run in the background. Callbacks run on the UI thread. */
    public void readUser(String studentId, String username, Callback callback) {
        String id = studentId == null ? "" : studentId.trim();
        String name = username == null ? "" : username.trim();

        if (!validSegment(id) || !validSegment(name)) {
            mainThread.post(() -> callback.onError(Error.INVALID_INPUT));
            return;
        }

        WORKER.execute(() -> {
            try {
                Role role = fetchRole(id, name);
                mainThread.post(() -> callback.onSuccess(name, role));
            } catch (LookupException error) {
                Error reason = error.reason;
                mainThread.post(() -> callback.onError(reason));
            } catch (SocketTimeoutException error) {
                mainThread.post(() -> callback.onError(Error.TIMEOUT));
            } catch (MalformedJsonException | EOFException | IllegalStateException error) {
                mainThread.post(() -> callback.onError(Error.INVALID_RESPONSE));
            } catch (IOException | SecurityException error) {
                mainThread.post(() -> callback.onError(Error.NETWORK));
            }
        });
    }

    private static boolean validSegment(String value) {
        return !value.isEmpty() && !value.equals(".") && !value.equals("..")
                && !value.contains("/") && !value.contains("\\");
    }

    private static Role fetchRole(String studentId, String name)
            throws IOException, LookupException {
        URL url = new URL(BASE_URL + "read_user/" + Uri.encode(studentId) + "/" + Uri.encode(name));
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        try {
            connection.setRequestMethod("GET");
            connection.setRequestProperty("Accept", "application/json");
            connection.setUseCaches(false);
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);

            int code = connection.getResponseCode();
            if (code == 404) throw new LookupException(Error.NOT_FOUND);
            if (code == 401 || code == 403) throw new LookupException(Error.ACCESS_DENIED);
            if (code == 400 || code == 422) throw new LookupException(Error.INVALID_INPUT);
            if (code != 200) throw new LookupException(Error.SERVER);

            try (JsonReader json = new JsonReader(new InputStreamReader(
                    connection.getInputStream(), StandardCharsets.UTF_8))) {
                return readProfile(json, name);
            }
        } finally {
            connection.disconnect();
        }
    }

    // The API wraps the account in "user". Ignore passwords and personal information.
    private static Role readProfile(JsonReader json, String expectedName)
            throws IOException, LookupException {
        Role role = null;
        json.beginObject();
        while (json.hasNext()) {
            if ("user".equals(json.nextName())) {
                if (role != null) throw new LookupException(Error.INVALID_RESPONSE);
                role = readAccount(json, expectedName);
            } else {
                json.skipValue();
            }
        }
        json.endObject();
        if (role == null || json.peek() != JsonToken.END_DOCUMENT) {
            throw new LookupException(Error.INVALID_RESPONSE);
        }
        return role;
    }

    private static Role readAccount(JsonReader json, String expectedName)
            throws IOException, LookupException {
        String username = null;
        String type = null;
        json.beginObject();
        while (json.hasNext()) {
            String field = json.nextName();
            if ("username".equals(field)) {
                if (username != null || json.peek() != JsonToken.STRING) {
                    throw new LookupException(Error.INVALID_RESPONSE);
                }
                username = json.nextString();
            } else if ("usertype".equals(field)) {
                if (type != null || json.peek() != JsonToken.STRING) {
                    throw new LookupException(Error.INVALID_RESPONSE);
                }
                type = json.nextString();
            } else {
                json.skipValue();
            }
        }
        json.endObject();
        if (!expectedName.equals(username) || type == null) {
            throw new LookupException(Error.INVALID_RESPONSE);
        }
        if ("employee".equals(type)) return Role.EMPLOYEE;
        if ("manager".equals(type)) return Role.MANAGER;
        throw new LookupException(Error.UNSUPPORTED_ROLE);
    }

    private static final class LookupException extends Exception {
        final Error reason;

        LookupException(Error reason) {
            this.reason = reason;
        }
    }
}
