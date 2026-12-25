package com.anthonyfu.model.view;

import java.util.Arrays;
import java.util.List;

/** 專家資料與統計；前台、後台共用 */
public record MentorView(Long id, Long userId, String name, String headline, String bio, String specialties,
        String credentials, int years, String introVideo, boolean isPublished, long courses, long subscribers) {

    public record Credential(String period, String text) {
    }

    /** 前台使用的格式：專長與資歷拆成清單，並附上直播中的房間 */
    public record Card(Long id, String name, String headline, String bio, List<String> specialties,
            List<Credential> credentials, int years, String introVideoUrl, long courses, long subscribers,
            String liveRoomId, boolean subscribed) {
    }

    public Card toCard(String liveRoomId, boolean subscribed) {
        return new Card(id, name, headline, bio, split(specialties, "、"),
                split(credentials, "\\R").stream().map(MentorView::credential).toList(), years,
                introVideo == null ? null : "/api/video/local/" + introVideo, courses, subscribers, liveRoomId, subscribed);
    }

    private static Credential credential(String line) {
        String[] parts = line.split("[｜|]", 2);
        return parts.length == 2 ? new Credential(parts[0].trim(), parts[1].trim()) : new Credential("", line);
    }

    private static List<String> split(String value, String separator) {
        return value == null ? List.of() : Arrays.stream(value.split(separator)).map(String::trim).filter(v -> !v.isEmpty()).toList();
    }
}
