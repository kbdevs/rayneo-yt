package com.kb.rayneotube;

import android.text.Html;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

final class YouTubeSearchClient {
    private static final String SEARCH_ENDPOINT = "https://www.googleapis.com/youtube/v3/search";

    List<VideoItem> search(String query, String apiKey, int maxResults) throws IOException, JSONException {
        String url = SEARCH_ENDPOINT
            + "?part=snippet"
            + "&type=video"
            + "&videoEmbeddable=true"
            + "&videoSyndicated=true"
            + "&safeSearch=none"
            + "&maxResults=" + maxResults
            + "&q=" + encode(query)
            + "&key=" + encode(apiKey);

        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(12_000);
        connection.setReadTimeout(12_000);
        connection.setRequestMethod("GET");
        connection.setRequestProperty("Accept", "application/json");

        int responseCode = connection.getResponseCode();
        InputStream stream = responseCode >= 200 && responseCode < 300
            ? connection.getInputStream()
            : connection.getErrorStream();
        String body = read(stream);
        connection.disconnect();

        if (responseCode < 200 || responseCode >= 300) {
            throw new IOException(parseError(body, responseCode));
        }

        return parseVideos(body);
    }

    private static List<VideoItem> parseVideos(String body) throws JSONException {
        JSONObject root = new JSONObject(body);
        JSONArray items = root.optJSONArray("items");
        List<VideoItem> videos = new ArrayList<>();
        if (items == null) {
            return videos;
        }

        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null) {
                continue;
            }

            JSONObject id = item.optJSONObject("id");
            JSONObject snippet = item.optJSONObject("snippet");
            if (id == null || snippet == null) {
                continue;
            }

            String videoId = id.optString("videoId", "");
            if (videoId.isEmpty()) {
                continue;
            }

            JSONObject thumbnails = snippet.optJSONObject("thumbnails");
            String thumbnailUrl = "";
            if (thumbnails != null) {
                JSONObject medium = thumbnails.optJSONObject("medium");
                JSONObject fallback = thumbnails.optJSONObject("default");
                if (medium != null) {
                    thumbnailUrl = medium.optString("url", "");
                } else if (fallback != null) {
                    thumbnailUrl = fallback.optString("url", "");
                }
            }

            videos.add(new VideoItem(
                videoId,
                clean(snippet.optString("title", "Untitled")),
                clean(snippet.optString("channelTitle", "YouTube")),
                thumbnailUrl
            ));
        }

        return videos;
    }

    private static String parseError(String body, int responseCode) {
        try {
            JSONObject error = new JSONObject(body).optJSONObject("error");
            if (error != null) {
                String message = error.optString("message", "");
                if (!message.isEmpty()) {
                    return "YouTube search failed: " + message;
                }
            }
        } catch (JSONException ignored) {
            // Fall through to generic message.
        }
        return "YouTube search failed with HTTP " + responseCode;
    }

    private static String clean(String value) {
        return Html.fromHtml(value, Html.FROM_HTML_MODE_LEGACY).toString();
    }

    private static String encode(String value) throws IOException {
        return URLEncoder.encode(value, StandardCharsets.UTF_8.name());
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
