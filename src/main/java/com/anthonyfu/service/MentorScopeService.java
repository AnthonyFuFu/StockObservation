package com.anthonyfu.service;

import java.util.function.Predicate;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.anthonyfu.model.entity.Mentor;
import com.anthonyfu.repository.MentorRepository;
import com.anthonyfu.security.LoginUser;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

/** 後台的資料範圍：管理員可以管理所有專家的內容，專家只能管理自己的 */
@Service
@RequiredArgsConstructor
public class MentorScopeService {

    private final MentorRepository mentorRepository;

    /** 登入者連結的專家；沒有連結時為空 */
    public Mono<Mentor> ownMentor(LoginUser user) {
        return mentorRepository.findByUserId(user.id());
    }

    /** 用來篩選清單：傳入專家 ID，回傳能不能管理；沒有歸屬的資料（null）只有管理員可以管理 */
    public Mono<Predicate<Long>> manageable(LoginUser user) {
        if (user.isAdmin()) return Mono.just(id -> true);
        return ownMentor(user).<Predicate<Long>>map(own -> id -> own.getId().equals(id)).defaultIfEmpty(id -> false);
    }

    /** 可以管理時繼續，否則回報 403 */
    public Mono<Void> require(LoginUser user, Long mentorId) {
        return manageable(user).flatMap(allowed -> allowed.test(mentorId) ? Mono.empty()
                : Mono.error(new ResponseStatusException(HttpStatus.FORBIDDEN, "只能管理自己的內容")));
    }
}
