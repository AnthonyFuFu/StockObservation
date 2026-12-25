package com.anthonyfu.service;

import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Service;

import com.anthonyfu.model.LiveRoom;
import com.anthonyfu.security.LoginUser;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

/** 誰可以看什麼：直播要訂閱該專家，課程影片要購買；管理員與本人不受限制 */
@Service
@RequiredArgsConstructor
public class AccessService {

    private final DatabaseClient db;

    public Mono<Boolean> canWatchLive(LoginUser user, LiveRoom room) {
        if (user.isAdmin() || user.id().equals(room.ownerId())) return Mono.just(true);
        if (room.mentorId() == null) return Mono.just(false);
        return isSubscribed(user, room.mentorId());
    }

    public Mono<Boolean> isSubscribed(LoginUser user, Long mentorId) {
        return exists("SELECT EXISTS (SELECT 1 FROM subscriptions WHERE user_id = :user AND mentor_id = :target)", user, mentorId);
    }

    /** 已付款，或是課程的授課者本人 */
    public Mono<Boolean> canWatchCourse(LoginUser user, Long courseId) {
        if (user.isAdmin()) return Mono.just(true);
        return exists("""
                SELECT EXISTS (SELECT 1 FROM orders WHERE user_id = :user AND course_id = :target AND status = 'PAID')
                    OR EXISTS (SELECT 1 FROM courses c JOIN mentors m ON m.id = c.mentor_id WHERE c.id = :target AND m.user_id = :user)
                """, user, courseId);
    }

    /**
     * 影片檔案是否可以觀看。沒有放進任何課程的影片、專家介紹影片與試看單元是公開的，
     * 其他只給買過課程的會員與授課者本人。user 為 null 代表沒有登入。
     */
    public Mono<Boolean> canWatchVideo(LoginUser user, String filename) {
        if (user != null && user.isAdmin()) return Mono.just(true);
        return db.sql("""
                SELECT NOT EXISTS (SELECT 1 FROM course_lessons WHERE video_filename = :file)
                    OR EXISTS (SELECT 1 FROM mentors WHERE intro_video = :file AND is_published)
                    OR EXISTS (SELECT 1 FROM course_lessons l JOIN courses c ON c.id = l.course_id
                               WHERE l.video_filename = :file AND l.is_preview AND c.is_published)
                    OR EXISTS (SELECT 1 FROM course_lessons l JOIN orders o ON o.course_id = l.course_id
                               WHERE l.video_filename = :file AND o.user_id = :user AND o.status = 'PAID')
                    OR EXISTS (SELECT 1 FROM course_lessons l JOIN courses c ON c.id = l.course_id JOIN mentors m ON m.id = c.mentor_id
                               WHERE l.video_filename = :file AND m.user_id = :user)
                """)
                .bind("file", filename).bind("user", user == null ? -1L : user.id())
                .map(row -> Boolean.TRUE.equals(row.get(0, Boolean.class))).one();
    }

    private Mono<Boolean> exists(String sql, LoginUser user, Long target) {
        return db.sql(sql).bind("user", user.id()).bind("target", target)
                .map(row -> Boolean.TRUE.equals(row.get(0, Boolean.class))).one();
    }
}
