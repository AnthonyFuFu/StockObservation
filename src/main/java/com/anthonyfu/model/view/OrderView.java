package com.anthonyfu.model.view;

import java.time.LocalDateTime;

/** 訂單，附上會員與課程名稱 */
public record OrderView(Long id, Long userId, String username, String displayName, Long courseId, String courseTitle,
        String mentorName, int price, String status, LocalDateTime createdAt, LocalDateTime handledAt, String handledBy) {
}
