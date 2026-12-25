package com.anthonyfu.repository;

import java.util.Collection;

import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;

import com.anthonyfu.model.entity.User;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface UserRepository extends ReactiveCrudRepository<User, Long> {

    Mono<User> findByUsername(String username);

    Mono<Boolean> existsByUsername(String username);

    Mono<Boolean> existsByEmailIgnoreCase(String email);

    Mono<Boolean> existsByRole(String role);

    Flux<User> findByRoleInOrderByUsername(Collection<String> roles);

    @Query("SELECT * FROM users WHERE username ILIKE '%' || :keyword || '%' OR email ILIKE '%' || :keyword || '%' OR display_name ILIKE '%' || :keyword || '%' ORDER BY id DESC LIMIT :limit")
    Flux<User> search(String keyword, int limit);

    @Modifying
    @Query("UPDATE users SET last_login = CURRENT_TIMESTAMP WHERE id = :id")
    Mono<Integer> touchLastLogin(Long id);
}
