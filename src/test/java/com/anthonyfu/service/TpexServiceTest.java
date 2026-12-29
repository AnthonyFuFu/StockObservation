package com.anthonyfu.service;

import static com.anthonyfu.support.StubWebClient.json;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.YearMonth;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.anthonyfu.support.StubWebClient;

import reactor.test.StepVerifier;

/** 行情與日 K 的內容轉換由 MarketServiceTest 測試 */
@DisplayName("TpexService：櫃買中心資料")
class TpexServiceTest {

    @Test
    @DisplayName("查詢指定月份與股票代號")
    void getStockCandles_sendsMonthAndCode() {
        StubWebClient web = new StubWebClient(request -> json("{\"tables\":[]}"));

        new TpexService(web.client).getStockCandles("5483", YearMonth.of(2026, 1)).block();

        assertThat(web.requests.getFirst().url()).hasHost("www.tpex.org.tw").hasPath("/www/zh-tw/afterTrading/tradingStock")
                .hasParameter("code", "5483").hasParameter("date", "2026/01/01");
    }

    @ParameterizedTest
    @ValueSource(strings = { "{}", "{\"tables\":[]}", "{\"tables\":[{\"title\":\"沒有資料\"}]}" })
    @DisplayName("沒有資料時為空清單")
    void getStockCandles_noData_isEmpty(String body) {
        StepVerifier.create(new TpexService(new StubWebClient(request -> json(body)).client).getStockCandles("5483", YearMonth.of(2026, 1)))
                .expectNext(List.of()).verifyComplete();
    }
}
