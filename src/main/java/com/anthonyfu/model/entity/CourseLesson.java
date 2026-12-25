package com.anthonyfu.model.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import lombok.Data;

/** 課程單元 */
@Data
@Table("course_lessons")
public class CourseLesson {

    @Id
    private Long id;
    private Long courseId;
    private String title;
    private String videoFilename;
    private Boolean isPreview;      // 未購買也能試看
    private Integer sortOrder;
}
