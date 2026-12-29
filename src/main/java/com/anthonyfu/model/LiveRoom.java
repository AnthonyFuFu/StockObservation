package com.anthonyfu.model;

import java.time.LocalDateTime;

/**
 * 直播間資訊。ownerId 為開台者帳號，mentorId 為專家；管理員開台時沒有 mentorId；
 * keepReplay 代表結束後保留回放給訂閱者
 */
public record LiveRoom(
        String roomId,
        String title,
        String streamerName,
        Long ownerId,
        Long mentorId,
        Status status,
        LocalDateTime startedAt,
        int viewerCount,
        boolean keepReplay
) {
    /** 房間 ID 會出現在網址與 MediaMTX 的路徑中，只允許英文、數字、- 與 _ */
    public static final String ID_PATTERN = "[A-Za-z0-9_-]{3,40}";

    public enum Status {
        LIVE, OFFLINE
    }

    public static LiveRoom create(String roomId, String title, String streamerName, Long ownerId, Long mentorId, boolean keepReplay) {
        return new LiveRoom(roomId, title, streamerName, ownerId, mentorId,
                Status.LIVE, LocalDateTime.now(), 0, keepReplay);
    }

    public LiveRoom withViewerCount(int count) {
        return new LiveRoom(roomId, title, streamerName, ownerId, mentorId, status, startedAt, count, keepReplay);
    }
}
