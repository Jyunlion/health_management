# 肚子餓與嘴饞

- 日期：2026-12-31
- 狀態：完成
- PR：[#49](https://github.com/Jyunlion/health_management/pull/49)

## 目標
看出肚子餓與嘴饞通常在什麼時段出現，之前吃了什麼、前一晚睡多久。

## 範圍
- 包含：歷史裡的新頁面，肚子餓與嘴饞分開看；時段、離上一次吃東西多久、前一晚睡眠、逐筆列出。
- 不包含：嘴饞原因的統計、推論原因、建議怎麼吃。

## 設計方向
沿用「不舒服的前後」的版面與文案規則，見 [`docs/design.md`](../design.md)。

## 文件整理
- 無

## 假設
- 時段固定分成六段；離上一次吃東西超過 8 小時視為沒有記錄，可能是漏記。
- 睡眠比較至少各 3 晚，和「不舒服的前後」一致。

## 技術設計
規則見 [`docs/architecture.md`](../architecture.md)「肚子餓與嘴饞」。新增 `core/pattern` 的 `appetitePatterns`，`PatternViewModel` 多一個狀態，不改資料表。

## 步驟
1. [x] 規則與測試 — `core/pattern/AppetitePatterns.kt`
2. [x] 頁面與入口 — `app/pattern/AppetiteScreen.kt`、`app/journal/HistoryPages.kt`

## 驗證方式
- 測試：`AppetitePatternsTest`、`DiscomfortPatternsTest`、`JournalAppTest`。
- 手動確認：以測試環境畫出歷史與新頁面；沒有在手機上看過。

## 風險
- 漏記餐點會讓「8 小時內沒有記錄」偏多，因此寫成沒有記錄，不寫成沒吃。
