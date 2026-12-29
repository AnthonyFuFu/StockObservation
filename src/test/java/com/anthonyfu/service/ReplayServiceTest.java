package com.anthonyfu.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.r2dbc.test.autoconfigure.DataR2dbcTest;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.context.annotation.Import;
import org.springframework.r2dbc.core.DatabaseClient;

import com.anthonyfu.model.LiveRoom;
import com.anthonyfu.model.view.ReplayView;
import com.anthonyfu.model.view.ScheduleView;
import com.anthonyfu.repository.VideoRepository;
import com.anthonyfu.security.LoginUser;
import com.anthonyfu.support.DatabaseFixture;
import com.anthonyfu.support.StubWebClient;
import com.anthonyfu.support.TestUsers;

import reactor.test.StepVerifier;

@DataR2dbcTest
@Import({ AccessService.class, CatalogService.class, MembershipService.class, ScheduleService.class })
@DisplayName("ReplayService、ScheduleService：直播回放與預告")
class ReplayServiceTest {

    @Autowired
    private DatabaseClient db;
    @Autowired
    private VideoRepository videoRepository;
    @Autowired
    private AccessService accessService;
    @Autowired
    private MembershipService membershipService;
    @Autowired
    private ScheduleService scheduleService;
    @TempDir
    private Path uploads;

    private DatabaseFixture fixture;
    private LoginUser teacher;
    private LoginUser member;
    private Long mentorId;

    @BeforeEach
    void setUp() {
        fixture = new DatabaseFixture(db);
        fixture.clean();
        teacher = fixture.user("test_teacher", "MENTOR");
        member = fixture.user("test_member", "MEMBER");
        mentorId = fixture.mentor("test_mentor", teacher, true);
    }

    @AfterEach
    void tearDown() {
        fixture.clean();
    }

    private ReplayService service(StubWebClient web) {
        var storage = new VideoStorageService(new PathMatchingResourcePatternResolver(), uploads.toString());
        return new ReplayService(web.client, db, videoRepository, storage, new VideoUploadService(videoRepository, storage, null), "http://playback", Duration.ofMillis(1));
    }

    private static String recordings(String... rows) {
        return "[" + String.join(",", rows) + "]";
    }

    private static String recording(OffsetDateTime start, double seconds) {
        return "{\"start\":\"" + start + "\",\"duration\":" + seconds + "}";
    }

    @Test
    @DisplayName("取回這一場的錄影：太短與更早的片段不保留，錄影還沒寫完時會重試")
    void save_storesRecordings() throws Exception {
        OffsetDateTime now = OffsetDateTime.now();
        AtomicInteger lists = new AtomicInteger();
        var web = new StubWebClient(request -> request.url().getPath().equals("/get") ? StubWebClient.json("mp4 content")
                : lists.getAndIncrement() == 0 ? StubWebClient.error()
                : StubWebClient.json(recordings(recording(now.minusHours(3), 600), recording(now, 120.4), recording(now.plusMinutes(3), 2), recording(now.plusMinutes(4), 60))));
        ReplayService service = service(web);

        StepVerifier.create(service.save(LiveRoom.create("test-1", "test_盤後", "老師", teacher.id(), mentorId, true))).expectNext(2L).verifyComplete();

        List<ReplayView> replays = service.all().filter(r -> r.mentorId().equals(mentorId)).collectList().block();
        assertThat(replays).extracting(ReplayView::title).containsExactlyInAnyOrder("test_盤後", "test_盤後（2）");
        assertThat(replays).extracting(ReplayView::durationSeconds).containsExactlyInAnyOrder(120, 60);
        try (var files = Files.list(uploads)) {
            assertThat(files.map(f -> f.getFileName().toString())).hasSize(2).allMatch(f -> f.endsWith(".mp4"));
        }
        assertThat(service.published().filter(r -> r.mentorId().equals(mentorId)).collectList().block()).hasSize(2).allMatch(r -> r.videoUrl() == null);

        service.delete(replays.getFirst()).block();
        assertThat(service.all().filter(r -> r.mentorId().equals(mentorId)).count().block()).isEqualTo(1);
    }

    @Test
    @DisplayName("訂閱者、專家本人與管理員可以看回放；不公開時訂閱者看不到")
    void replay_access() {
        ReplayService service = service(new StubWebClient(request -> StubWebClient.error()));
        Long id = fixture.replay("test_replay", "test_replay.mp4", mentorId, true);
        assertAccess(null, false);
        assertAccess(member, false);
        membershipService.subscribe(member, mentorId).block();
        assertAccess(member, true);
        assertAccess(teacher, true);
        assertAccess(TestUsers.ADMIN, true);

        service.update(id, "test_改名", false).block();
        assertThat(service.find(id).block().title()).isEqualTo("test_改名");
        StepVerifier.create(service.findPublished(id)).verifyComplete();
        StepVerifier.create(accessService.canWatchVideo(member, "test_replay.mp4")).expectNext(false).verifyComplete();
    }

    private void assertAccess(LoginUser user, boolean allowed) {
        StepVerifier.create(accessService.canWatchReplay(user, mentorId)).expectNext(allowed).verifyComplete();
        StepVerifier.create(accessService.canWatchVideo(user, "test_replay.mp4")).expectNext(allowed).verifyComplete();
    }

    @Test
    @DisplayName("預告以台北時間儲存；過了一小時就不顯示在前台")
    void schedules_upcomingOnly() {
        LocalDateTime tomorrow = LocalDateTime.now().plusDays(1).withNano(0);
        LocalDateTime yesterday = tomorrow.minusDays(2);
        scheduleService.create(mentorId, new ScheduleService.Draft("test_明天", "說明", tomorrow)).block();
        scheduleService.create(mentorId, new ScheduleService.Draft("test_昨天", "", yesterday)).block();

        ScheduleView schedule = scheduleService.upcoming().filter(s -> s.mentorId().equals(mentorId)).single().block();
        assertThat(schedule.title()).isEqualTo("test_明天");
        assertThat(schedule.localStart()).isEqualTo(tomorrow);
        assertThat(scheduleService.recent().filter(s -> s.mentorId().equals(mentorId)).count().block()).isEqualTo(2);

        scheduleService.update(schedule.id(), new ScheduleService.Draft("test_改期", "", yesterday)).block();
        assertThat(scheduleService.find(schedule.id()).block().isPast()).isTrue();
        scheduleService.delete(schedule.id()).block();
        StepVerifier.create(scheduleService.find(schedule.id())).verifyComplete();
    }
}
