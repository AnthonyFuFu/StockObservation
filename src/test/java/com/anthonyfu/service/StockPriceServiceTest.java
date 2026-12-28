package com.anthonyfu.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.anthonyfu.model.entity.Stock;
import com.anthonyfu.model.entity.StockPrice;
import com.anthonyfu.repository.StockPriceRepository;
import com.anthonyfu.repository.StockRepository;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
@DisplayName("StockPriceService：歷史股價")
class StockPriceServiceTest {

    private final StockPrice price = StockPrice.builder().id(9L).stockId(1L).closePrice(new BigDecimal("1000")).build();

    @Mock
    private StockPriceRepository stockPriceRepository;
    @Mock
    private StockRepository stockRepository;

    @InjectMocks
    private StockPriceService stockPriceService;

    @Test
    @DisplayName("依代號查詢全部、日期區間與最近幾筆")
    void queries_useStockId() {
        LocalDate from = LocalDate.of(2026, 1, 1), to = LocalDate.of(2026, 1, 31);
        when(stockRepository.findBySymbol("2330")).thenReturn(Mono.just(Stock.builder().id(1L).build()));
        when(stockPriceRepository.findByStockIdOrderByTradeDateDesc(1L)).thenReturn(Flux.just(price));
        when(stockPriceRepository.findByStockIdAndTradeDateBetweenOrderByTradeDate(1L, from, to)).thenReturn(Flux.just(price));
        when(stockPriceRepository.findLatestPrices(1L, 5)).thenReturn(Flux.just(price));

        StepVerifier.create(stockPriceService.getPricesBySymbol("2330")).expectNext(price).verifyComplete();
        StepVerifier.create(stockPriceService.getPricesBySymbolAndDateRange("2330", from, to)).expectNext(price).verifyComplete();
        StepVerifier.create(stockPriceService.getLatestPrices("2330", 5)).expectNext(price).verifyComplete();
    }

    @Test
    @DisplayName("新增與刪除")
    void createAndDelete_callRepository() {
        when(stockPriceRepository.save(price)).thenReturn(Mono.just(price));
        when(stockPriceRepository.deleteById(9L)).thenReturn(Mono.empty());

        StepVerifier.create(stockPriceService.createPrice(price)).expectNext(price).verifyComplete();
        StepVerifier.create(stockPriceService.deletePrice(9L)).verifyComplete();
        verify(stockPriceRepository).deleteById(9L);
    }

    @Test
    @DisplayName("更新時使用網址上的 ID")
    void updatePrice_existing_usesPathId() {
        when(stockPriceRepository.findById(9L)).thenReturn(Mono.just(price));
        when(stockPriceRepository.save(any())).thenAnswer(call -> Mono.just(call.getArgument(0)));

        StepVerifier.create(stockPriceService.updatePrice(9L, StockPrice.builder().id(1L).build()))
                .assertNext(saved -> assertThat(saved.getId()).isEqualTo(9L)).verifyComplete();
    }

    @Test
    @DisplayName("更新不存在的資料時不會新增")
    void updatePrice_missing_savesNothing() {
        when(stockPriceRepository.findById(404L)).thenReturn(Mono.empty());

        StepVerifier.create(stockPriceService.updatePrice(404L, price)).verifyComplete();
        verify(stockPriceRepository, never()).save(any());
    }
}
