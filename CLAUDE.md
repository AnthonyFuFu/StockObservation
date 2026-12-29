# 股票觀察 StockObservation

投資學習平台：看盤、專家訂閱直播、付費課程。Java 21、Spring Boot 4 WebFlux、R2DBC PostgreSQL；前台是 `static/` 的原生 ES Modules，後台是 `templates/admin/` 的 Thymeleaf。功能、API 與直播架設見 `README.md`。

## 指令

- 啟動：`./mvnw spring-boot:run`，首頁 http://localhost:8080/api/index.html
- 單一測試類別：`./mvnw test -Dtest=MarketServiceTest`
- 完成前必跑：`./mvnw verify`（測試加覆蓋率門檻，CI 跑同一個指令）
- Linux、macOS 第一次先 `chmod +x mvnw`；Windows 用 `mvnw.cmd`
- `@DataR2dbcTest`、`@SpringBootTest` 的測試需要本機 PostgreSQL，且已載入 `stockdb.sql`

## 必須遵守

- **先問再做**：push、部署、修改正式資料庫，每次都要使用者同意；上一次的同意不能沿用。
- **拉下來就要能跑**：這是面試展示專案。不要移除 `application.yml` 的開發用密碼與金鑰、展示帳號、`StockData.java` 或範例影片，也不要改成必須先設環境變數；要動先問。
- 正式環境的密碼與金鑰不能寫進 Git，也不要顯示在輸出裡。
- 示範或模擬的資料要標示清楚，不能寫成真實行情或真人評價。`/ws/quotes` 目前就是模擬資料。

## 程式慣例

- 全程回傳 `Mono`／`Flux`，請求流程中不能 `block()`；會阻塞的檔案操作放到 `Schedulers.boundedElastic()`。
- `Mono<Void>` 不會發出元素，後面接 `map`、`flatMap` 不會執行；要接續用 `then`、`thenReturn`。
- **新增寫入 API 要在 `SecurityConfig` 開放**，沒列出的寫入一律拒絕；`GET` 則預設公開，需要登入的要另外限制。
- 專家只能管理自己的內容：後台每個動作都要經過 `MentorScopeService`。訂閱與購買權限由 `AccessService` 判斷，不要只在畫面隱藏。
- 錯誤丟 `ResponseStatusException` 等例外，由 `GlobalExceptionHandler` 統一轉成回應。
- 設計模式只在真的有多種做法時使用（例如 `StockCandleProvider`），不要預先抽象。

## 前台與後台

- 所有網址都有 `/api` 前綴：前台用 `common/site.js` 的 `API` 與 `api()`，Thymeleaf 用 `@{/admin/...}`。
- 畫面一律用 `site.js` 的 `html` 樣板與 `render`，會自動跳脫；不要自己串 HTML 字串。
- CSP 禁止行內 `<script>` 與 `onclick`；第三方程式放在 `static/vendor/`，不用 CDN。
- 前台是黑金輕奢，後台是淺色的管理風格，不要混用；介面不使用 emoji。
- 改畫面要在 1440、768、375 寬度各看一次，確認對齊且沒有橫向捲動。

## 資料庫

- 只有一份 `stockdb.sql`，建表、升級、示範資料都寫在裡面，不另開檔案。
- 必須能重複執行而且不破壞既有資料：用 `CREATE TABLE IF NOT EXISTS`、`ADD COLUMN IF NOT EXISTS`、`ON CONFLICT`。
- 程式不會自動建表；正式站要先更新資料庫，再部署新版。

## 測試

- 新增核心類別時，加進 `pom.xml` 的 JaCoCo 清單（行覆蓋率至少 70%）。
- 需要資料庫的測試用 `DatabaseFixture`，名稱以 `test_` 開頭，才會被清除。

## 發布

push 到 `master` 後，CI 會測試並建立版本 tag `1.0.N`；正式站由 `ApplicationDelivery` 專案的 `scripts/release.sh stock-observation 1.0.N` 部署。重新部署會中斷進行中的直播，並清掉還沒存成回放的錄影。
