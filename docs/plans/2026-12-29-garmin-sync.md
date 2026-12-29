# Garmin 同步

- 日期：2026-12-29
- 狀態：完成
- PR：[#11](https://github.com/Jyunlion/health_management/pull/11)

## 目標
用使用者自己的 Garmin 個人 API 金鑰，把睡眠、步數、靜止心率、運動與體重同步到手機，並在首頁與歷史顯示。

## 範圍
- 包含：連結與解除、同步、狀態與錯誤說明、首頁與歷史顯示、正式簽章設定。
- 不包含：Health Connect、手動體重、匯出、APP 鎖、背景同步。

## 假設
- Garmin 文件標示體重單位為公斤；若數值大於 1,000 則視為公克。
- 睡眠歸屬於 Garmin 標示的日期，也就是起床當天。

## 技術設計
- 資料與同步規則見 [`docs/architecture.md`](../architecture.md) 的「外部來源同步」。

## 步驟
1. [x] `core/synced`：模型與同步日期範圍
2. [x] `app/synced`：`synced.db` 與 Repository
3. [x] `app/garmin`：連線、解析、金鑰加密、同步流程
4. [x] 設定、首頁與歷史畫面
5. [x] 正式簽章設定

## 驗證方式
- 測試：以合成回應測試解析、錯誤、換發 token、分頁、同步範圍、儲存與畫面。
- 未驗證：開發環境連不到 Garmin，真實 API 需由使用者在手機上連結後確認。
