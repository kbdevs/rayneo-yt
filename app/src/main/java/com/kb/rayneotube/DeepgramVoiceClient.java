package com.kb.rayneotube;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

final class DeepgramVoiceClient {
    private static final String LISTEN_ENDPOINT =
        "https://api.deepgram.com/v1/listen?model=nova-3&smart_format=true&language=en-US";

    String transcribe(byte[] wavAudio, String apiKey) throws IOException, JSONException {
        HttpURLConnection connection = (HttpURLConnection) new URL(LISTEN_ENDPOINT).openConnection();
        connection.setConnectTimeout(12_000);
        connection.setReadTimeout(25_000);
        connection.setRequestMethod("POST");
        connection.setDoOutput(true);
        connection.setRequestProperty("Authorization", "Token " + apiKey);
        connection.setRequestProperty("Content-Type", "audio/wav");
        connection.setFixedLengthStreamingMode(wavAudio.length);

        try (OutputStream output = connection.getOutputStream()) {
            output.write(wavAudio);
        }

        int responseCode = connection.getResponseCode();
        InputStream stream = responseCode >= 200 && responseCode < 300
            ? connection.getInputStream()
            : connection.getErrorStream();
        String body = read(stream);
        connection.disconnect();

        if (responseCode < 200 || responseCode >= 300) {
            throw new IOException(parseError(body, responseCode));
        }

        return parseTranscript(body);
    }

    private static String parseTranscript(String body) throws JSONException, IOException {
        JSONObject root = new JSONObject(body);
        JSONObject results = root.optJSONObject("results");
        JSONArray channels = results == null ? null : results.optJSONArray("channels");
        JSONObject channel = channels == null || channels.length() == 0 ? null : channels.optJSONObject(0);
        JSONArray alternatives = channel == null ? null : channel.optJSONArray("alternatives");
        JSONObject alternative = alternatives == null || alternatives.length() == 0
            ? null
            : alternatives.optJSONObject(0);
        String transcript = alternative == null ? "" : alternative.optString("transcript", "").trim();
        if (transcript.isEmpty()) {
            throw new IOException("No speech heard. Tap again.");
        }
        return transcript;
    }

    private static String parseError(String body, int responseCode) {
        try {
            JSONObject error = new JSONObject(body).optJSONObject("err_msg") == null
                ? new JSONObject(body).optJSONObject("error")
                : null;
            if (error != null) {
                String message = error.optString("message", "");
                if (!message.isEmpty()) {
                    return "Deepgram failed: " + message;
                }
            }
            JSONObject root = new JSONObject(body);
            String message = root.optString("err_msg", "");
            if (!message.isEmpty()) {
                return "Deepgram failed: " + message;
            }
        } catch (JSONException ignored) {
            // Fall through to generic message.
        }
        return "Deepgram failed with HTTP " + responseCode;
    }

    private static String read(InputStream stream) throws IOException {
        if (stream == null) {
            return "";
        }

        StringBuilder builder = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                builder.append(line);
            }
        }
        return builder.toString();
    }
}
