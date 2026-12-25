package com.anthonyfu.model.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import lombok.Data;
import lombok.EqualsAndHashCode;

/** 專家（授課者） */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("mentors")
public class Mentor extends Auditable {

    @Id
    private Long id;
    private Long userId;            // 登入帳號；連結後才能開直播
    private String name;
    private String headline;        // 一句話介紹
    private String bio;
    private String specialties;     // 以「、」分隔
    private String credentials;     // 每行一項：年份｜內容
    private Integer years;
    private String introVideo;      // videos.filename
    private Boolean isPublished;
    private Integer sortOrder;
}
