# Health Connect、手動體重與 APP 鎖

- 日期：2026-12-29
- 狀態：完成
- PR：[#12](https://github.com/Jyunlion/health_management/pull/12)

## 目標
補齊第一版的資料來源與隱私功能。需求與驗收條件見 [`docs/autopilot.md`](../autopilot.md) 的 #1、#2、#3、#5。

## 步驟
1. [x] 多來源整併規則 — `core/synced`、`app/synced`
2. [x] Health Connect 讀取 — `app/healthconnect`
3. [x] 手動體重，`journal.db` 升級到版本 2 — `core/weight`、`app/weight`
4. [x] APP 鎖 — `app/lock`

規則見 [`docs/architecture.md`](../architecture.md)。

## 驗證方式
- 測試：整併規則、Health Connect 記錄轉換與同步範圍、版本 1 資料庫升級、鎖定時機與畫面。
- 未驗證：真實 Health Connect、指紋與手機密碼畫面需在實機確認。
