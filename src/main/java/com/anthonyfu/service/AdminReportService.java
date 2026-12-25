package com.anthonyfu.service;

import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** 後台總覽的統計 */
@Service
@RequiredArgsConstructor
public class AdminReportService {

    private final DatabaseClient db;

    public record Summary(long members, long newMembers, long subscriptions, long pendingOrders, long paidOrders, long revenue) {
    }

    public record Rank(Long id, String name, long subscribers, long students, long revenue) {
    }

    public Mono<Summary> summary() {
        return db.sql("""
                SELECT (SELECT COUNT(*) FROM users WHERE role <> 'ADMIN') AS members,
                       (SELECT COUNT(*) FROM users WHERE role <> 'ADMIN' AND created_at > CURRENT_TIMESTAMP - INTERVAL '30 days') AS new_members,
                       (SELECT COUNT(*) FROM subscriptions) AS subscriptions,
                       (SELECT COUNT(*) FROM orders WHERE status = 'PENDING') AS pending_orders,
                       (SELECT COUNT(*) FROM orders WHERE status = 'PAID') AS paid_orders,
                       (SELECT COALESCE(SUM(price), 0) FROM orders WHERE status = 'PAID') AS revenue
                """).mapProperties(Summary.class).one();
    }

    /** 專家依訂閱數排序 */
    public Flux<Rank> mentorRanking(int limit) {
        return db.sql("""
                SELECT m.id, m.name, (SELECT COUNT(*) FROM subscriptions s WHERE s.mentor_id = m.id) AS subscribers,
                       COUNT(o.id) AS students, COALESCE(SUM(o.price), 0) AS revenue
                FROM mentors m LEFT JOIN courses c ON c.mentor_id = m.id
                     LEFT JOIN orders o ON o.course_id = c.id AND o.status = 'PAID'
                GROUP BY m.id ORDER BY subscribers DESC, revenue DESC, m.id LIMIT :limit
                """).bind("limit", limit).mapProperties(Rank.class).all();
    }
}
