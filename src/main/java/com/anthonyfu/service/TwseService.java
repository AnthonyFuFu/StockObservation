package com.anthonyfu.service;

import static com.anthonyfu.common.TaiwanMarketFormat.compactDate;
import static com.anthonyfu.common.TaiwanMarketFormat.epochSecond;
import static com.anthonyfu.common.TaiwanMarketFormat.number;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import com.anthonyfu.model.CandlePoint;
import com.anthonyfu.model.MarketStock;
import com.anthonyfu.model.twse.CompanyInfo;
import com.anthonyfu.model.twse.MarketInfo;
import com.anthonyfu.model.twse.StockDailyInfo;

import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Slf4j
@Service
public class TwseService {

    public static final String MARKET = "TWSE";

    /** 開放資料在另一個網域，不使用下面的 baseUrl */
    private static final String DAILY_QUOTES = "https://openapi.twse.com.tw/v1/exchangeReport/STOCK_DAY_ALL";

    private final WebClient webClient;
    
    public TwseService(WebClient webClient) {
        this.webClient = webClient.mutate()
                .baseUrl("https://www.twse.com.tw")
                .defaultHeader("User-Agent", "Mozilla/5.0")
                .build();
    }

    /** 所有上市股票最近一個交易日的收盤行情，略過沒有成交的股票 */
    public Flux<MarketStock> getDailyQuotes() {
        return webClient.get().uri(DAILY_QUOTES).retrieve()
                .bodyToFlux(new ParameterizedTypeReference<Map<String, String>>() { })
                .mapNotNull(r -> MarketStock.daily(MARKET, compactDate(r.get("Date")), r.get("Code"), r.get("Name"),
                        number(r.get("OpeningPrice")), number(r.get("HighestPrice")), number(r.get("LowestPrice")), number(r.get("ClosingPrice")),
                        number(r.get("Change")), number(r.get("TradeVolume"))));
    }

    // 獲取個股日成交資訊
    public Mono<StockDailyInfo> getStockDailyInfo(String stockCode) {
        String formattedDate = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        
        return webClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/exchangeReport/STOCK_DAY")
                        .queryParam("response", "json")
                        .queryParam("date", formattedDate)
                        .queryParam("stockNo", stockCode)
                        .build())
                .retrieve()
                .bodyToMono(StockDailyInfo.class)
                .doOnError(error -> log.error("Error fetching TWSE data [{}]", stockCode, error));
    }
    
    // 獲取大盤資訊
    public Mono<MarketInfo> getMarketInfo() {
        
        return webClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/exchangeReport/MI_INDEX")
                        .queryParam("response", "json")
                        .build())
                .retrieve()
                .bodyToMono(MarketInfo.class)
                .doOnError(error -> log.error("Error fetching market data", error));
    }
    
    // 獲取上市公司基本資料
    public Mono<CompanyInfo> getCompanyInfo(String query) {
        return webClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/zh/api/codeQuery")
                        .queryParam("query", query)
                        .build())
                .retrieve()
                .bodyToMono(CompanyInfo.class)
                .doOnError(error -> log.error("Error fetching company info [{}]", query, error));
    }

    /** 個股指定月份的日 K；失敗時拋出錯誤，由呼叫端決定要不要快取 */
    public Mono<List<CandlePoint>> getStockCandles(String stockCode, YearMonth month) {
        return webClient.get()
                .uri("/exchangeReport/STOCK_DAY?response=json&date={date}&stockNo={code}", month.atDay(1).format(DateTimeFormatter.BASIC_ISO_DATE), stockCode)
                .retrieve()
                .bodyToMono(StockDailyInfo.class)
                .map(info -> convertToCandles(info, false));
    }

    // 獲取個股日K棒資料（當月，ROC 民國年格式）
    public Mono<List<CandlePoint>> getStockCandles(String stockCode) {
        return getStockDailyInfo(stockCode)
                .map(info -> convertToCandles(info, false))
                .onErrorReturn(Collections.emptyList());
    }

    // 獲取台灣加權指數指定日期當月的日K棒（證交所已停用舊的 /exchangeReport/TAIEX）
    public Mono<List<CandlePoint>> getTaiexCandles(String date) {
        String queryDate = (date != null && !date.isBlank())
                ? date
                : LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);

        return webClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/rwd/zh/TAIEX/MI_5MINS_HIST")
                        .queryParam("response", "json")
                        .queryParam("date", queryDate)
                        .build())
                .retrieve()
                .bodyToMono(StockDailyInfo.class)
                .map(info -> convertToCandles(info, true))
                .onErrorReturn(Collections.emptyList());
    }

    private List<CandlePoint> convertToCandles(StockDailyInfo info, boolean isIndex) {
        List<CandlePoint> result = new ArrayList<>();
        if (info == null || info.getData() == null || info.getFields() == null) return result;
        if (!"OK".equalsIgnoreCase(info.getStat())) return result;

        List<String> fields = info.getFields();
        int dateIdx  = indexOf(fields, "日期");
        int openIdx  = indexOf(fields, isIndex ? "開盤指數" : "開盤價");
        int highIdx  = indexOf(fields, isIndex ? "最高指數" : "最高價");
        int lowIdx   = indexOf(fields, isIndex ? "最低指數" : "最低價");
        int closeIdx = indexOf(fields, isIndex ? "收盤指數" : "收盤價");
        int volIdx   = indexOf(fields, "成交股數");

        if (dateIdx < 0 || closeIdx < 0) return result;

        for (List<String> row : info.getData()) {
            Long ts = epochSecond(row.get(dateIdx));
            if (ts == null) continue;
            Double close = number(col(row, closeIdx));
            if (close == null) continue;
            result.add(new CandlePoint(
                    ts,
                    number(col(row, openIdx)),
                    number(col(row, highIdx)),
                    number(col(row, lowIdx)),
                    close,
                    number(col(row, volIdx))));
        }
        return result;
    }

    private int indexOf(List<String> fields, String keyword) {
        for (int i = 0; i < fields.size(); i++) {
            if (fields.get(i).contains(keyword)) return i;
        }
        return -1;
    }

    private String col(List<String> row, int idx) {
        return (idx >= 0 && idx < row.size()) ? row.get(idx) : null;
    }
}
