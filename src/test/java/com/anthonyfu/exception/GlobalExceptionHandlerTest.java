package com.anthonyfu.exception;

import java.util.NoSuchElementException;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.anthonyfu.support.ControllerTestClient;

import reactor.core.publisher.Mono;

@DisplayName("GlobalExceptionHandler：錯誤回應格式")
class GlobalExceptionHandlerTest {

    @RestController
    static class FailingController {
        private final Exception error;

        FailingController(Exception error) {
            this.error = error;
        }

        @GetMapping("/fail")
        Mono<String> fail() {
            return Mono.error(error);
        }
    }

    static Stream<Arguments> errors() {
        return Stream.of(
                Arguments.of(new ResponseStatusException(HttpStatus.FORBIDDEN, "沒有權限"), 403, "沒有權限"),
                Arguments.of(new ResponseStatusException(HttpStatus.NOT_FOUND), 404, "Not Found"),
                Arguments.of(new IllegalArgumentException("格式不正確"), 400, "格式不正確"),
                Arguments.of(new NoSuchElementException("找不到"), 404, "找不到"),
                Arguments.of(new DataIntegrityViolationException("duplicate key uq_orders"), 409, "資料衝突，請確認輸入內容"),
                Arguments.of(new IllegalStateException("password=secret"), 500, "系統發生非預期錯誤"));
    }

    @ParameterizedTest(name = "{0} → {1}")
    @MethodSource("errors")
    @DisplayName("例外轉成對應的狀態碼，不洩漏內部細節")
    void handle_mapsToStatusAndMessage(Exception error, int status, String message) {
        ControllerTestClient.of(new FailingController(error), null).get().uri("/fail").exchange()
                .expectStatus().isEqualTo(status)
                .expectBody()
                .jsonPath("$.status").isEqualTo(status)
                .jsonPath("$.message").isEqualTo(message)
                .jsonPath("$.path").isEqualTo("/fail");
    }
}
