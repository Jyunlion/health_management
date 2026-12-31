# 健康紀錄

個人使用的 Android 健康紀錄 APP：點一下就記下當時的狀況，資料留在自己的手機。產品範圍見 [`docs/product.md`](docs/product.md)。

目前可用：

- **記錄**：一鍵快速記錄（首頁、長按 APP 圖示、桌面小工具）、補充與修改、刪除與復原、手動記錄體重、選用的晚上提醒。
- **餐點**：餐點庫（打關鍵字帶出熱量與營養素）、最近餐點一鍵再記、內建食藥署 2,213 種食物資料、掃條碼帶出包裝食品的營養資訊、以照片或文字估算營養（選用）。
- **回顧**：今天的熱量與參考值、當日營養素、歷史、每週回顧、長期變化、不舒服的前後、看診摘要。
- **同步**：Garmin 與 Health Connect 的睡眠、步數、靜止心率、運動、體重；Garmin 另有消耗熱量與每日熱量目標。
- **隱私**：APP 鎖、加密備份檔、刪除全部資料。

其他文件見[文件索引](docs/README.md)。

## 需求

- JDK 21
- Android SDK（`ANDROID_HOME` 指向 SDK 目錄，需有 Android 37.1 平台）
- Android 12 以上的手機

## 執行

```sh
./gradlew :app:installDebug
```

手機需開啟 USB 偵錯並連接電腦。測試、lint 與建置指令見 [`AGENTS.md`](AGENTS.md) 的 Commands。

## 連結 Garmin

在 APP 的「設定」按「到 Garmin 建立金鑰」，建立後貼回 APP。金鑰到期後需重新建立。

## 啟用 AI 估算

選用功能，不設定也能完整使用。在 [Claude Console](https://platform.claude.com/settings/keys) 建立 API 金鑰，到 APP 的「設定」→「AI 估算餐點」貼上。費用由該組織的 API 額度支付。

## 正式簽章

把 `HEALTH_HUB_SIGNING` 設為 repo 外的簽章設定檔路徑，再執行 `./gradlew :app:assembleRelease`。設定檔為 properties 格式，包含 `storeFile`（相對於設定檔）、`storePassword`、`keyAlias`、`keyPassword`。沒有設定時產出未簽章的 APK。

## 備份

手機開啟 Google 備份並設定螢幕鎖後，系統會不定期把紀錄加密備份到你的 Google 帳號，通常每天一次。以同一把簽章金鑰重新安裝時會自動還原。

也可以在「設定」匯出以密碼加密的備份檔，自行保存或搬到新手機。忘記密碼就無法還原。
