package com.anthonyfu.repository;

import org.springframework.data.repository.reactive.ReactiveCrudRepository;

import com.anthonyfu.model.entity.Course;

public interface CourseRepository extends ReactiveCrudRepository<Course, Long> {
}
