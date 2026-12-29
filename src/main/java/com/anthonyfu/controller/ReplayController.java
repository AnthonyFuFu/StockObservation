package com.anthonyfu.controller;

import java.util.NoSuchElementException;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.anthonyfu.model.view.ReplayView;
import com.anthonyfu.security.LoginUser;
import com.anthonyfu.service.AccessService;
import com.anthonyfu.service.ReplayService;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** 直播回放；標題公開，影片限訂閱者 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/replays")
public class ReplayController {

    private final ReplayService replayService;
    private final AccessService accessService;

    @GetMapping
    public Flux<ReplayView> list(@RequestParam(required = false) Long mentorId) {
        return replayService.published().filter(r -> mentorId == null || mentorId.equals(r.mentorId()));
    }

    /** 沒有觀看權限時不附上影片網址 */
    @GetMapping("/{id}")
    public Mono<ReplayView> detail(@PathVariable Long id, @AuthenticationPrincipal LoginUser user) {
        return replayService.findPublished(id)
                .switchIfEmpty(Mono.error(new NoSuchElementException("找不到這部回放")))
                .flatMap(replay -> accessService.canWatchReplay(user, replay.mentorId()).map(allowed -> allowed ? replay : replay.withoutVideo()));
    }
}
