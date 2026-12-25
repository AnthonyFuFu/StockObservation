package com.anthonyfu.repository;

import org.springframework.data.repository.reactive.ReactiveCrudRepository;

import com.anthonyfu.model.entity.CourseLesson;

import reactor.core.publisher.Flux;

public interface CourseLessonRepository extends ReactiveCrudRepository<CourseLesson, Long> {

    Flux<CourseLesson> findByCourseIdOrderBySortOrderAscIdAsc(Long courseId);
}
