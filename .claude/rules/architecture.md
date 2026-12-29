# 系統設計：分層與非阻塞

| 層 | 位置 | 負責 | 不可以 |
| --- | --- | --- | --- |
| 入口 | `controller/` | 路徑、輸入檢查、回應格式 | 寫商業規則 |
| 規則 | `service/` | 商業規則、權限、快取、外部資料 | 組 HTML |
| 資料 | `repository/` | R2DBC 查詢 | 判斷權限 |
| 安全 | `security/`、`config/SecurityConfig` | 登入、路徑權限 | 商業規則 |

- 每個外部資料來源（證交所、櫃買、Finnhub）各有自己的 Service，把對方的格式轉成本專案的型別，其他地方不直接呼叫。
- 對外查詢要有逾時、快取與失敗處理；失敗的結果不快取，成功的空清單只短暫快取。參考 `MarketService.cached`。
- 快取要有到期時間與數量上限，避免記憶體一直增加。
- 跨功能的後續處理用事件（例如 `LiveRoomClosed`），發送的一方不需要知道誰在處理。
- 直播間狀態存在記憶體，只適用單一實例。要增加實例之前，必須先改為共用儲存。
- SSE 與 WebSocket 要在使用者離開時釋放資源，慢的使用者不能影響其他人。

## 本專案的做法

- 全程回傳 `Mono`／`Flux`，請求流程中不能 `block()`；會阻塞的檔案操作放到 `Schedulers.boundedElastic()`。
- `Mono<Void>` 不會發出元素，後面接 `map`、`flatMap` 不會執行；要接續用 `then`、`thenReturn`。
- **新增寫入 API 要在 `SecurityConfig` 開放**，沒列出的寫入一律拒絕；`GET` 則預設公開，需要登入的要另外限制。
- 專家只能管理自己的內容：後台每個動作都要經過 `MentorScopeService`。訂閱與購買權限由 `AccessService` 判斷，不要只在畫面隱藏。
- 錯誤丟 `ResponseStatusException` 等例外，由 `GlobalExceptionHandler` 統一轉成回應。
- 設計模式只在真的有多種做法時使用（例如 `StockCandleProvider`），不要預先抽象。
