package com.anthonyfu.service;

import static com.anthonyfu.common.TaiwanMarketFormat.TAIPEI;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;

import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Service;

import com.anthonyfu.model.view.ScheduleView;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** 直播預告 */
@Service
@RequiredArgsConstructor
public class ScheduleService {

    private static final String SCHEDULES = """
            SELECT s.id, s.mentor_id, m.name AS mentor_name, s.title, s.description, s.starts_at
            FROM live_schedules s JOIN mentors m ON m.id = s.mentor_id
            """;

    private final DatabaseClient db;

    /** startsAt 是台北時間 */
    public record Draft(String title, String description, LocalDateTime startsAt) {
        OffsetDateTime start() {
            return startsAt.atZone(TAIPEI).toOffsetDateTime();
        }
    }

    /** 前台的預告；專家可能晚開播，超過時間一小時後才移除 */
    public Flux<ScheduleView> upcoming() {
        return db.sql(SCHEDULES + "WHERE m.is_published AND s.starts_at > CURRENT_TIMESTAMP - INTERVAL '1 hour' ORDER BY s.starts_at LIMIT 50")
                .mapProperties(ScheduleView.class).all();
    }

    /** 後台列表，保留最近 30 天的紀錄 */
    public Flux<ScheduleView> recent() {
        return db.sql(SCHEDULES + "WHERE s.starts_at > CURRENT_TIMESTAMP - INTERVAL '30 days' ORDER BY s.starts_at DESC")
                .mapProperties(ScheduleView.class).all();
    }

    public Mono<ScheduleView> find(Long id) {
        return db.sql(SCHEDULES + "WHERE s.id = :id").bind("id", id).mapProperties(ScheduleView.class).one();
    }

    public Mono<Void> create(Long mentorId, Draft draft) {
        return db.sql("INSERT INTO live_schedules (mentor_id, title, description, starts_at) VALUES (:mentor, :title, :description, :start)")
                .bind("mentor", mentorId).bind("title", draft.title()).bind("description", draft.description()).bind("start", draft.start()).then();
    }

    public Mono<Void> update(Long id, Draft draft) {
        return db.sql("UPDATE live_schedules SET title = :title, description = :description, starts_at = :start WHERE id = :id")
                .bind("id", id).bind("title", draft.title()).bind("description", draft.description()).bind("start", draft.start()).then();
    }

    public Mono<Void> delete(Long id) {
        return db.sql("DELETE FROM live_schedules WHERE id = :id").bind("id", id).then();
    }
}
