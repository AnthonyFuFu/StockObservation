package com.anthonyfu.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;

import com.anthonyfu.model.Fundamentals;
import com.anthonyfu.support.StubWebClient;

@DisplayName("FundamentalsService：個股基本面")
class FundamentalsServiceTest {

    private static ClientResponse respond(ClientRequest request) {
        String url = request.url().toString();
        if (url.endsWith("BWIBBU_ALL")) return StubWebClient.json("""
                [{"Date":"1151228","Code":"2330","PEratio":"25.10","DividendYield":"1.20","PBratio":"7.50"},
                 {"Date":"1151228","Code":"1101","PEratio":"","DividendYield":"3.00","PBratio":"0.80"}]""");
        if (url.endsWith("tpex_mainboard_peratio_analysis")) return StubWebClient.json("""
                [{"Date":"1151228","SecuritiesCompanyCode":"5483","PriceEarningRatio":"N/A","YieldRatio":"2.5","PriceBookRatio":"1.4"}]""");
        if (url.endsWith("t187ap14_L")) return StubWebClient.json("""
                [{"公司代號":"壞資料","年度":"x"},
                 {"公司代號":"2330","年度":"115","季別":"3","基本每股盈餘(元)":"48.50","營業收入":"3000000","營業利益":"1500000","稅後淨利":"1200000"}]""");
        if (url.endsWith("t187ap05_L")) return StubWebClient.json("""
                [{"公司代號":"2330","資料年月":"11511","營業收入-當月營收":"340000","營業收入-上月比較增減(%)":"-1.5","營業收入-去年同月增減(%)":"20.25"}]""");
        if (url.endsWith("t187ap45_L")) return StubWebClient.json("""
                [{"公司代號":"2330","股利年度":"115","股利所屬年(季)度":"第2季","決議（擬議）進度":"董事會決議",
                  "股東配發-盈餘分配之現金股利(元/股)":"5.0","股東配發-資本公積發放之現金(元/股)":"0.5","股東配發-盈餘轉增資配股(元/股)":"0"}]""");
        return StubWebClient.error(); // 其他上櫃資料暫時無法使用
    }

    private final StubWebClient web = new StubWebClient(FundamentalsServiceTest::respond);
    private final FundamentalsService service = new FundamentalsService(web.client);

    @Test
    @DisplayName("整理上市公司的本益比、財報、營收與股利；格式錯誤的列略過")
    void listed_hasAllSections() {
        Fundamentals result = service.of("2330").block();

        assertThat(result.valuation()).isEqualTo(new Fundamentals.Valuation(LocalDate.of(2026, 12, 28), 25.1, 1.2, 7.5));
        assertThat(result.earnings().eps()).isEqualTo(48.5);
        assertThat(result.revenue()).isEqualTo(new Fundamentals.Revenue(115, 11, 340000.0, -1.5, 20.25));
        assertThat(result.dividends()).containsExactly(new Fundamentals.Dividend("115 年第2季", "董事會決議", 5.5, 0));
    }

    @Test
    @DisplayName("虧損的公司沒有本益比；部分來源失敗時其他項目仍然顯示")
    void missingParts_areNull() {
        assertThat(service.of("1101").block().valuation().peRatio()).isNull();

        Fundamentals otc = service.of("5483").block();
        assertThat(otc.valuation().peRatio()).isNull();
        assertThat(otc.valuation().pbRatio()).isEqualTo(1.4);
        assertThat(otc.earnings()).isNull();
        assertThat(otc.dividends()).isEmpty();
    }

    @Test
    @DisplayName("有快取，查其他股票不會重新下載")
    void secondQuery_usesCache() {
        service.of("2330").block();
        int first = web.requests.size();
        service.of("1101").block();

        assertThat(web.requests).hasSize(first).hasSize(7);
    }
}
