package com.anthonyfu.controller.admin;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ServerWebExchange;

import com.anthonyfu.repository.StockRepository;
import com.anthonyfu.service.TwseStockImportService;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

/** 股票基本資料：查詢與重新匯入 */
@Controller
@RequiredArgsConstructor
@RequestMapping("/admin/stocks")
public class AdminStockController {

    private final StockRepository stockRepository;
    private final TwseStockImportService importService;

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String q, Model model) {
        model.addAttribute("q", q);
        model.addAttribute("total", stockRepository.count());
        model.addAttribute("stocks", stockRepository.search(q.trim(), 100));
        return "admin/stocks";
    }

    /** 從證交所匯入上市、上櫃基本資料，約需 30 到 60 秒 */
    @PostMapping("/import")
    public Mono<String> importAll(ServerWebExchange exchange) {
        return importService.importAll()
                .flatMap(r -> Flash.done(exchange, "/admin/stocks", "匯入完成，共 " + r.total() + " 筆"))
                .onErrorResume(e -> Flash.failed(exchange, "/admin/stocks", "匯入失敗，請稍後再試"));
    }
}
