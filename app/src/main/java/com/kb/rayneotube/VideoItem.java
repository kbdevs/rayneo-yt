package com.kb.rayneotube;

final class VideoItem {
    final String videoId;
    final String title;
    final String channel;
    final String thumbnailUrl;

    VideoItem(String videoId, String title, String channel, String thumbnailUrl) {
        this.videoId = videoId;
        this.title = title;
        this.channel = channel;
        this.thumbnailUrl = thumbnailUrl;
    }
}
