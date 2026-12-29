package com.anthonyfu.service;

import static com.anthonyfu.common.TaiwanMarketFormat.TAIPEI;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import com.anthonyfu.model.LiveRoom;
import com.anthonyfu.model.LiveRoomClosed;
import com.anthonyfu.model.entity.Video;
import com.anthonyfu.model.view.ReplayView;
import com.anthonyfu.repository.VideoRepository;

import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

/** 直播回放：直播結束後向 MediaMTX 取回錄影，存成影片並開放給訂閱者 */
@Slf4j
@Service
public class ReplayService {

    /** 太短的片段通常是測試或重新連線，不保留 */
    private static final double MIN_SECONDS = 5;

    private static final String REPLAYS = """
            SELECT r.id, r.mentor_id, m.name AS mentor_name, r.title, r.started_at, r.duration_seconds, r.is_published,
                   '/api/video/local/' || r.filename AS video_url
            FROM live_replays r JOIN mentors m ON m.id = r.mentor_id
            """;

    private final WebClient webClient;
    private final DatabaseClient db;
    private final VideoRepository videoRepository;
    private final VideoStorageService storage;
    private final VideoUploadService uploadService;
    private final String playbackBase;
    private final Duration retryDelay;

    public ReplayService(WebClient webClient, DatabaseClient db, VideoRepository videoRepository, VideoStorageService storage,
            VideoUploadService uploadService, @Value("${app.mediamtx.playback-url:http://localhost:9996}") String playbackBase,
            @Value("${app.mediamtx.playback-retry:3s}") Duration retryDelay) {
        this.webClient = webClient;
        this.db = db;
        this.videoRepository = videoRepository;
        this.storage = storage;
        this.uploadService = uploadService;
        this.playbackBase = playbackBase;
        this.retryDelay = retryDelay;
    }

    /** MediaMTX 的一段錄影；duration 單位是秒 */
    record Recording(String start, double duration) {
    }

    /** 下載需要時間，在背景進行，不讓主播等待 */
    @EventListener
    public void onRoomClosed(LiveRoomClosed event) {
        LiveRoom room = event.room();
        if (!room.keepReplay() || room.mentorId() == null) return;
        save(room).subscribe(count -> log.info("直播 {} 已儲存 {} 段回放", room.roomId(), count),
                e -> log.error("直播 {} 的回放儲存失敗", room.roomId(), e));
    }

    /** 回傳儲存的段數；中途斷線重連時會有多段 */
    Mono<Long> save(LiveRoom room) {
        // 同一個房間 ID 可能重複使用，只取這一場的錄影；推流會比建立房間早一點開始
        Instant from = room.startedAt().atZone(ZoneId.systemDefault()).toInstant().minus(Duration.ofMinutes(2));
        return recordings(room.roomId())
                .filter(r -> r.duration() >= MIN_SECONDS && OffsetDateTime.parse(r.start()).toInstant().isAfter(from)).index()
                .concatMap(t -> save(room, t.getT2(), t.getT1().intValue()).thenReturn(t)).count();
    }

    /** 推流剛結束時錄影檔還沒寫完，查不到就稍後再試 */
    private Flux<Recording> recordings(String roomId) {
        return Mono.defer(() -> webClient.get().uri(playbackBase + "/list?path={room}", roomId).retrieve().bodyToFlux(Recording.class).collectList())
                .delaySubscription(retryDelay)
                .retryWhen(Retry.fixedDelay(5, retryDelay))
                .flatMapIterable(list -> list);
    }

    private Mono<Void> save(LiveRoom room, Recording recording, int index) {
        String suffix = index == 0 ? "" : "-" + (index + 1);
        String filename = System.currentTimeMillis() + "_replay-" + room.roomId() + suffix + ".mp4";
        String title = room.title() + (index == 0 ? "" : "（" + (index + 1) + "）");
        OffsetDateTime startedAt = OffsetDateTime.parse(recording.start());
        Flux<DataBuffer> content = webClient.get()
                .uri(playbackBase + "/get?path={room}&start={start}&duration={duration}&format=mp4", room.roomId(), recording.start(), recording.duration())
                .retrieve().bodyToFlux(DataBuffer.class);
        Video video = Video.builder().filename(filename).title(title).category("直播回放").tags(new String[0])
                .releaseDate(startedAt.atZoneSameInstant(TAIPEI).toLocalDate()).mentorId(room.mentorId()).build();
        return storage.save(content, filename)
                .then(Mono.defer(() -> videoRepository.save(video)))
                .then(Mono.defer(() -> db.sql("""
                        INSERT INTO live_replays (mentor_id, title, filename, started_at, duration_seconds)
                        VALUES (:mentor, :title, :filename, :started, :duration)
                        """).bind("mentor", room.mentorId()).bind("title", title.length() > 100 ? title.substring(0, 100) : title)
                        .bind("filename", filename).bind("started", startedAt).bind("duration", (int) Math.round(recording.duration())).then()));
    }

    /** 前台列表，不含影片網址 */
    public Flux<ReplayView> published() {
        return db.sql(REPLAYS + "WHERE r.is_published AND m.is_published ORDER BY r.started_at DESC LIMIT 60")
                .mapProperties(ReplayView.class).all().map(ReplayView::withoutVideo);
    }

    public Mono<ReplayView> findPublished(Long id) {
        return find(id).filter(ReplayView::isPublished);
    }

    public Flux<ReplayView> all() {
        return db.sql(REPLAYS + "ORDER BY r.started_at DESC").mapProperties(ReplayView.class).all();
    }

    public Mono<ReplayView> find(Long id) {
        return db.sql(REPLAYS + "WHERE r.id = :id").bind("id", id).mapProperties(ReplayView.class).one();
    }

    public Mono<Void> update(Long id, String title, boolean published) {
        return db.sql("UPDATE live_replays SET title = :title, is_published = :published WHERE id = :id")
                .bind("title", title).bind("published", published).bind("id", id).then();
    }

    /** 連同影片檔案一起刪除 */
    public Mono<Void> delete(ReplayView replay) {
        return uploadService.delete(replay.videoUrl().substring(replay.videoUrl().lastIndexOf('/') + 1));
    }
}
