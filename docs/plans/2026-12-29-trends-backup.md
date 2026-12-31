# 長期變化、備份檔與刪除資料

- 日期：2026-12-29
- 狀態：完成
- PR：[#13](https://github.com/Jyunlion/health_management/pull/13)

## 目標
補齊第一版的回顧與資料自主功能。需求與驗收條件見 [`docs/autopilot.md`](../autopilot.md) 的 #4、#6。

## 步驟
1. [x] 期間彙總規則 — `core/trend`
2. [x] 圖表與文字摘要 — `app/trend`
3. [x] 加密備份檔的匯出與還原 — `app/backup`
4. [x] 刪除全部資料 — `app/backup`、`app/settings`

規則見 [`docs/architecture.md`](../architecture.md)。

## 驗證方式
- 測試：缺值與平均、匯出再還原、密碼錯誤與檔案損壞、換檔中斷後續做、刪除全部資料、畫面流程。
- 未驗證：系統的檔案選擇畫面與重新啟動需在實機確認。
