package com.anthonyfu.service;

import static com.anthonyfu.support.StubWebClient.error;
import static com.anthonyfu.support.StubWebClient.json;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.anthonyfu.model.CandlePoint;
import com.anthonyfu.support.StubWebClient;

import reactor.test.StepVerifier;

@DisplayName("TwseService：證交所資料")
class TwseServiceTest {

    private static final String STOCK_DAY = """
            {"stat":"OK","fields":["日期","成交股數","成交金額","開盤價","最高價","最低價","收盤價"],"data":[
              ["115/01/02","1,234,000","0","1,000.00","1,020.00","995.00","1,010.00"],
              ["115/01/05","0","0","--","--","--","--"],
              ["格式錯誤","1","0","1","1","1","1"]]}""";

    private static TwseService service(String body) {
        return new TwseService(new StubWebClient(request -> json(body)).client);
    }

    @Test
    @DisplayName("個股日 K：轉換民國年與千分位，略過沒有成交的日期")
    void getStockCandles_convertsRows() {
        StepVerifier.create(service(STOCK_DAY).getStockCandles("2330", LocalDate.of(2026, 1, 1))).assertNext(candles -> {
            long time = LocalDate.of(2026, 1, 2).atStartOfDay(ZoneId.of("Asia/Taipei")).toEpochSecond();
            assertThat(candles).containsExactly(new CandlePoint(time, 1000.0, 1020.0, 995.0, 1010.0, 1234000.0));
        }).verifyComplete();
    }

    @Test
    @DisplayName("查詢指定月份與股票代號")
    void getStockCandles_sendsMonthAndCode() {
        StubWebClient web = new StubWebClient(request -> json(STOCK_DAY));

        new TwseService(web.client).getStockCandles("2330", LocalDate.of(2026, 1, 1)).block();

        assertThat(web.requests.getFirst().url()).hasHost("www.twse.com.tw").hasParameter("date", "20260101").hasParameter("stockNo", "2330");
    }

    @Test
    @DisplayName("大盤日 K 使用指數欄位")
    void getTaiexCandles_usesIndexFields() {
        String body = "{\"stat\":\"OK\",\"fields\":[\"日期\",\"開盤指數\",\"最高指數\",\"最低指數\",\"收盤指數\"],\"data\":[[\"115/01/02\",\"30,000.5\",\"30,100\",\"29,900\",\"30,050\"]]}";

        StepVerifier.create(service(body).getTaiexCandles("20260101")).assertNext(candles -> {
            assertThat(candles).hasSize(1);
            assertThat(candles.getFirst().getOpen()).isEqualTo(30000.5);
            assertThat(candles.getFirst().getVolume()).isNull();
        }).verifyComplete();
    }

    @ParameterizedTest
    @ValueSource(strings = { "{\"stat\":\"很抱歉，沒有符合條件的資料!\"}", "{\"stat\":\"查無資料\",\"fields\":[],\"data\":[]}", "{\"stat\":\"OK\",\"fields\":[\"其他\"],\"data\":[[\"1\"]]}" })
    @DisplayName("沒有資料或欄位不同時為空清單")
    void getCandles_noData_isEmpty(String body) {
        StepVerifier.create(service(body).getCandles("2330")).expectNext(List.of()).verifyComplete();
    }

    @Test
    @DisplayName("來源網站異常：指定月份的查詢回報錯誤（不快取），其他回傳空清單")
    void sourceDown_isHandled() {
        TwseService service = new TwseService(new StubWebClient(request -> error()).client);

        StepVerifier.create(service.getStockCandles("2330", LocalDate.of(2026, 1, 1))).verifyError();
        StepVerifier.create(service.getStockCandles("2330")).expectNext(List.of()).verifyComplete();
        StepVerifier.create(service.getTaiexCandles(null)).expectNext(List.of()).verifyComplete();
        StepVerifier.create(service.getMarketInfo()).verifyError();
    }

    @Test
    @DisplayName("大盤資訊與公司查詢")
    void marketAndCompany_areParsed() {
        TwseService service = service("{\"stat\":\"OK\",\"date\":\"20260102\",\"query\":\"台積\",\"suggestions\":[\"2330\\t台積電\",\"(無符合之代碼或名稱)\"]}");

        StepVerifier.create(service.getMarketInfo()).assertNext(info -> assertThat(info.getDate()).isEqualTo("20260102")).verifyComplete();
        StepVerifier.create(service.getCompanyInfo("台積")).assertNext(info -> {
            assertThat(info.getParsedSuggestions()).hasSize(1);
            assertThat(info.getParsedSuggestions().getFirst().getName()).isEqualTo("台積電");
        }).verifyComplete();
        assertThat(service.providerKey()).isEqualTo("twse");
    }
}
