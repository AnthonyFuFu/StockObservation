package com.anthonyfu.model;

import java.time.LocalDateTime;

/**
 * 直播間資訊。ownerId 為開台者帳號，mentorId 為專家；管理員開台時沒有 mentorId
 */
public record LiveRoom(
        String roomId,
        String title,
        String streamerName,
        Long ownerId,
        Long mentorId,
        Status status,
        LocalDateTime startedAt,
        int viewerCount
) {
    public enum Status {
        LIVE, OFFLINE
    }

    public static LiveRoom create(String roomId, String title, String streamerName, Long ownerId, Long mentorId) {
        return new LiveRoom(roomId, title, streamerName, ownerId, mentorId,
                Status.LIVE, LocalDateTime.now(), 0);
    }

    public LiveRoom withViewerCount(int count) {
        return new LiveRoom(roomId, title, streamerName, ownerId, mentorId, status, startedAt, count);
    }
}
