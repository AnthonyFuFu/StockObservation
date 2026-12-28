package com.anthonyfu.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.anthonyfu.model.entity.StockQuote;
import com.anthonyfu.repository.StockQuoteRepository;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
@DisplayName("StockQuoteService：即時報價")
class StockQuoteServiceTest {

    private final StockQuote quote = StockQuote.builder().id(5L).stockId(1L).build();

    @Mock
    private StockQuoteRepository stockQuoteRepository;

    @InjectMocks
    private StockQuoteService stockQuoteService;

    @Test
    @DisplayName("依代號、股票 ID、漲跌幅與產業查詢")
    void queries_returnRepositoryData() {
        when(stockQuoteRepository.findByStockSymbol("2330")).thenReturn(Mono.just(quote));
        when(stockQuoteRepository.findByStockId(1L)).thenReturn(Mono.just(quote));
        when(stockQuoteRepository.findTopMovers(10)).thenReturn(Flux.just(quote));
        when(stockQuoteRepository.findQuotesBySector("半導體業")).thenReturn(Flux.just(quote));

        StepVerifier.create(stockQuoteService.getQuoteBySymbol("2330")).expectNext(quote).verifyComplete();
        StepVerifier.create(stockQuoteService.getQuoteByStockId(1L)).expectNext(quote).verifyComplete();
        StepVerifier.create(stockQuoteService.getTopMovers(10)).expectNext(quote).verifyComplete();
        StepVerifier.create(stockQuoteService.getQuotesBySector("半導體業")).expectNext(quote).verifyComplete();
    }

    @Test
    @DisplayName("新增、更新與刪除")
    void write_callsRepository() {
        when(stockQuoteRepository.save(any())).thenAnswer(call -> Mono.just(call.getArgument(0)));
        when(stockQuoteRepository.findById(5L)).thenReturn(Mono.just(quote));
        when(stockQuoteRepository.deleteById(5L)).thenReturn(Mono.empty());

        StepVerifier.create(stockQuoteService.createQuote(quote)).expectNext(quote).verifyComplete();
        StepVerifier.create(stockQuoteService.updateQuote(5L, new StockQuote()))
                .assertNext(saved -> assertThat(saved.getId()).isEqualTo(5L)).verifyComplete();
        StepVerifier.create(stockQuoteService.deleteQuote(5L)).verifyComplete();
        verify(stockQuoteRepository).deleteById(5L);
    }
}
