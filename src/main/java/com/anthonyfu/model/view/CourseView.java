package com.anthonyfu.model.view;

import java.util.List;

import com.anthonyfu.model.OrderStatus;

/** 課程資料與統計；前台、後台共用。rating 是平均分數，還沒有評價時為 null */
public record CourseView(Long id, Long mentorId, String mentorName, String title, String summary, String description,
        String level, int price, boolean isPublished, long lessons, long students,
        Double rating, long reviews) {

    /** videoUrl 只有在可以觀看時才有值 */
    public record Lesson(Long id, String title, boolean preview, String videoUrl, boolean completed) {
    }

    /** status：目前登入者的訂單狀態，沒有訂單時為 null */
    public record Detail(CourseView course, List<Lesson> lessons, OrderStatus status) {
    }
}
