---
paths:
  - "src/main/java/**/repository/**"
  - "src/main/java/**/model/**"
  - "stockdb.sql"
---

# 資料存取與資料庫

- SQL 參數一律用具名參數，不能串接使用者輸入。
- 不在 `flatMap` 裡逐筆查詢（N+1）；一次取得再組合。
- 一次修改多張表要放在同一個交易；鏈的中間不能自己 `subscribe()`，否則會脫離交易與錯誤處理。
- 必須唯一的資料用唯一鍵保證，重複時回 409。
- 金額與股價用 `BigDecimal`；只有技術指標這類統計計算可以用 `double`。

## 本專案的做法

- 只有一份 `stockdb.sql`，建表、升級、示範資料都寫在裡面，不另開檔案。
- 必須能重複執行而且不破壞既有資料：用 `CREATE TABLE IF NOT EXISTS`、`ADD COLUMN IF NOT EXISTS`、`ON CONFLICT`。
- 程式不會自動建表；正式站要先更新資料庫，再部署新版。
