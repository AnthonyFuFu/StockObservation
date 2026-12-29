package com.anthonyfu.model.view;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

import com.anthonyfu.model.AlertDirection;

/** 到價提醒；triggeredAt 為 null 代表還沒有達到 */
public record AlertView(Long id, String symbol, String name, AlertDirection direction, BigDecimal price,
        OffsetDateTime triggeredAt, BigDecimal triggeredPrice, boolean isRead) {
}
