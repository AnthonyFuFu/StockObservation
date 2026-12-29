package com.anthonyfu.service;

import com.anthonyfu.model.LiveRoom;
import com.anthonyfu.model.LiveRoomClosed;

import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Map;
import java.util.NoSuchElementException;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 直播間管理服務
 * 管理直播間的建立、查詢、上下線
 */
@Service
@RequiredArgsConstructor
public class LiveRoomService {

    private final ApplicationEventPublisher events;
    private final ConcurrentHashMap<String, LiveRoom> rooms = new ConcurrentHashMap<>();

    /** 建立直播間；同一個房間 ID 只有原本的開台者可以重新開台 */
    public Mono<LiveRoom> createRoom(String roomId, String title, String streamerName, Long ownerId, Long mentorId, boolean keepReplay) {
        return Mono.fromSupplier(() -> rooms.compute(roomId, (id, existing) -> {
            if (existing != null && !existing.ownerId().equals(ownerId)) {
                throw new IllegalArgumentException("這個房間 ID 正在使用中");
            }
            return LiveRoom.create(roomId, title, streamerName, ownerId, mentorId, keepReplay);
        }));
    }

    /** 查詢直播間；沒有開播時為空 */
    public Mono<LiveRoom> findRoom(String roomId) {
        return Mono.fromSupplier(() -> rooms.get(roomId));
    }

    /** 取得直播間資訊；沒有開播時回報錯誤 */
    public Mono<LiveRoom> getRoom(String roomId) {
        return findRoom(roomId)
                .switchIfEmpty(Mono.error(new NoSuchElementException("直播間不存在: " + roomId)));
    }

    /** 取得所有上線中的直播間 */
    public Flux<LiveRoom> getLiveRooms() {
        return Flux.fromIterable(rooms.values())
                .filter(room -> room.status() == LiveRoom.Status.LIVE);
    }

    /** 直播中的專家：專家 ID → 房間 ID；管理員開的房間沒有專家，不列入 */
    public Mono<Map<Long, String>> getLiveRoomIdsByMentor() {
        return getLiveRooms().filter(room -> room.mentorId() != null).collectMap(LiveRoom::mentorId, LiveRoom::roomId);
    }

    /** 更新觀看人數 */
    public Mono<LiveRoom> updateViewerCount(String roomId, int count) {
        return getRoom(roomId)
                .map(room -> {
                    LiveRoom updated = room.withViewerCount(count);
                    rooms.put(roomId, updated);
                    return updated;
                });
    }

    /** 關閉直播間，並通知需要後續處理的功能（儲存回放） */
    public Mono<Void> closeRoom(String roomId) {
        return Mono.fromRunnable(() -> {
            LiveRoom closed = rooms.remove(roomId);
            if (closed != null) events.publishEvent(new LiveRoomClosed(closed));
        });
    }
}
