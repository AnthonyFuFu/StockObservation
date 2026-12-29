package com.anthonyfu.service;

import java.util.NoSuchElementException;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.anthonyfu.model.view.ProgressView;
import com.anthonyfu.model.view.ReviewView;
import com.anthonyfu.security.LoginUser;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** 學員的課程進度與評價 */
@Service
@RequiredArgsConstructor
public class LearningService {

    private static final int MAX_COMMENT = 500;

    private final DatabaseClient db;
    private final AccessService accessService;

    // ── 進度 ──

    /** 這門課已經看完的單元 */
    public Mono<Set<Long>> completedLessons(LoginUser user, Long courseId) {
        return db.sql("SELECT p.lesson_id FROM lesson_progress p JOIN course_lessons l ON l.id = p.lesson_id WHERE p.user_id = :user AND l.course_id = :course")
                .bind("user", user.id()).bind("course", courseId).map(row -> row.get(0, Long.class)).all().collect(Collectors.toSet());
    }

    /** 已開通課程的進度 */
    public Flux<ProgressView> progressOf(LoginUser user) {
        return db.sql("""
                SELECT o.course_id, COUNT(p.lesson_id) AS completed, COUNT(l.id) AS lessons
                FROM orders o JOIN course_lessons l ON l.course_id = o.course_id
                     LEFT JOIN lesson_progress p ON p.lesson_id = l.id AND p.user_id = o.user_id
                WHERE o.user_id = :user AND o.status = 'PAID' GROUP BY o.course_id
                """).bind("user", user.id()).mapProperties(ProgressView.class).all();
    }

    public Mono<Void> complete(LoginUser user, Long courseId, Long lessonId) {
        return accessService.canWatchCourse(user, courseId)
                .filter(allowed -> allowed)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.FORBIDDEN, "課程開通後才能記錄進度")))
                .flatMap(allowed -> db.sql("""
                        INSERT INTO lesson_progress (user_id, lesson_id)
                        SELECT :user, id FROM course_lessons WHERE id = :lesson AND course_id = :course
                        ON CONFLICT (user_id, lesson_id) DO UPDATE SET completed_at = lesson_progress.completed_at
                        """).bind("user", user.id()).bind("lesson", lessonId).bind("course", courseId).fetch().rowsUpdated())
                .filter(rows -> rows > 0)
                .switchIfEmpty(Mono.error(new NoSuchElementException("找不到這個單元")))
                .then();
    }

    public Mono<Void> reopen(LoginUser user, Long lessonId) {
        return db.sql("DELETE FROM lesson_progress WHERE user_id = :user AND lesson_id = :lesson")
                .bind("user", user.id()).bind("lesson", lessonId).then();
    }

    // ── 評價 ──

    /** user 為 null 代表沒有登入 */
    public Flux<ReviewView> reviewsOf(Long courseId, LoginUser user) {
        return db.sql("""
                SELECT r.id, COALESCE(u.display_name, u.username) AS author, r.rating, r.comment, r.updated_at, r.user_id = :user AS mine
                FROM course_reviews r JOIN users u ON u.id = r.user_id
                WHERE r.course_id = :course ORDER BY mine DESC, r.updated_at DESC LIMIT 100
                """).bind("course", courseId).bind("user", user == null ? -1L : user.id()).mapProperties(ReviewView.class).all();
    }

    /** 新增或修改自己的評價，只有付款開通的學員可以評價（講師與管理員不行） */
    public Mono<Void> review(LoginUser user, Long courseId, int rating, String comment) {
        String text = comment == null ? "" : comment.trim();
        if (rating < 1 || rating > 5) return Mono.error(new IllegalArgumentException("請選擇 1 到 5 分"));
        if (text.length() > MAX_COMMENT) return Mono.error(new IllegalArgumentException("評價最多 " + MAX_COMMENT + " 個字"));
        return db.sql("""
                INSERT INTO course_reviews (user_id, course_id, rating, comment)
                SELECT user_id, course_id, :rating, :comment FROM orders WHERE user_id = :user AND course_id = :course AND status = 'PAID'
                ON CONFLICT (user_id, course_id) DO UPDATE SET rating = EXCLUDED.rating, comment = EXCLUDED.comment, updated_at = CURRENT_TIMESTAMP
                """).bind("rating", rating).bind("comment", text).bind("user", user.id()).bind("course", courseId).fetch().rowsUpdated()
                .filter(rows -> rows > 0)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.FORBIDDEN, "課程開通後才能評價")))
                .then();
    }

    public Mono<Void> deleteOwnReview(LoginUser user, Long courseId) {
        return db.sql("DELETE FROM course_reviews WHERE user_id = :user AND course_id = :course")
                .bind("user", user.id()).bind("course", courseId).then();
    }

    /** 後台移除不適當的評價 */
    public Mono<Void> deleteReview(Long courseId, Long reviewId) {
        return db.sql("DELETE FROM course_reviews WHERE id = :id AND course_id = :course").bind("id", reviewId).bind("course", courseId).then();
    }
}
