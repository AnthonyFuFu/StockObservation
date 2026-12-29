---
paths:
  - "src/main/resources/static/**"
  - "src/main/resources/templates/**"
---

# 前台與後台：版型、元件與渲染方式

- 版型：前台的頁首頁尾由 `common/site.js` 產生，頁面只留 `<header class="site-head">` 與 `<footer class="site-foot">`；後台用 `templates/admin/layout.html` 的 `page` fragment。頁面不能複製一份。
- 元件：兩頁以上使用的卡片寫成 `site.js` 的樣板函式（例如 `courseCard`），輸入資料、輸出 `html`，不查詢後端。
- 程式碼分割：每頁一個 JS 與 CSS，只 import 需要的內容。圖表、播放器只在使用的頁面載入，不放進 `site.js`。
- 狀態：登入者用 `me`；單頁狀態放該頁模組的變數，改變後呼叫對應的 `paint` 或 `render` 函式，不直接改零散的 DOM。股票代號、分頁這類可分享的狀態放網址。
- 重新產生 HTML 會清掉焦點與輸入中的文字，只更新有變動的區塊。
- 計時器與 SSE 在離開頁面時關閉；即時更新要有間隔，不能每筆都重畫。
- 圖片與影片預留比例，避免畫面跳動；影片用 `preload="metadata"`。

## 本專案的做法

- 所有網址都有 `/api` 前綴：前台用 `common/site.js` 的 `API` 與 `api()`，Thymeleaf 用 `@{/admin/...}`。
- 畫面一律用 `site.js` 的 `html` 樣板與 `render`，會自動跳脫；不要自己串 HTML 字串。
- CSP 禁止行內 `<script>` 與 `onclick`；第三方程式放在 `static/vendor/`，不用 CDN。
- 前台是黑金輕奢，後台是淺色的管理風格，不要混用；介面不使用 emoji。
- 改畫面要在 1440、768、375 寬度各看一次，確認對齊且沒有橫向捲動。
