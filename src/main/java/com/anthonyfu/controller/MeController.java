package com.anthonyfu.controller;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.anthonyfu.model.view.MentorView;
import com.anthonyfu.model.view.OrderView;
import com.anthonyfu.security.LoginUser;
import com.anthonyfu.service.CatalogService;
import com.anthonyfu.service.MembershipService;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

/** 我的訂閱與課程 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/me")
public class MeController {

    private final CatalogService catalogService;
    private final MembershipService membershipService;

    public record Overview(List<MentorView.Card> mentors, List<OrderView> orders) {
    }

    @GetMapping
    public Mono<Overview> overview(@AuthenticationPrincipal LoginUser user) {
        Mono<Set<Long>> ids = membershipService.subscribedMentorIds(user).collect(Collectors.toSet());
        Mono<List<MentorView.Card>> mentors = ids.flatMap(set -> catalogService.publishedMentors()
                .filter(m -> set.contains(m.id())).map(m -> m.toCard(null, true)).collectList());
        return Mono.zip(mentors, membershipService.ordersOf(user).collectList(), Overview::new);
    }
}
