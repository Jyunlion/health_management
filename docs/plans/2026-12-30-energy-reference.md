# 熱量參考與每日消耗

- 日期：2026-12-30
- 狀態：完成
- PR：[#38](https://github.com/Jyunlion/health_management/pull/38)

## 目標
在首頁看到已記錄的熱量、參考值與每日消耗，並以每週平均判斷，不靠單日數字。

## 範圍
- 包含：Garmin 每日消耗與熱量目標、自己填的參考值、近 7 天平均、每週回顧的消耗、顯示開關。
- 不包含：由 APP 計算目標、差額或剩餘額度、Health Connect 的消耗、看診摘要與長期變化的消耗。

## 假設
- 參考值用 Garmin 的基本目標，不用隨活動增加的版本，避免鼓勵用運動換取進食。
- 自己填的數字優先，因為可能來自專業人員。

## 技術設計
規則見 [`docs/architecture.md`](../architecture.md) 的「外部來源同步」與「長期變化」，畫面規則見 [`docs/design.md`](../design.md)。

## 步驟
1. [x] 模型、合併與平均 — `core/synced`、`core/review`、`core/journal`
2. [x] 讀取與儲存，`synced.db` 升級到版本 2 — `app/garmin`、`app/synced`
3. [x] 首頁、歷史、每週回顧與設定 — `app/journal`、`app/review`、`app/settings`

## 驗證方式
- 測試：解析、同步、資料庫升級、7 天平均、首頁並列與隱藏、參考值範圍。
- 未驗證：欄位已與 Garmin 官方文件核對；開發環境沒有帳號金鑰，實際數值需在手機同步後確認。

## 風險
- 帳號沒有設定飲食目標時讀不到參考值，可改為自己填。
