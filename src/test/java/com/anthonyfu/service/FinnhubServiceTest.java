package com.anthonyfu.service;

import static com.anthonyfu.support.StubWebClient.error;
import static com.anthonyfu.support.StubWebClient.json;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.anthonyfu.model.CandlePoint;
import com.anthonyfu.support.StubWebClient;

import reactor.test.StepVerifier;

@DisplayName("FinnhubService：美股資料")
class FinnhubServiceTest {

    @Test
    @DisplayName("金鑰放在標頭，不出現在網址")
    void request_keepsKeyOutOfUrl() {
        StubWebClient web = new StubWebClient(request -> json("{\"c\":190.5,\"dp\":1.2}"));

        StepVerifier.create(new FinnhubService(web.client, "secret").getQuote("AAPL"))
                .assertNext(quote -> assertThat(quote.getC()).isEqualTo(190.5)).verifyComplete();
        assertThat(web.requests.getFirst().url()).hasToString("https://finnhub.io/api/v1/quote?symbol=AAPL");
        assertThat(web.requests.getFirst().headers().getFirst("X-Finnhub-Token")).isEqualTo("secret");
    }

    @Test
    @DisplayName("日 K 轉成共用格式")
    void getCandles_convertsColumns() {
        StubWebClient web = new StubWebClient(request -> json("{\"s\":\"ok\",\"t\":[100],\"o\":[1],\"h\":[3],\"l\":[0.5],\"c\":[2],\"v\":[10]}"));

        StepVerifier.create(new FinnhubService(web.client, "secret").getCandles("AAPL", "D", 90))
                .expectNext(List.of(new CandlePoint(100L, 1.0, 3.0, 0.5, 2.0, 10.0))).verifyComplete();
    }

    @Test
    @DisplayName("來源異常時回傳空的結果")
    void sourceDown_isEmpty() {
        FinnhubService service = new FinnhubService(new StubWebClient(request -> error()).client, "secret");

        StepVerifier.create(service.getQuote("AAPL")).verifyComplete();
        StepVerifier.create(service.getProfile("AAPL")).verifyComplete();
        StepVerifier.create(service.getCandles("AAPL", "D", 90)).expectNext(List.of()).verifyComplete();
        StepVerifier.create(service.getUsMarket()).assertNext(market -> assertThat(market).containsOnlyKeys("SPY", "QQQ", "DIA")).verifyComplete();
    }
}
