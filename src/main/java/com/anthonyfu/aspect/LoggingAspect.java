package com.anthonyfu.aspect;

import java.util.NoSuchElementException;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * 統一紀錄 service 方法的執行時間與例外，取代原本散落各處的手動 log/println。
 *
 * WebFlux 的方法多半回傳 Mono/Flux，proceed() 當下並不會真正執行方法內容，
 * 因此耗時必須掛在回傳的 Publisher 完成／出錯的時間點量測，而非 proceed() 呼叫本身。
 */
@Slf4j
@Aspect
@Component
public class LoggingAspect {

    @Around("within(com.anthonyfu.service..*)")
    public Object logExecutionTime(ProceedingJoinPoint joinPoint) throws Throwable {
        String signature = joinPoint.getSignature().toShortString();
        long start = System.nanoTime();
        Object result = joinPoint.proceed();

        if (result instanceof Mono<?> mono) {
            return mono
                    .doOnSuccess(v -> logSuccess(signature, start))
                    .doOnError(e -> logError(signature, start, e));
        }
        if (result instanceof Flux<?> flux) {
            return flux
                    .doOnComplete(() -> logSuccess(signature, start))
                    .doOnError(e -> logError(signature, start, e));
        }

        // 非 reactive 回傳型別，直接量測同步呼叫耗時
        logSuccess(signature, start);
        return result;
    }

    private void logSuccess(String signature, long startNanos) {
        log.debug("{} 執行完成，耗時 {} ms", signature, elapsedMs(startNanos));
    }

    private void logError(String signature, long startNanos, Throwable e) {
        if (isExpected(e)) log.debug("{} 未完成，耗時 {} ms：{}", signature, elapsedMs(startNanos), e.getMessage());
        else log.error("{} 執行失敗，耗時 {} ms", signature, elapsedMs(startNanos), e);
    }

    /** 找不到資料、輸入錯誤等會回覆 4xx 的情況，不是系統故障 */
    private boolean isExpected(Throwable e) {
        return e instanceof NoSuchElementException || e instanceof IllegalArgumentException || e instanceof DataIntegrityViolationException
                || e instanceof ResponseStatusException status && status.getStatusCode().is4xxClientError();
    }

    private long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }
}
