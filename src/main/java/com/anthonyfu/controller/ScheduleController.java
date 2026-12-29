package com.anthonyfu.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.anthonyfu.model.view.ScheduleView;
import com.anthonyfu.service.ScheduleService;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Flux;

/** 直播預告 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/schedules")
public class ScheduleController {

    private final ScheduleService scheduleService;

    /** 還沒開始的預告，依時間排序；可以只看一位專家 */
    @GetMapping
    public Flux<ScheduleView> upcoming(@RequestParam(required = false) Long mentorId) {
        return scheduleService.upcoming().filter(s -> mentorId == null || mentorId.equals(s.mentorId()));
    }
}
