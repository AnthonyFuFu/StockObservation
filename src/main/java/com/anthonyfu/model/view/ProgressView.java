package com.anthonyfu.model.view;

/** 會員在一門課程的進度 */
public record ProgressView(Long courseId, long completed, long lessons) {
}
