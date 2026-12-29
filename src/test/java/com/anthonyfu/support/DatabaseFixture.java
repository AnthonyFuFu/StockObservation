package com.anthonyfu.support;

import org.springframework.r2dbc.core.DatabaseClient;

import com.anthonyfu.security.LoginUser;

/** 在測試資料庫準備資料；名稱都以 test_ 開頭，測試結束後用 clean 清除，不影響原有的示範資料 */
public class DatabaseFixture {

    private final DatabaseClient db;

    public DatabaseFixture(DatabaseClient db) {
        this.db = db;
    }

    public void clean() {
        run("DELETE FROM orders WHERE user_id IN (SELECT id FROM users WHERE username LIKE 'test\\_%')");
        run("DELETE FROM courses WHERE title LIKE 'test\\_%'");
        run("DELETE FROM live_replays WHERE title LIKE 'test\\_%'");
        run("UPDATE videos SET mentor_id = NULL WHERE mentor_id IN (SELECT id FROM mentors WHERE name LIKE 'test\\_%')");
        run("DELETE FROM mentors WHERE name LIKE 'test\\_%'");
        run("DELETE FROM users WHERE username LIKE 'test\\_%'");
        run("DELETE FROM videos WHERE filename LIKE 'test\\_%' OR filename LIKE '%\\_replay-test-%'");
    }

    public LoginUser user(String name, String role) {
        Long id = insert("INSERT INTO users (username, email, password_hash, display_name, role, is_active) VALUES ('" + name + "', '" + name
                + "@example.com', 'hash', '" + name + "', '" + role + "', TRUE) RETURNING id");
        return new LoginUser(id, name, "hash", name, role, true);
    }

    /** owner 為 null 代表還沒有連結登入帳號 */
    public Long mentor(String name, LoginUser owner, boolean published) {
        return insert("INSERT INTO mentors (user_id, name, headline, is_published) VALUES (" + (owner == null ? "NULL" : owner.id()) + ", '" + name
                + "', '介紹', " + published + ") RETURNING id");
    }

    public Long course(String title, Long mentorId, int price, boolean published) {
        return insert("INSERT INTO courses (mentor_id, title, summary, price, is_published) VALUES (" + mentorId + ", '" + title + "', '說明', " + price
                + ", " + published + ") RETURNING id");
    }

    public Long lesson(Long courseId, String video, boolean preview) {
        run("INSERT INTO videos (filename, title) VALUES ('" + video + "', '影片') ON CONFLICT DO NOTHING");
        return insert("INSERT INTO course_lessons (course_id, title, video_filename, is_preview) VALUES (" + courseId + ", '單元', '" + video + "', " + preview + ") RETURNING id");
    }

    public void video(String filename, Long mentorId) {
        run("INSERT INTO videos (filename, title, mentor_id) VALUES ('" + filename + "', '影片', " + mentorId + ")");
    }

    public Long replay(String title, String filename, Long mentorId, boolean published) {
        video(filename, mentorId);
        return insert("INSERT INTO live_replays (mentor_id, title, filename, started_at, duration_seconds, is_published) VALUES (" + mentorId + ", '" + title
                + "', '" + filename + "', CURRENT_TIMESTAMP, 90, " + published + ") RETURNING id");
    }

    public void paidOrder(LoginUser user, Long courseId) {
        run("INSERT INTO orders (user_id, course_id, price, status) VALUES (" + user.id() + ", " + courseId + ", 100, 'PAID')");
    }

    private void run(String sql) {
        db.sql(sql).then().block();
    }

    private Long insert(String sql) {
        return db.sql(sql).map(row -> row.get(0, Long.class)).one().block();
    }
}
