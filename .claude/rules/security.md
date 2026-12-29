---
paths:
  - "src/main/java/**"
  - "src/main/resources/templates/**"
  - "src/main/resources/static/**"
---

# 安全設計

- 後端一律重新檢查身分、權限與輸入，不能只靠畫面隱藏。
- 對外只回傳需要的欄位；密碼、Token、聯絡資料不能出現在公開 API 與紀錄檔。
- 查詢一律參數化；上傳檔案要檢查類型與大小，檔名由系統產生。
- 新的路徑先問三件事：誰可以看、誰可以改、是不是本人的資料。答案寫進 `SecurityConfig` 與測試。
- 寫入請求要帶 CSRF Token，前台的 `api()` 會處理，不要自己寫 `fetch`。
- 不放寬 CSP，也不為了方便加上 `unsafe-inline`。
- 登入與送出次數過多要限制；推流金鑰只給該專家與管理員看。

## 尚未達到

- `WebClientConfig` 對外連線時信任所有憑證，等於沒有驗證對方身分；要改先確認各資料來源都能連線。
