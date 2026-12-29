package com.anthonyfu.model;

/** 直播間結束的事件；需要在直播結束後處理的功能（例如儲存回放）自行訂閱，直播間不必知道有誰在聽 */
public record LiveRoomClosed(LiveRoom room) {
}
