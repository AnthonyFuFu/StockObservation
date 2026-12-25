package com.anthonyfu.repository;

import org.springframework.data.repository.reactive.ReactiveCrudRepository;

import com.anthonyfu.model.entity.Mentor;

import reactor.core.publisher.Mono;

public interface MentorRepository extends ReactiveCrudRepository<Mentor, Long> {

    Mono<Mentor> findByUserId(Long userId);
}
