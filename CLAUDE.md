# 股票觀察 StockObservation

投資學習平台：看盤、專家訂閱直播、付費課程。Java 21、Spring Boot 4 WebFlux、R2DBC PostgreSQL；前台是 `static/` 的原生 ES Modules，後台是 `templates/admin/` 的 Thymeleaf。功能、API 與直播架設見 `README.md`。

## 開發憲法

- Controller 只處理 HTTP，Service 負責規則，Repository 只存取資料。一個類別只做其中一件事。
- 請求流程全程非阻塞；任何外部資料來源都可能變慢或失敗，畫面仍要能使用。
- 前台是多頁網站（MPA）加原生 ES Modules，後台是 Thymeleaf 伺服器渲染；不引入前端框架與打包工具。
- 行情與投資內容必須標示來源與時間，不能把模擬或過期資料當成即時資料。
- 每個會讀取資料的畫面都要處理四種狀態：載入中、沒有資料、失敗、成功。四種都要實際看過。
- 規範互相衝突時的順序：安全與資料正確、使用者能不能用（含無障礙）、效能、寫法一致。
- 先用最簡單的做法。同樣的東西出現第二次才抽共用，真的有多種做法才用設計模式。
- 新寫的程式必須符合規範。各份規範最後的「尚未達到」是舊程式的落差：改到那裡時提出來，由使用者決定要不要一起改；補好後刪掉那一行。

各主題的規範，改到相關檔案時會自動載入；設計新功能前，先讀相關的幾份：

- `.claude/rules/architecture.md`：系統設計：分層與非阻塞
- `.claude/rules/api-design.md`：API 設計
- `.claude/rules/data-access.md`：資料存取與資料庫
- `.claude/rules/error-handling.md`：錯誤邊界與錯誤處理
- `.claude/rules/security.md`：安全設計
- `.claude/rules/frontend.md`：前台與後台：版型、元件與渲染方式
- `.claude/rules/ui-quality.md`：響應式設計與無障礙設計
- `.claude/rules/seo.md`：SEO 與 Meta 管理
- `.claude/rules/testing.md`：測試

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

## 發布

push 到 `master` 後，CI 會測試並建立版本 tag `1.0.N`；正式站由 `ApplicationDelivery` 專案的 `scripts/release.sh stock-observation 1.0.N` 部署。重新部署會中斷進行中的直播，並清掉還沒存成回放的錄影。
