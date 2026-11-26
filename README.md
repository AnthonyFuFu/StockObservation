<div align="center">

# 📈 Stock Observation（股票觀測與直播平台）

**以 Spring WebFlux 打造的全反應式平台：台股 / 美股行情、概念股分類、瀏覽器直播與影片串流**

[![CI](https://github.com/AnthonyFuFu/stock-observation/actions/workflows/ci.yml/badge.svg)](https://github.com/AnthonyFuFu/stock-observation/actions/workflows/ci.yml)
[![Java](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.1-6DB33F?logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![WebFlux](https://img.shields.io/badge/WebFlux-Reactive-6DB33F?logo=spring&logoColor=white)](https://docs.spring.io/spring-framework/reference/web/webflux.html)
[![R2DBC](https://img.shields.io/badge/R2DBC-PostgreSQL_|_H2-4169E1?logo=postgresql&logoColor=white)](https://r2dbc.io/)
[![MediaMTX](https://img.shields.io/badge/MediaMTX-RTMP_|_HLS_|_WebRTC-E34F26)](https://github.com/bluenviron/mediamtx)
[![Docker](https://img.shields.io/badge/GHCR-Docker_Image-2496ED?logo=docker&logoColor=white)](https://github.com/AnthonyFuFu/stock-observation/pkgs/container/stock-observation)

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
| 📊 | **股票資料** | 台股（TWSE / TPEx）與美股（Finnhub）即時報價、歷史股價、漲跌幅排行、熱門標的 |
| 🕯️ | **K 線圖** | ApexCharts 蠟燭圖與走勢面積圖，台股、美股共用同一套 `StockCandleProvider` 介面 |
| 🏷️ | **概念股分類** | AI、半導體等分類與股票的多對多關聯，可雙向查詢 |
| 📥 | **一鍵匯入全台股** | 從 TWSE 開放資料匯入上市 + 上櫃全部股票基本資料（約 30 ~ 60 秒） |
| 🔴 | **瀏覽器直播** | 不用裝 OBS：瀏覽器分享**螢幕或鏡頭**，以 **WebRTC（WHIP）** 推流到 MediaMTX；也支援 OBS / FFmpeg 以 RTMP 推流 |
| 📺 | **直播觀看** | 後端代理 HLS（`.m3u8` + 分段檔），前端以 hls.js 播放；直播間管理（開台 / 列表 / 關台） |
| 💬 | **直播聊天室** | WebSocket 依房間分組廣播，並統計即時觀看人數 |
| 🎬 | **影片點播** | 支援 HTTP **Range** 請求（可拖曳進度條），本地檔案與遠端 URL 皆可串流；後台上傳、刪除影片 |
| ⚡ | **即時報價推播** | `/ws/quotes` 每秒推送報價（目前為模擬資料） |

## 🧠 技術亮點

| 主題 | 做法 |
|------|------|
| **全反應式** | WebFlux + Netty，Controller、Service、Repository 全程回傳 `Mono` / `Flux`，不阻塞執行緒 |
| **R2DBC** | Spring Data R2DBC 非阻塞存取 PostgreSQL；開發可切換 H2；實體繼承 `Auditable` 自動填入建立 / 更新時間 |
| **泛型 CRUD** | `AbstractReactiveCrudService<T, ID, R>` 抽出共用的增刪改查，各 Service 只寫自己的業務邏輯 |
| **WebClient** | 非阻塞呼叫 Finnhub、TWSE API，以及代理遠端影片的 Range 請求 |
| **多房間聊天室** | 每個房間一個 `Sinks.Many`（multicast），最後一人離開時自動移除房間 |
| **Range 串流** | 自寫 `RangeRequest` 解析 `Range` 標頭，回傳 `206 Partial Content` 與 `Content-Range` |
| **策略模式** | `StockCandleProvider` 介面由 `TwseService`、`FinnhubService` 實作，K 線來源可抽換 |
| **AOP 日誌** | `LoggingAspect` 以 `@Around` 記錄所有 Service 方法的執行耗時 |
| **統一例外處理** | `GlobalExceptionHandler` 將參數錯誤、查無資料、資料衝突轉成一致的錯誤格式與狀態碼 |
| **日誌分流** | Console 只顯示 `INFO`；SQL 與方法耗時等 `DEBUG` 寫入 `logs/stock-observation.log` |

## 🏗️ 架構

```mermaid
flowchart LR
    B["瀏覽器<br>Tailwind + ApexCharts + hls.js"] -->|"REST / WebSocket"| APP["Spring WebFlux<br>Netty :8080"]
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
<summary><b>🔴 直播與 🎬 影片</b></summary>

| Controller | 路徑 | 說明 |
|------------|------|------|
| `LiveRoomController` | `/rooms` | 開台、直播間列表、查詢、關台 |
| `LiveStreamController` | `/live/{roomId}/index.m3u8` | 代理 MediaMTX 的 HLS 播放清單與分段 |
| `VideoController` | `/video/list`、`/video/info/{file}` | 影片清單與中繼資料 |
| `VideoStreamController` | `/video/local/{file}`、`/video/remote?url=` | Range 串流本地 / 遠端影片 |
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

依序執行：

| 檔案 | 內容 |
|------|------|
| [`01_DB.sql`](01_DB.sql) | 初始資料表 |
| [`02_DB.sql`](02_DB.sql) | 概念股分類等擴充 |
| [`DB_twse_full.sql`](DB_twse_full.sql) | 全台股資料（也可改用 `POST /api/import/twse` 匯入） |
| [`Video.sql`](Video.sql) | 影片資料表 |

### 2. 設定

設定集中在 [`application.yml`](src/main/resources/application.yml)：

| 設定 | 說明 |
|------|------|
| `spring.r2dbc.*` | 資料庫連線 |
| `finnhub.api-key` | [Finnhub](https://finnhub.io/) API 金鑰（建議改用環境變數 `FINNHUB_API_KEY`） |
| `app.video.upload-dir` | 影片上傳目錄 |

### 3. 啟動

```bash
./mvnw spring-boot:run          # Windows：.\mvnw.cmd spring-boot:run
```

| 頁面 | 網址 |
|------|------|
| 首頁 | http://localhost:8080/api/index.html |
| 股票 | http://localhost:8080/api/stock/index.html |
| 直播大廳 | http://localhost:8080/api/live/index.html |
| 開台（瀏覽器直播） | http://localhost:8080/api/live/broadcast.html |
| 觀看直播 | http://localhost:8080/api/live/watch.html?room=room001 |
| 影片 | http://localhost:8080/api/video/video.html |
| 影片後台 | http://localhost:8080/api/video/video-admin.html |

## 🔴 直播操作

1. **啟動 MediaMTX**（[下載](https://github.com/bluenviron/mediamtx/releases)）

   ```text
   INF [RTMP] listener opened on :1935     # RTMP 推流入口
   INF [HLS] listener opened on :8888      # HLS 播放出口
   INF [WebRTC] listener opened on :8889   # WebRTC 推流 / 低延遲播放
   ```

2. **推流**（擇一）

   - **瀏覽器直播**：開啟 `broadcast.html`，選擇分享螢幕或鏡頭（可加麥克風）即可開台
   - **FFmpeg 循環推送影片**：

   ```bash
   ffmpeg -re -stream_loop -1 -i src/main/resources/videos/sample.mp4 -c copy -f flv rtmp://localhost:1935/room001
   ```

3. **觀看**：開啟 `watch.html?room=room001`

### 影片點播範例

```text
http://localhost:8080/api/video/local/sample.mp4
http://localhost:8080/api/video/remote?url=https://www.w3schools.com/html/mov_bbb.mp4
```

## 🔄 CI / CD

push 時 [GitHub Actions](.github/workflows/ci.yml) 會：

1. 啟動 PostgreSQL 16 服務容器並載入資料表
2. `./mvnw test` 執行測試
3. `./mvnw package` 打包
4. 建置 Docker 映像（`eclipse-temurin:21-jre-alpine`）並推送到 **GitHub Container Registry**

```bash
docker run -p 8080:8080 ghcr.io/anthonyfufu/stock-observation:latest
```

## 📂 專案結構

```text
src/main/java/com/anthonyfu/
├── controller/     # 股票、Finnhub、TWSE、直播間、HLS 代理、影片
├── service/        # 業務邏輯；AbstractReactiveCrudService、StockCandleProvider
├── repository/     # R2DBC Repository
├── handler/        # WebSocket：ChatWebSocketHandler、StockQuoteWebSocketHandler
├── model/          # entity、finnhub、twse 回應模型
├── config/         # R2DBC、WebClient、WebSocket 設定
├── aspect/         # LoggingAspect（方法耗時）
├── exception/      # GlobalExceptionHandler
└── common/         # RangeRequest、MediaTypeResolver
src/main/resources/
├── static/         # 前端頁面：stock、live、video（Tailwind CSS）
├── videos/         # 範例影片
├── application.yml
└── logback-spring.xml
```
