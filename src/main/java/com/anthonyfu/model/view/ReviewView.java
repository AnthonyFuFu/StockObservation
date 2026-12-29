package com.anthonyfu.model.view;

import java.time.OffsetDateTime;

/** 課程評價；mine 代表是目前登入者寫的 */
public record ReviewView(Long id, String author, int rating, String comment, OffsetDateTime updatedAt, boolean mine) {
}
