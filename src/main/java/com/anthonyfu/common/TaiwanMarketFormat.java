package com.anthonyfu.common;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;

/** 證交所與櫃買中心共用的資料格式：民國年日期，以及含千分位的數字 */
public final class TaiwanMarketFormat {

    public static final ZoneId TAIPEI = ZoneId.of("Asia/Taipei");

    private static final int ROC_YEAR_OFFSET = 1911;

    private TaiwanMarketFormat() {
    }

    /** 沒有成交時來源會給「--」，這時回傳 null */
    public static Double number(Object value) {
        try {
            return value == null ? null : Double.valueOf(value.toString().replaceAll("[,+%\\s]", ""));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 民國年 1150102；格式不正確時回傳 null */
    public static LocalDate compactDate(String value) {
        if (value == null || !value.matches("\\d{7}")) return null;
        return date(value.substring(0, 3), value.substring(3, 5), value.substring(5));
    }

    /** 民國年 115/01/02 或西元年 2026/01/02，轉成台北時間當天零點的秒數；格式不正確時回傳 null */
    public static Long epochSecond(Object value) {
        if (value == null) return null;
        // 櫃買中心會在日期後面加註記號
        String[] parts = value.toString().replaceAll("[^0-9/]", "").split("/");
        LocalDate date = parts.length == 3 ? date(parts[0], parts[1], parts[2]) : null;
        return date == null ? null : date.atStartOfDay(TAIPEI).toEpochSecond();
    }

    private static LocalDate date(String year, String month, String day) {
        try {
            int y = Integer.parseInt(year);
            return LocalDate.of(y < ROC_YEAR_OFFSET ? y + ROC_YEAR_OFFSET : y, Integer.parseInt(month), Integer.parseInt(day));
        } catch (NumberFormatException | DateTimeException e) {
            return null;
        }
    }
}
