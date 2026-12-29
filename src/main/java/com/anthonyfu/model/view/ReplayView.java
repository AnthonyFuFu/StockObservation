package com.anthonyfu.model.view;

import static com.anthonyfu.common.TaiwanMarketFormat.TAIPEI;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;

/** 直播回放；videoUrl 只有在可以觀看時才有值 */
public record ReplayView(Long id, Long mentorId, String mentorName, String title, OffsetDateTime startedAt, int durationSeconds,
        boolean isPublished, String videoUrl) {

    public ReplayView withoutVideo() {
        return new ReplayView(id, mentorId, mentorName, title, startedAt, durationSeconds, isPublished, null);
    }

    /** 後台列表使用的台北時間 */
    public LocalDateTime localStart() {
        return startedAt.atZoneSameInstant(TAIPEI).toLocalDateTime();
    }

    public long minutes() {
        return Math.max(1, Math.round(durationSeconds / 60.0));
    }
}
