package com.anthonyfu.service;

import static com.anthonyfu.support.StubWebClient.error;
import static com.anthonyfu.support.StubWebClient.json;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.anthonyfu.model.CandlePoint;
import com.anthonyfu.model.MarketStock;
import com.anthonyfu.model.entity.Stock;
import com.anthonyfu.repository.StockConceptRelationRepository;
import com.anthonyfu.repository.StockRepository;
import com.anthonyfu.support.StubWebClient;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@DisplayName("MarketService：看盤資料")
class MarketServiceTest {

    /** 台積電漲 10、鴻海跌 5、0050 平盤；9999 不在股票基本資料裡；2317 之外的一筆當天沒有成交 */
    private static final String TWSE = """
            [{"Date":"1150102","Code":"2330","Name":"台積電","OpeningPrice":"1000","HighestPrice":"1020","LowestPrice":"995","ClosingPrice":"1010","Change":"10.0000","TradeVolume":"100"},
             {"Date":"1150102","Code":"2317","Name":"鴻海","OpeningPrice":"200","HighestPrice":"201","LowestPrice":"194","ClosingPrice":"195","Change":"-5.0000","TradeVolume":"3,000"},
             {"Date":"1150102","Code":"0050","Name":"元大台灣50","OpeningPrice":"60","HighestPrice":"60","LowestPrice":"60","ClosingPrice":"60","Change":"0.0000","TradeVolume":"500"},
             {"Date":"1150102","Code":"9999","Name":"某權證","OpeningPrice":"1","HighestPrice":"1","LowestPrice":"1","ClosingPrice":"1","Change":"0","TradeVolume":"1"},
             {"Date":"1150102","Code":"1101","Name":"台泥","OpeningPrice":"--","HighestPrice":"--","LowestPrice":"--","ClosingPrice":"--","Change":"0","TradeVolume":"0"}]""";
    private static final String TPEX = """
            [{"Date":"1150102","SecuritiesCompanyCode":"5483","CompanyName":"中美晶","Open":"100","High":"106","Low":"100","Close":"105","Change":"+5.00","TradingShares":"200"}]""";
    private static final String TPEX_MONTH = """
            {"tables":[{"data":[["115/01/02","1,000","0","100","106","99","105","5","10"],["115/01/05","0","0","--","--","--","--","0","0"]]}]}""";

    private TwseService twseService;
    private final StockRepository stockRepository = mock(StockRepository.class);
    private final StockConceptRelationRepository relationRepository = mock(StockConceptRelationRepository.class);

    private boolean twseDown;
    private boolean tpexDown;
    private StubWebClient web;
    private MarketService marketService;

    @BeforeEach
    void setUp() {
        web = new StubWebClient(request -> {
            String url = request.url().toString();
            if (url.contains("STOCK_DAY_ALL")) return twseDown ? error() : json(TWSE);
            return tpexDown ? error() : json(url.contains("tradingStock") ? TPEX_MONTH : TPEX);
        });
        when(stockRepository.findAll()).thenReturn(Flux.just(stock("2330", "台積電", "半導體業"), stock("2317", "鴻海", "其他電子業"),
                stock("0050", "元大台灣50", "ETF"), stock("1101", "台泥", "水泥工業"), stock("5483", "中美晶", "半導體業")));
        twseService = spy(new TwseService(web.client));
        marketService = new MarketService(twseService, new TpexService(web.client), stockRepository, relationRepository);
    }

    private static Stock stock(String symbol, String name, String sector) {
        return Stock.builder().symbol(symbol).name(name).sector(sector).build();
    }

    private List<String> symbols(String sort, String keyword, String category, String sector, Set<String> symbols, int limit) {
        return marketService.stocks(sort, keyword, category, sector, symbols, limit).block().stream().map(MarketStock::symbol).toList();
    }

    @Nested
    @DisplayName("行情清單")
    class Stocks {

        @ParameterizedTest(name = "{0} → {1}")
        @CsvSource({ "volume, 2317 0050 5483 2330", "up, 5483 2330 0050 2317", "down, 2317 0050 2330 5483" })
        @DisplayName("依成交量、漲幅與跌幅排序，並排除權證與沒有成交的股票")
        void stocks_sorted(String sort, String expected) {
            assertThat(symbols(sort, null, null, null, null, 50)).containsExactly(expected.split(" "));
        }

        @Test
        @DisplayName("可以用代號或名稱、產業與自選清單篩選")
        void stocks_filtered() {
            assertThat(symbols("volume", " 23 ", null, null, null, 50)).containsExactly("2317", "2330");
            assertThat(symbols("volume", "中美", null, null, null, 50)).containsExactly("5483");
            assertThat(symbols("volume", null, null, "半導體業", null, 50)).containsExactly("5483", "2330");
            assertThat(symbols("volume", null, null, null, Set.of("0050"), 50)).containsExactly("0050");
            assertThat(symbols("volume", null, null, null, null, 1)).containsExactly("2317");
        }

        @Test
        @DisplayName("概念股分類不分大小寫")
        void stocks_byCategory() {
            when(relationRepository.findStocksByCategoryCode("AI")).thenReturn(Flux.just(stock("2330", "台積電", null)));

            assertThat(symbols("volume", null, "ai", null, null, 50)).containsExactly("2330");
        }

        @Test
        @DisplayName("計算漲跌幅，並轉換民國年")
        void stocks_calculatesChangePercent() {
            MarketStock tsmc = marketService.stocks("volume", "2330", null, null, null, 1).block().getFirst();

            assertThat(tsmc.changePercent()).isEqualTo(1.0, within(0.0001)); // 前一日 1000，漲 10
            assertThat(tsmc.date()).isEqualTo(LocalDate.of(2026, 1, 2));
            assertThat(tsmc.market()).isEqualTo("TWSE");
        }

        @Test
        @DisplayName("結果會快取，不會每次都查詢來源網站")
        void stocks_isCached() {
            symbols("volume", null, null, null, null, 50);
            symbols("up", null, null, null, null, 50);

            assertThat(web.requests).hasSize(2); // 上市、上櫃各一次
        }

        @Test
        @DisplayName("上櫃來源異常時仍顯示上市股票")
        void stocks_tpexDown_showsTwseOnly() {
            tpexDown = true;

            assertThat(symbols("volume", null, null, null, null, 50)).containsExactly("2317", "0050", "2330");
        }

        @Test
        @DisplayName("上市來源異常時回報錯誤，恢復後下一次就會成功")
        void stocks_twseDown_isNotCached() {
            twseDown = true;
            StepVerifier.create(marketService.stocks("volume", null, null, null, null, 50)).verifyError();

            twseDown = false;
            assertThat(symbols("volume", null, null, null, null, 50)).hasSize(4);
        }
    }

    @Test
    @DisplayName("市場概況：漲跌家數不含 ETF，產業漲跌以成交值加權")
    void overview_countsAndSectors() {
        StepVerifier.create(marketService.overview()).assertNext(overview -> {
            assertThat(overview.up()).isEqualTo(2);
            assertThat(overview.down()).isEqualTo(1);
            assertThat(overview.flat()).isZero();
            assertThat(overview.value()).isEqualTo(1010 * 100 + 195 * 3000 + 60 * 500 + 105 * 200);
            assertThat(overview.sectors()).extracting("name").containsExactly("其他電子業", "半導體業");
            // 台積電 +1%（成交值 101,000）與中美晶 +5%（成交值 21,000）
            assertThat(overview.sectors().get(1).changePercent()).isEqualTo((1.0 * 101_000 + 5.0 * 21_000) / 122_000, within(0.0001));
        }).verifyComplete();
    }

    @Nested
    @DisplayName("日 K")
    class Candles {

        private final CandlePoint candle = new CandlePoint(1L, 1.0, 1.0, 1.0, 1.0, 1.0);

        @Test
        @DisplayName("上市股票：依月份順序合併，並快取結果")
        void candles_twse_mergesMonths() {
            doReturn(Mono.just(List.of(candle))).when(twseService).getStockCandles(eq("2330"), any(YearMonth.class));

            assertThat(marketService.candles("2330", 2).block()).hasSize(2);
            assertThat(marketService.candles("2330", 2).block()).hasSize(2);
            verify(twseService, times(2)).getStockCandles(eq("2330"), any(YearMonth.class));
        }

        @Test
        @DisplayName("上櫃股票：成交張數換算成股數，略過沒有成交的日期")
        void candles_tpex_convertsLots() {
            StepVerifier.create(marketService.candles("5483", 1)).assertNext(candles -> {
                assertThat(candles).hasSize(1);
                assertThat(candles.getFirst().getClose()).isEqualTo(105);
                assertThat(candles.getFirst().getVolume()).isEqualTo(1_000_000);
            }).verifyComplete();
        }

        @Test
        @DisplayName("加權指數使用大盤資料")
        void candles_taiex_usesIndex() {
            doReturn(Mono.just(List.of(candle))).when(twseService).getTaiexCandles(anyString());

            assertThat(marketService.candles("TAIEX", 1).block()).containsExactly(candle);
        }

        @Test
        @DisplayName("某個月份查詢失敗時略過，不影響其他月份")
        void candles_monthFails_isSkipped() {
            doReturn(Mono.error(new IllegalStateException("blocked")), Mono.just(List.of(candle))).when(twseService).getStockCandles(eq("2330"), any(YearMonth.class));

            assertThat(marketService.candles("2330", 2).block()).containsExactly(candle);
        }
    }
}
