---
paths:
  - "src/test/**"
  - "pom.xml"
---

# 測試

- 商業規則測 Service，權限測 Controller：沒登入、權限不足、本人、管理員各一個。
- 非同步流程用 `StepVerifier`，要驗證失敗與空結果，不能用 `Thread.sleep` 等待。
- 外部資料來源用假的回應，測試不連網路。
- 修正錯誤時，先寫一個會失敗的測試再修。

## 本專案的做法

- 新增核心類別時，加進 `pom.xml` 的 JaCoCo 清單（行覆蓋率至少 70%）。
- 需要資料庫的測試用 `DatabaseFixture`，名稱以 `test_` 開頭，才會被清除。
