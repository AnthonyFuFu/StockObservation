package com.anthonyfu.model;

import java.time.LocalDate;
import java.util.List;

/** 個股基本面；來源沒有提供的項目為 null 或空清單。金額單位為千元 */
public record Fundamentals(Valuation valuation, Earnings earnings, Revenue revenue, List<Dividend> dividends) {

    /** 本益比、殖利率（%）、股價淨值比；虧損的公司沒有本益比 */
    public record Valuation(LocalDate date, Double peRatio, Double dividendYield, Double pbRatio) {
    }

    /** 最近一季財報，數字為當年度累計；year 為民國年 */
    public record Earnings(int year, int quarter, Double eps, Double revenue, Double operatingIncome, Double netIncome) {
    }

    /** 最近一個月的營收；增減單位為 % */
    public record Revenue(int year, int month, Double amount, Double monthOverMonth, Double yearOverYear) {
    }

    /** 每股股利（元）；period 例如「115 年第 3 季」 */
    public record Dividend(String period, String progress, double cash, double stock) {
    }
}
