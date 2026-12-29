package com.anthonyfu.model.view;

import java.time.LocalDateTime;

import com.anthonyfu.model.OrderStatus;

/** 訂單，附上會員與課程名稱 */
public record OrderView(Long id, Long userId, String username, String displayName, Long courseId, String courseTitle,
        String mentorName, int price, OrderStatus status, LocalDateTime createdAt, LocalDateTime handledAt, String handledBy) {
}
