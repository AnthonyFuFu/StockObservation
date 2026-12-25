package com.anthonyfu.controller;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.anthonyfu.model.view.CourseView;
import com.anthonyfu.model.view.MentorView;
import com.anthonyfu.security.LoginUser;
import com.anthonyfu.service.CatalogService;
import com.anthonyfu.service.LiveRoomService;
import com.anthonyfu.service.MembershipService;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** 專家介紹與訂閱 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/mentors")
public class MentorController {

    private final CatalogService catalogService;
    private final MembershipService membershipService;
    private final LiveRoomService liveRoomService;

    public record Detail(MentorView.Card mentor, List<CourseView> courses) {
    }

    @GetMapping
    public Flux<MentorView.Card> list(@AuthenticationPrincipal LoginUser user) {
        return Mono.zip(subscribed(user), liveRooms())
                .flatMapMany(t -> catalogService.publishedMentors()
                        .map(m -> m.toCard(t.getT2().get(m.id()), t.getT1().contains(m.id()))));
    }

    @GetMapping("/{id}")
    public Mono<Detail> detail(@PathVariable Long id, @AuthenticationPrincipal LoginUser user) {
        return catalogService.publishedMentor(id)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "找不到這位專家")))
                .zipWith(Mono.zip(subscribed(user), liveRooms(),
                        catalogService.publishedCourses().filter(c -> c.mentorId().equals(id)).collectList()))
                .map(t -> new Detail(t.getT1().toCard(t.getT2().getT2().get(id), t.getT2().getT1().contains(id)), t.getT2().getT3()));
    }

    @PostMapping("/{id}/subscription")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> subscribe(@PathVariable Long id, @AuthenticationPrincipal LoginUser user) {
        return membershipService.subscribe(user, id);
    }

    @DeleteMapping("/{id}/subscription")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> unsubscribe(@PathVariable Long id, @AuthenticationPrincipal LoginUser user) {
        return membershipService.unsubscribe(user, id);
    }

    private Mono<Set<Long>> subscribed(LoginUser user) {
        return user == null ? Mono.just(Set.of()) : membershipService.subscribedMentorIds(user).collect(Collectors.toSet());
    }

    /** 專家 ID → 直播中的房間 */
    private Mono<Map<Long, String>> liveRooms() {
        return liveRoomService.getLiveRooms().filter(room -> room.mentorId() != null)
                .collect(HashMap::new, (map, room) -> map.put(room.mentorId(), room.roomId()));
    }
}
