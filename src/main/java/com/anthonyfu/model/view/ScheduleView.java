package com.anthonyfu.model.view;

import static com.anthonyfu.common.TaiwanMarketFormat.TAIPEI;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;

/** 直播預告 */
public record ScheduleView(Long id, Long mentorId, String mentorName, String title, String description, OffsetDateTime startsAt) {

    /** 後台表單與列表使用的台北時間 */
    public LocalDateTime localStart() {
        return startsAt.atZoneSameInstant(TAIPEI).toLocalDateTime();
    }

    public boolean isPast() {
        return startsAt.isBefore(OffsetDateTime.now());
    }
}
