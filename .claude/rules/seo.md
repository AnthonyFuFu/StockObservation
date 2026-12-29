---
paths:
  - "src/main/resources/static/**/*.html"
  - "src/main/resources/static/**/*.js"
---

# SEO 與 Meta 管理

- 公開頁面的 `<head>` 要有：不重複的標題（「頁面名稱｜Stock Observation」）、description、canonical、`og:title`、`og:description`、`og:image`、`og:url`。直接寫在 HTML。
- 專家與課程的詳細頁，標題與 og 要在伺服器端填入；分享服務不執行 JavaScript，只在 `detail.js` 修改看不到。
- 帳號、登入、直播間與後台加 `noindex`。
- 新增公開頁面時，同步更新 `robots.txt` 與 `sitemap.xml`。
- 不能承諾獲利，也不能把示範評價當成真實評價寫進結構化資料。

## 尚未達到

- 所有前台頁面都沒有 description、canonical 與 og，也沒有 `robots.txt`、`sitemap.xml`。
- 詳細頁的標題目前由 JavaScript 修改。
