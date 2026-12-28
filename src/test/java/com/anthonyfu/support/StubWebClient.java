package com.anthonyfu.support;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;

import reactor.core.publisher.Mono;

/** 不連線到外部網站的 WebClient：依請求回傳準備好的內容，並記下收到的請求 */
public final class StubWebClient {

    public final List<ClientRequest> requests = new CopyOnWriteArrayList<>();
    public final WebClient client;

    public StubWebClient(Function<ClientRequest, ClientResponse> responder) {
        client = WebClient.builder().exchangeFunction(request -> {
            requests.add(request);
            return Mono.fromSupplier(() -> responder.apply(request));
        }).build();
    }

    public static ClientResponse json(String body) {
        return ClientResponse.create(HttpStatus.OK).header("Content-Type", "application/json").body(body).build();
    }

    public static ClientResponse error() {
        return ClientResponse.create(HttpStatus.SERVICE_UNAVAILABLE).build();
    }
}
