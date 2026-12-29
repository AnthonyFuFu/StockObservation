package com.anthonyfu.model;

/** 訂單狀態；資料庫與 API 使用英文名稱，label 是後台顯示的文字 */
public enum OrderStatus {
    PENDING("待付款"), PAID("已付款"), CANCELLED("已取消");

    private final String label;

    OrderStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
