package com.anthonyfu.service;

import static com.anthonyfu.common.TaiwanMarketFormat.compactDate;
import static com.anthonyfu.common.TaiwanMarketFormat.number;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import com.anthonyfu.model.Fundamentals;
import com.anthonyfu.model.Fundamentals.Dividend;
import com.anthonyfu.model.Fundamentals.Earnings;
import com.anthonyfu.model.Fundamentals.Revenue;
import com.anthonyfu.model.Fundamentals.Valuation;

import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * 個股基本面：證交所與櫃買中心的公開資料。每個資料集一次包含所有公司，下載後只保留需要的欄位並快取，
 * 其中一個來源暫時失敗時，其他項目仍可顯示。
 */
@Slf4j
@Service
public class FundamentalsService {

    private static final String TWSE = "https://openapi.twse.com.tw/v1";
    private static final String TPEX = "https://www.tpex.org.tw/openapi/v1";
    private static final Duration CACHE = Duration.ofHours(6);
    private static final Duration RETRY = Duration.ofMinutes(2);

    private final WebClient webClient;
    private final Mono<Map<String, Valuation>> valuations;
    private final Mono<Map<String, Earnings>> earnings;
    private final Mono<Map<String, Revenue>> revenues;
    private final Mono<Map<String, List<Dividend>>> dividends;

    public FundamentalsService(WebClient webClient) {
        this.webClient = webClient;
        this.valuations = cached(both(
                byCompany(TWSE + "/exchangeReport/BWIBBU_ALL", "Code", r -> valuation(r, "PEratio", "DividendYield", "PBratio")),
                byCompany(TPEX + "/tpex_mainboard_peratio_analysis", "SecuritiesCompanyCode", r -> valuation(r, "PriceEarningRatio", "YieldRatio", "PriceBookRatio"))));
        this.earnings = cached(both(
                byCompany(TWSE + "/opendata/t187ap14_L", "公司代號", r -> earnings(r, "年度", "基本每股盈餘(元)")),
                byCompany(TPEX + "/mopsfin_t187ap14_O", "SecuritiesCompanyCode", r -> earnings(r, "Year", "基本每股盈餘"))));
        this.revenues = cached(both(
                byCompany(TWSE + "/opendata/t187ap05_L", "公司代號", FundamentalsService::revenue),
                byCompany(TPEX + "/mopsfin_t187ap05_O", "公司代號", FundamentalsService::revenue)));
        // 櫃買中心沒有提供最新的股利分派資料，只有上市公司
        this.dividends = cached(rows(TWSE + "/opendata/t187ap45_L")
                .collect(Collectors.groupingBy(r -> r.getOrDefault("公司代號", ""), Collectors.mapping(FundamentalsService::dividend, Collectors.toList()))));
    }

    public Mono<Fundamentals> of(String symbol) {
        return Mono.zip(valuations, earnings, revenues, dividends).map(t -> new Fundamentals(
                t.getT1().get(symbol), t.getT2().get(symbol), t.getT3().get(symbol), t.getT4().getOrDefault(symbol, List.of())));
    }

    private static Valuation valuation(Map<String, String> r, String pe, String yield, String pb) {
        return new Valuation(compactDate(r.get("Date")), positive(r.get(pe)), number(r.get(yield)), positive(r.get(pb)));
    }

    private static Earnings earnings(Map<String, String> r, String year, String eps) {
        return new Earnings(Integer.parseInt(r.get(year)), Integer.parseInt(r.get("季別")), number(r.get(eps)),
                number(r.get("營業收入")), number(r.get("營業利益")), number(r.get("稅後淨利")));
    }

    /** 資料年月例如 11511 */
    private static Revenue revenue(Map<String, String> r) {
        int period = Integer.parseInt(r.get("資料年月"));
        return new Revenue(period / 100, period % 100, number(r.get("營業收入-當月營收")),
                number(r.get("營業收入-上月比較增減(%)")), number(r.get("營業收入-去年同月增減(%)")));
    }

    private static Dividend dividend(Map<String, String> r) {
        double cash = sum(r, "股東配發-盈餘分配之現金股利(元/股)", "股東配發-法定盈餘公積發放之現金(元/股)", "股東配發-資本公積發放之現金(元/股)");
        double stock = sum(r, "股東配發-盈餘轉增資配股(元/股)", "股東配發-法定盈餘公積轉增資配股(元/股)", "股東配發-資本公積轉增資配股(元/股)");
        return new Dividend(r.get("股利年度") + " 年" + r.getOrDefault("股利所屬年(季)度", ""), r.get("決議（擬議）進度"), cash, stock);
    }

    private static double sum(Map<String, String> r, String... columns) {
        double total = 0;
        for (String column : columns) {
            Double value = number(r.get(column));
            total += value == null ? 0 : value;
        }
        return total;
    }

    /** 沒有本益比時，來源會給空白、N/A 或 0 */
    private static Double positive(String value) {
        Double parsed = number(value);
        return parsed == null || parsed <= 0 ? null : parsed;
    }

    /** 格式不正確的列會略過，不影響其他公司 */
    private <T> Mono<Map<String, T>> byCompany(String url, String code, Function<Map<String, String>, T> convert) {
        return rows(url).filter(r -> r.get(code) != null)
                .flatMap(r -> Mono.fromCallable(() -> Map.entry(r.get(code), convert.apply(r))).onErrorResume(e -> Mono.empty()))
                .collectMap(Map.Entry::getKey, Map.Entry::getValue);
    }

    private Flux<Map<String, String>> rows(String url) {
        return webClient.get().uri(url).header("User-Agent", "Mozilla/5.0").retrieve()
                .bodyToFlux(new ParameterizedTypeReference<Map<String, String>>() { })
                .onErrorResume(e -> {
                    log.warn("無法取得基本面資料 {}：{}", url, e.getMessage());
                    return Flux.empty();
                });
    }

    private static <T> Mono<Map<String, T>> both(Mono<Map<String, T>> listed, Mono<Map<String, T>> otc) {
        return Mono.zip(listed, otc, (a, b) -> {
            a.putAll(b);
            return a;
        });
    }

    /** 沒有資料時很快就再試一次 */
    private static <T> Mono<Map<String, T>> cached(Mono<Map<String, T>> source) {
        return source.cache(map -> map.isEmpty() ? RETRY : CACHE, e -> Duration.ZERO, () -> Duration.ZERO);
    }
}
