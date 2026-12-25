package com.anthonyfu.model.view;

import java.util.List;

/** 課程資料與統計；前台、後台共用 */
public record CourseView(Long id, Long mentorId, String mentorName, String title, String summary, String description,
        String level, int price, boolean isPublished, long lessons, long students) {

    /** videoUrl 只有在可以觀看時才有值 */
    public record Lesson(Long id, String title, boolean preview, String videoUrl) {
    }

    /** status：目前登入者的訂單狀態，沒有訂單時為 null */
    public record Detail(CourseView course, List<Lesson> lessons, String status) {
    }
}
