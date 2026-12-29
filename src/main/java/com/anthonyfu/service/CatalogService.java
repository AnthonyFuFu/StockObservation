package com.anthonyfu.service;

import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Service;

import com.anthonyfu.model.view.CourseView;
import com.anthonyfu.model.view.MentorView;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** 專家與課程的查詢（含統計）；前台只看得到已上架的資料 */
@Service
@RequiredArgsConstructor
public class CatalogService {

    private static final String MENTORS = """
            SELECT m.id, m.user_id, m.name, m.headline, m.bio, m.specialties, m.credentials, m.years, m.intro_video, m.is_published,
                   (SELECT COUNT(*) FROM courses c WHERE c.mentor_id = m.id AND c.is_published) AS courses,
                   (SELECT COUNT(*) FROM subscriptions s WHERE s.mentor_id = m.id) AS subscribers
            FROM mentors m
            """;

    private static final String COURSES = """
            SELECT c.id, c.mentor_id, m.name AS mentor_name, c.title, c.summary, c.description, c.level, c.price, c.is_published,
                   (SELECT COUNT(*) FROM course_lessons l WHERE l.course_id = c.id) AS lessons,
                   (SELECT COUNT(*) FROM orders o WHERE o.course_id = c.id AND o.status = 'PAID') AS students,
                   (SELECT ROUND(AVG(r.rating), 1)::float8 FROM course_reviews r WHERE r.course_id = c.id) AS rating,
                   (SELECT COUNT(*) FROM course_reviews r WHERE r.course_id = c.id) AS reviews
            FROM courses c JOIN mentors m ON m.id = c.mentor_id
            """;

    private final DatabaseClient db;

    public Flux<MentorView> allMentors() {
        return db.sql(MENTORS + "ORDER BY m.sort_order, m.id").mapProperties(MentorView.class).all();
    }

    public Flux<MentorView> publishedMentors() {
        return db.sql(MENTORS + "WHERE m.is_published ORDER BY m.sort_order, m.id").mapProperties(MentorView.class).all();
    }

    public Mono<MentorView> publishedMentor(Long id) {
        return db.sql(MENTORS + "WHERE m.is_published AND m.id = :id").bind("id", id).mapProperties(MentorView.class).one();
    }

    public Flux<CourseView> allCourses() {
        return db.sql(COURSES + "ORDER BY c.id DESC").mapProperties(CourseView.class).all();
    }

    public Flux<CourseView> publishedCourses() {
        return db.sql(COURSES + "WHERE c.is_published AND m.is_published ORDER BY c.id DESC").mapProperties(CourseView.class).all();
    }

    public Mono<CourseView> publishedCourse(Long id) {
        return db.sql(COURSES + "WHERE c.is_published AND m.is_published AND c.id = :id").bind("id", id)
                .mapProperties(CourseView.class).one();
    }
}
