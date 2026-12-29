package com.anthonyfu.service;

import io.r2dbc.spi.Readable;
import java.util.NoSuchElementException;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Service;

import com.anthonyfu.model.OrderStatus;
import com.anthonyfu.model.view.OrderView;
import com.anthonyfu.security.LoginUser;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** 訂閱與課程訂單。還沒有串接金流，訂單由後台確認收款後開通 */
@Service
@RequiredArgsConstructor
public class MembershipService {

    private static final String ORDERS = """
            SELECT o.id, o.user_id, u.username, u.display_name, o.course_id, c.title AS course_title, m.name AS mentor_name,
                   o.price, o.status, o.created_at, o.handled_at, a.username AS handled_by
            FROM orders o JOIN users u ON u.id = o.user_id JOIN courses c ON c.id = o.course_id
                 JOIN mentors m ON m.id = c.mentor_id LEFT JOIN users a ON a.id = o.handled_by
            """;

    private final DatabaseClient db;
    private final CatalogService catalogService;

    public Mono<Void> subscribe(LoginUser user, Long mentorId) {
        return catalogService.publishedMentor(mentorId)
                .switchIfEmpty(Mono.error(new NoSuchElementException("找不到這位專家")))
                .flatMap(m -> db.sql("INSERT INTO subscriptions (user_id, mentor_id) VALUES (:user, :mentor) ON CONFLICT DO NOTHING")
                        .bind("user", user.id()).bind("mentor", mentorId).then());
    }

    public Mono<Void> unsubscribe(LoginUser user, Long mentorId) {
        return db.sql("DELETE FROM subscriptions WHERE user_id = :user AND mentor_id = :mentor")
                .bind("user", user.id()).bind("mentor", mentorId).then();
    }

    public Flux<Long> subscribedMentorIds(LoginUser user) {
        return db.sql("SELECT mentor_id FROM subscriptions WHERE user_id = :user").bind("user", user.id())
                .map(row -> row.get(0, Long.class)).all();
    }

    /** 下單並回傳訂單狀態；免費課程直接開通，已經有訂單時回傳原本的狀態 */
    public Mono<OrderStatus> order(LoginUser user, Long courseId) {
        return catalogService.publishedCourse(courseId)
                .switchIfEmpty(Mono.error(new NoSuchElementException("找不到這門課程")))
                .flatMap(course -> db.sql("INSERT INTO orders (user_id, course_id, price, status) VALUES (:user, :course, :price, :status) RETURNING status")
                        .bind("user", user.id()).bind("course", courseId).bind("price", course.price())
                        .bind("status", (course.price() == 0 ? OrderStatus.PAID : OrderStatus.PENDING).name())
                        .map(MembershipService::toStatus).one())
                .onErrorResume(DuplicateKeyException.class, e -> orderStatus(user, courseId));
    }

    /** 有效訂單的狀態；沒有訂單或已取消時為空 */
    public Mono<OrderStatus> orderStatus(LoginUser user, Long courseId) {
        return db.sql("SELECT status FROM orders WHERE user_id = :user AND course_id = :course AND status <> 'CANCELLED'")
                .bind("user", user.id()).bind("course", courseId).map(MembershipService::toStatus).one();
    }

    public Flux<OrderView> ordersOf(LoginUser user) {
        return db.sql(ORDERS + "WHERE o.user_id = :user ORDER BY o.id DESC").bind("user", user.id())
                .mapProperties(OrderView.class).all();
    }

    /** status 為 null 時列出全部 */
    public Flux<OrderView> orders(OrderStatus status, int limit) {
        return db.sql(ORDERS + "WHERE :status = '' OR o.status = :status ORDER BY o.id DESC LIMIT :limit")
                .bind("status", status == null ? "" : status.name()).bind("limit", limit).mapProperties(OrderView.class).all();
    }

    /** 確認收款或取消，只能處理還在等待付款的訂單；回傳是否有處理到 */
    public Mono<Boolean> handle(Long orderId, boolean paid, LoginUser admin) {
        return db.sql("UPDATE orders SET status = :status, handled_at = CURRENT_TIMESTAMP, handled_by = :admin WHERE id = :id AND status = 'PENDING'")
                .bind("status", (paid ? OrderStatus.PAID : OrderStatus.CANCELLED).name()).bind("admin", admin.id()).bind("id", orderId)
                .fetch().rowsUpdated().map(rows -> rows > 0);
    }

    private static OrderStatus toStatus(Readable row) {
        return OrderStatus.valueOf(row.get(0, String.class));
    }
}
