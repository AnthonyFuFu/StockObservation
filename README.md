<div align="center">

# 📈 Stock Observation（股票觀測與直播平台）

**以 Spring WebFlux 打造的全反應式投資學習平台：看盤、專家介紹、訂閱直播、付費課程，以及 Thymeleaf 管理後台**

[![CI](https://github.com/AnthonyFuFu/StockObservation/actions/workflows/ci.yml/badge.svg)](https://github.com/AnthonyFuFu/StockObservation/actions/workflows/ci.yml)
[![Java](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.1-6DB33F?logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![WebFlux](https://img.shields.io/badge/WebFlux-Reactive-6DB33F?logo=spring&logoColor=white)](https://docs.spring.io/spring-framework/reference/web/webflux.html)
[![R2DBC](https://img.shields.io/badge/R2DBC-PostgreSQL_|_H2-4169E1?logo=postgresql&logoColor=white)](https://r2dbc.io/)
[![MediaMTX](https://img.shields.io/badge/MediaMTX-RTMP_|_HLS_|_WebRTC-E34F26)](https://github.com/bluenviron/mediamtx)
[![Docker](https://img.shields.io/badge/GHCR-Docker_Image-2496ED?logo=docker&logoColor=white)](https://github.com/AnthonyFuFu/StockObservation/pkgs/container/stockobservation)

[功能特色](#-功能特色) ・
[技術亮點](#-技術亮點) ・
[架構](#-架構) ・
[API 一覽](#-api-一覽) ・
[快速開始](#-快速開始) ・
[直播操作](#-直播操作) ・
[CI / CD](#-ci--cd)

</div>

---

## ✨ 功能特色

| | 功能 | 說明 |
|:---:|---|---|
| 🖥️ | **看盤工作台** | 大盤與漲跌家數、自選與排行、K 線與均線、同產業比較、產業熱力圖，換股不換頁 |
| 📊 | **股票資料** | 台股（TWSE / TPEx）與美股（Finnhub）即時報價、歷史股價、漲跌幅排行、熱門標的 |
| 🕯️ | **K 線圖** | TradingView Lightweight Charts 蠟燭圖、成交量與走勢圖，台股、美股共用同一套 `StockCandleProvider` 介面 |
| 👤 | **專家與訂閱** | 介紹影片、資歷與專長；訂閱後才能觀看該專家的直播與聊天室 |
| 🎓 | **付費課程** | 課程單元可設定試看；下單後由管理員確認收款，才會開通影片（目前沒有串接線上金流） |
| 🛠️ | **管理後台** | 營運總覽、訂單、會員、專家、課程、影片、股票資料與即時直播監看 |
| 🧑‍🏫 | **專家自助後台** | 專家自己管理介紹、課程、影片、預告與回放，只能動自己的內容；課程上架由管理員決定 |
| 📐 | **技術指標與基本面** | 均線、RSI、KD、MACD、布林通道由日 K 計算；本益比、財報、營收與股利來自證交所與櫃買中心的公開資料（上櫃沒有股利） |
| 🔔 | **自選股與到價提醒** | 登入後存在帳號，換裝置也看得到；每 30 分鐘以最近的收盤價比對，達到時在頁首通知 |
| 📈 | **課程進度與評價** | 影片看完自動標記，下次從沒看完的單元開始；付款開通的學員可以評分與留言 |
| 🏷️ | **概念股分類** | AI、半導體等分類與股票的多對多關聯，可雙向查詢 |
| 📥 | **一鍵匯入全台股** | 從 TWSE 開放資料匯入上市 + 上櫃全部股票基本資料（約 30 ~ 60 秒） |
| 🔴 | **瀏覽器直播** | 不用裝 OBS：瀏覽器分享**螢幕或鏡頭**，以 **WebRTC（WHIP）** 推流到 MediaMTX；也支援 OBS / FFmpeg 以 RTMP 推流 |
| 📺 | **直播觀看** | 後端代理 HLS（`.m3u8` + 分段檔），前端以 hls.js 播放；直播間管理（開台 / 列表 / 關台） |
| 📅 | **直播預告與回放** | 預告顯示在首頁、直播與專家頁；直播結束後自動取回 MediaMTX 的錄影，開放給訂閱者 |
| 💬 | **直播聊天室** | WebSocket 依房間分組廣播，並統計即時觀看人數 |
| 🎬 | **影片點播** | 支援 HTTP **Range** 請求（可拖曳進度條），本地檔案與遠端 URL 皆可串流；後台上傳、刪除影片 |
| ⚡ | **即時報價推播** | `/ws/quotes` 每秒推送報價（目前為模擬資料） |

## 🧠 技術亮點

| 主題 | 做法 |
|------|------|
| **全反應式** | WebFlux + Netty，Controller、Service、Repository 全程回傳 `Mono` / `Flux`，不阻塞執行緒 |
| **Thymeleaf + WebFlux** | 後台由伺服器產生 HTML；直播監看以 SSE 推送重新產生的片段，瀏覽器直接換上 |
| **Spring Security** | 反應式安全鏈：角色權限、BCrypt、CSRF、CSP、登入次數限制；停用帳號或改密碼會立即失效 |
| **R2DBC** | Spring Data R2DBC 非阻塞存取 PostgreSQL；開發可切換 H2；實體繼承 `Auditable` 自動填入建立 / 更新時間 |
| **泛型 CRUD** | `AbstractReactiveCrudService<T, ID, R>` 抽出共用的增刪改查，各 Service 只寫自己的業務邏輯 |
| **WebClient** | 非阻塞呼叫 Finnhub、TWSE API，以及代理遠端影片的 Range 請求 |
| **多房間聊天室** | 每個房間一個 `Sinks.Many`（multicast），最後一人離開時自動移除房間 |
| **Range 串流** | 自寫 `RangeRequest` 解析 `Range` 標頭，回傳 `206 Partial Content` 與 `Content-Range` |
| **策略模式** | `MarketService` 依股票選擇加權指數、上市（`TwseService`）或上櫃（`TpexService`）的 `StockCandleProvider`，快取與合併月份的流程共用 |
| **AOP 日誌** | `LoggingAspect` 以 `@Around` 記錄所有 Service 方法的執行耗時 |
| **統一例外處理** | `GlobalExceptionHandler` 將參數錯誤、查無資料、資料衝突轉成一致的錯誤格式與狀態碼 |
| **日誌分流** | Console 只顯示 `INFO`；SQL 與方法耗時等 `DEBUG` 寫入 `logs/stock-observation.log` |

## 🏗️ 架構

```mermaid
flowchart LR
    B["瀏覽器<br>ES Modules + Lightweight Charts + hls.js"] -->|"REST / WebSocket"| APP["Spring WebFlux<br>Netty :8080"]
    APP -->|"R2DBC"| DB[("PostgreSQL / H2")]
    APP -->|"WebClient"| EXT["Finnhub ・ TWSE / TPEx"]
    APP -->|"代理 HLS"| MTX["MediaMTX"]
    PUB["瀏覽器 WebRTC ・ OBS / FFmpeg RTMP"] -->|"推流"| MTX
```

### 直播流程

```mermaid
sequenceDiagram
    participant S as 主播（瀏覽器 / OBS）
    participant M as MediaMTX
    participant A as Spring WebFlux
    participant V as 觀眾
    S->>M: WebRTC (WHIP) 或 RTMP 推流
    V->>A: GET /api/live/{room}/index.m3u8
    A->>M: 代理 HLS 播放清單與分段
    M-->>A: .m3u8 / .ts
    A-->>V: hls.js 播放
    V->>A: WebSocket /api/ws/chat?roomId=...
    A-->>V: 廣播聊天訊息與觀看人數
```

## 🔌 API 一覽

所有路徑都有 `/api` 前綴（`spring.webflux.base-path`）。

<details>
<summary><b>📈 股票資料</b></summary>

| Controller | 路徑 | 說明 |
|------------|------|------|
| `StockController` | `/stocks` | 股票基本資料 CRUD、漲跌幅排行 |
| `StockPriceController` | `/stocks/{symbol}/prices` | 歷史股價（依區間查詢） |
| `StockQuoteController` | `/quotes` | 即時報價 CRUD、熱門標的 |
| `StockConceptCategoryController` | `/concept-categories` | 概念股分類 |
| `StockConceptRelationController` | `/concept-relations` | 股票 ↔ 概念股分類 |
| `StockImportController` | `/import` | `POST /import/twse` 一鍵匯入全台股；依分類查股票、依股票查分類 |
| `FinnhubController` | `/finnhub` | 美股報價 / K 線 / 公司基本資料 |
| `TwseController` | `/twse` | 台股日成交資訊 / 大盤資訊 / 加權指數 K 線 |

</details>

<details>
<summary><b>👤 會員、專家與課程</b></summary>

| 路徑 | 說明 |
|------|------|
| `/auth/me`、`/auth/register`、`/auth/login`、`/auth/logout` | 登入狀態、註冊、登入、登出 |
| `/mentors`、`/mentors/{id}`、`/mentors/{id}/subscription` | 專家列表、介紹、訂閱（POST）與取消（DELETE） |
| `/courses`、`/courses/{id}`、`/courses/{id}/order` | 課程列表、內容、下單（POST） |
| `/courses/{id}/lessons/{lessonId}/completion`、`/courses/{id}/reviews`、`/courses/{id}/review` | 標記單元完成（PUT／DELETE）、評價列表、自己的評價（PUT／DELETE） |
| `/me` | 我的訂閱、訂單與課程進度 |
| `/me/watchlist`、`/me/watchlist/{symbol}` | 自選股：查詢、加入（PUT）、移除（DELETE） |
| `/me/alerts`、`/me/alerts/{id}`、`/me/alerts/read` | 到價提醒：查詢、新增（POST）、刪除（DELETE）、標記已讀（POST） |
| `/market/overview`、`/market/stocks`、`/market/candles/{symbol}` | 市場概況與產業、看盤列表、日 K（有快取） |
| `/market/indicators/{symbol}`、`/market/fundamentals/{symbol}` | 技術指標、基本面 |

寫入動作要在 `X-XSRF-TOKEN` 標頭帶上 `XSRF-TOKEN` Cookie 的值；股票、報價、概念股與匯入的寫入限管理員。

</details>

<details>
<summary><b>🔴 直播與 🎬 影片</b></summary>

| Controller | 路徑 | 說明 |
|------------|------|------|
| `LiveRoomController` | `/rooms` | 開台、直播間列表、查詢、關台 |
| `LiveStreamController` | `/live/{roomId}/index.m3u8` | 代理 MediaMTX 的 HLS 播放清單與分段 |
| `ScheduleController` | `/schedules` | 即將開播的預告，可加 `?mentorId=` |
| `ReplayController` | `/replays`、`/replays/{id}` | 直播回放；影片網址只給訂閱者 |
| `VideoController` | `/video/list`、`/video/info/{file}` | 影片清單與中繼資料 |
| `VideoStreamController` | `/video/local/{file}`、`/video/remote?url=` | Range 串流本地 / 遠端影片（課程影片需購買；遠端限管理員） |
| `VideoAdminController` | `/video/admin` | 上傳（multipart）、刪除影片 |

| WebSocket | 說明 |
|-----------|------|
| `/ws/chat?roomId={roomId}` | 直播聊天室 |
| `/ws/quotes` | 即時報價推播 |

</details>

## 🚀 快速開始

### 環境需求

- JDK 21
- PostgreSQL 16（或使用內建 H2 做本地測試）
- 直播功能需要：[MediaMTX](https://github.com/bluenviron/mediamtx/releases)；以 RTMP 推流時另需 [FFmpeg](https://ffmpeg.org/)

### 1. 建立資料庫

只有一份 [`stockdb.sql`](stockdb.sql)，會依序建立資料表、匯入全台股清單、寫入示範資料：

```bash
createdb -U postgres stockdb
psql -U postgres -d stockdb -v ON_ERROR_STOP=1 -f stockdb.sql
```

- 可以重複執行，已經有的資料會保留；舊版資料庫也執行同一份檔案即可補齊欄位與資料表。
- 示範會員是 `demo01`～`demo05`，密碼 `demo1234`；專家、課程、訂單都是虛構的，正式開放前請在後台刪除。

### 2. 設定

設定集中在 [`application.yml`](src/main/resources/application.yml)：

| 設定 | 說明 |
|------|------|
| `spring.r2dbc.*` | 資料庫連線 |
| `finnhub.api-key` | [Finnhub](https://finnhub.io/) API 金鑰（建議改用環境變數 `FINNHUB_API_KEY`） |
| `app.video.upload-dir` | 影片上傳目錄 |
| `APP_ADMIN_USERNAME`、`APP_ADMIN_PASSWORD` | 第一次啟動時建立的後台管理員（環境變數，密碼至少 12 碼）；已有管理員時不使用 |
| `AdminAccountInitializer` 的 `admin` | 展示用的超級帳號，啟動時自動建立，密碼寫在程式裡；正式開放使用前要刪掉程式與資料庫裡的帳號 |
| `app.mediamtx.hls-url` | MediaMTX 的 HLS 位址，預設 `http://localhost:8888` |
| `app.mediamtx.webrtc-url` | MediaMTX 的 WebRTC（WHIP）位址，預設 `http://localhost:8889` |
| `app.mediamtx.playback-url` | MediaMTX 取回錄影的位址，預設 `http://localhost:9996` |

### 3. 啟動

```bash
./mvnw spring-boot:run          # Windows：.\mvnw.cmd spring-boot:run
```

| 頁面 | 網址 |
|------|------|
| 首頁 | http://localhost:8080/api/index.html |
| 股票 | http://localhost:8080/api/stock/index.html |
| 直播大廳 | http://localhost:8080/api/live/index.html |
| 開直播（後台） | http://localhost:8080/api/admin/broadcast |
| 觀看直播 | http://localhost:8080/api/live/watch.html?room=room001 |
| 專家 | http://localhost:8080/api/mentor/index.html |
| 課程 | http://localhost:8080/api/course/index.html |
| 管理後台 | http://localhost:8080/api/admin |

## 🔴 直播操作

1. **啟動 MediaMTX**（[下載](https://github.com/bluenviron/mediamtx/releases)）

   ```text
   INF [RTMP] listener opened on :1935     # RTMP 推流入口
   INF [HLS] listener opened on :8888      # HLS 播放出口
   INF [WebRTC] listener opened on :8889   # WebRTC 推流 / 低延遲播放
   ```

   直播用預設設定即可。網頁的推流與觀看都由後端轉送給 MediaMTX，不必另外設定網址。

   要保留**回放**時，啟動前在 `mediamtx.yml` 開啟錄影（沒有開啟時直播仍然正常，只是不會產生回放）：

   ```yaml
   playback: yes
   pathDefaults:
     record: yes
     recordSegmentDuration: 12h   # 一場直播存成一個檔案
   ```

2. **推流**（擇一）

   - **瀏覽器直播**：到後台把會員角色改為「專家」並連結專家資料，登入後台的「開直播」，選擇分享螢幕或鏡頭（可加麥克風）即可開台
   - **FFmpeg 循環推送影片**：

   ```bash
   ffmpeg -re -stream_loop -1 -i src/main/resources/videos/sample.mp4 -c copy -f flv rtmp://localhost:1935/room001
   ```

3. **觀看**：先開台（建立直播間），訂閱該專家的會員即可開啟 `watch.html?room=room001`

### 影片點播範例

```text
http://localhost:8080/api/video/local/sample.mp4
```

## 🧪 測試與覆蓋率

使用 JUnit 5、Mockito、AssertJ、WebTestClient 與 StepVerifier。大部分測試不需要資料庫；標示 `@DataR2dbcTest` 或 `@SpringBootTest` 的測試（權限、訂閱、回放、提醒、課程進度與專家自助後台）需要已載入 `stockdb.sql` 的 PostgreSQL，測試資料會在結束後清除。

```bash
./mvnw verify
```

| 看覆蓋率的地方 | 說明 |
|------|------|
| `target/site/jacoco/index.html` | 在本機執行後用瀏覽器開啟，可以點進每個類別看哪幾行沒有測到 |
| GitHub → Actions → 該次執行 → Summary | 每次 push 自動列出，完整報告可在頁面下方的 `coverage-report` 下載 |

核心類別清單與 70% 門檻設定在 `pom.xml` 的 `jacoco-maven-plugin`。

## 🔄 CI / CD

push 時 [GitHub Actions](.github/workflows/ci.yml) 會：

1. 啟動 PostgreSQL 16 服務容器並載入資料表
2. `./mvnw verify` 執行測試並計算覆蓋率，核心 API 低於 70% 時建置失敗
3. `./mvnw package` 打包
4. 建置 Docker 映像（`eclipse-temurin:21-jre-alpine`）並推送到 **GitHub Container Registry**

```bash
docker run -p 8080:8080 ghcr.io/anthonyfufu/stockobservation:1.0.1
```

## 📂 專案結構

```text
src/main/java/com/anthonyfu/
├── controller/     # 股票、Finnhub、TWSE、直播間、HLS 代理、影片
├── service/        # 業務邏輯；AbstractReactiveCrudService、StockCandleProvider
├── repository/     # R2DBC Repository
├── handler/        # WebSocket：ChatWebSocketHandler、StockQuoteWebSocketHandler
├── model/          # entity、finnhub、twse 回應模型
├── config/         # R2DBC、WebClient、WebSocket、Spring Security 設定
├── security/       # 登入使用者、登入次數限制、管理員初始化
├── aspect/         # LoggingAspect（方法耗時）
├── exception/      # GlobalExceptionHandler
└── common/         # RangeRequest、MediaTypeResolver
src/main/resources/
├── static/         # 前台頁面：stock、mentor、live、course、account
├── templates/      # 管理後台（Thymeleaf）
├── videos/         # 範例影片
├── application.yml
└── logback-spring.xml
```
