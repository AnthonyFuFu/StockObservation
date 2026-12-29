package com.anthonyfu.service;

import static com.anthonyfu.common.TaiwanMarketFormat.compactDate;
import static com.anthonyfu.common.TaiwanMarketFormat.epochSecond;
import static com.anthonyfu.common.TaiwanMarketFormat.number;

import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import com.anthonyfu.model.CandlePoint;
import com.anthonyfu.model.MarketStock;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** 櫃買中心（上櫃股票）的公開資料 */
@Service
public class TpexService {

    public static final String MARKET = "TPEx";

    private static final DateTimeFormatter QUERY_DATE = DateTimeFormatter.ofPattern("yyyy/MM/dd");
    private static final int SHARES_PER_LOT = 1000;

    private final WebClient webClient;

    public TpexService(WebClient webClient) {
        this.webClient = webClient.mutate()
                .baseUrl("https://www.tpex.org.tw")
                .defaultHeader("User-Agent", "Mozilla/5.0")
                .build();
    }

    /** 所有上櫃股票最近一個交易日的收盤行情，略過沒有成交的股票 */
    public Flux<MarketStock> getDailyQuotes() {
        return webClient.get().uri("/openapi/v1/tpex_mainboard_daily_close_quotes").retrieve()
                .bodyToFlux(new ParameterizedTypeReference<Map<String, String>>() { })
                .mapNotNull(r -> MarketStock.daily(MARKET, compactDate(r.get("Date")), r.get("SecuritiesCompanyCode"), r.get("CompanyName"),
                        number(r.get("Open")), number(r.get("High")), number(r.get("Low")), number(r.get("Close")),
                        number(r.get("Change")), number(r.get("TradingShares"))));
    }

    /** 個股指定月份的日 K */
    public Mono<List<CandlePoint>> getStockCandles(String symbol, YearMonth month) {
        return webClient.get()
                .uri("/www/zh-tw/afterTrading/tradingStock?code={code}&date={date}&response=json", symbol, month.atDay(1).format(QUERY_DATE))
                .retrieve().bodyToMono(MonthlyReport.class).map(MonthlyReport::candles);
    }

    record MonthlyReport(List<Table> tables) {

        record Table(List<List<Object>> data) {
        }

        List<CandlePoint> candles() {
            if (tables == null || tables.isEmpty() || tables.getFirst().data() == null) return List.of();
            return tables.getFirst().data().stream().map(MonthlyReport::candle).filter(Objects::nonNull).toList();
        }

        /** 欄位：日期、成交張數、成交仟元、開盤、最高、最低、收盤 */
        private static CandlePoint candle(List<Object> row) {
            Long time = epochSecond(row.get(0));
            Double close = number(row.get(6));
            if (time == null || close == null) return null;
            Double lots = number(row.get(1));
            return new CandlePoint(time, number(row.get(3)), number(row.get(4)), number(row.get(5)), close, lots == null ? null : lots * SHARES_PER_LOT);
        }
    }
}
