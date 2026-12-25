package com.anthonyfu.model.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import lombok.Data;
import lombok.EqualsAndHashCode;

/** 付費課程 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("courses")
public class Course extends Auditable {

    @Id
    private Long id;
    private Long mentorId;
    private String title;
    private String summary;
    private String description;
    private String level;
    private Integer price;          // 新台幣
    private Boolean isPublished;
}
