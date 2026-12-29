package com.anthonyfu.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.anthonyfu.model.LiveRoom;
import com.anthonyfu.model.LiveRoomClosed;

import reactor.test.StepVerifier;

@DisplayName("LiveRoomService：直播間")
class LiveRoomServiceTest {

    private LiveRoomService liveRoomService;

    @BeforeEach
    void setUp() {
        liveRoomService = new LiveRoomService(event -> { });
        liveRoomService.createRoom("room001", "盤前重點", "林老師", 2L, 10L, false).block();
    }

    @Test
    @DisplayName("建立後可以查到，並列在直播中")
    void createRoom_isListed() {
        StepVerifier.create(liveRoomService.getLiveRooms()).assertNext(room -> {
            assertThat(room.title()).isEqualTo("盤前重點");
            assertThat(room.status()).isEqualTo(LiveRoom.Status.LIVE);
            assertThat(room.viewerCount()).isZero();
        }).verifyComplete();
    }

    @Test
    @DisplayName("同一個房間 ID 只有原本的開台者可以重新開台")
    void createRoom_sameId_onlyOwnerCanReopen() {
        StepVerifier.create(liveRoomService.createRoom("room001", "新標題", "林老師", 2L, 10L, false).map(LiveRoom::title)).expectNext("新標題").verifyComplete();
        StepVerifier.create(liveRoomService.createRoom("room001", "搶房間", "其他人", 9L, null, false)).verifyError(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("更新觀看人數")
    void updateViewerCount_isSaved() {
        liveRoomService.updateViewerCount("room001", 5).block();

        StepVerifier.create(liveRoomService.getRoom("room001").map(LiveRoom::viewerCount)).expectNext(5).verifyComplete();
    }

    @Test
    @DisplayName("關閉時發出事件，重複關閉只發一次")
    void closeRoom_publishesEventOnce() {
        List<Object> events = new ArrayList<>();
        var service = new LiveRoomService(events::add);
        service.createRoom("room002", "直播", "林老師", 2L, 10L, true).block();

        service.closeRoom("room002").onErrorComplete().block();
        service.closeRoom("room002").onErrorComplete().block();

        assertThat(events).singleElement().isInstanceOfSatisfying(LiveRoomClosed.class, e -> assertThat(e.room().keepReplay()).isTrue());
    }

    @Test
    @DisplayName("關閉後就找不到")
    void closeRoom_removesRoom() {
        liveRoomService.closeRoom("room001").block();

        StepVerifier.create(liveRoomService.getRoom("room001")).verifyError(NoSuchElementException.class);
        StepVerifier.create(liveRoomService.getLiveRooms()).verifyComplete();
    }
}
