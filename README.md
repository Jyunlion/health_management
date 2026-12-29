# 健康紀錄

個人使用的 Android 健康紀錄 APP：點一下就記下當時的狀況，資料留在自己的手機。產品範圍見 [`docs/product.md`](docs/product.md)。

目前可用：快速記錄、補充與修改、刪除與復原、當日熱量、歷史。

## 需求

- JDK 21
- Android SDK（`ANDROID_HOME` 指向 SDK 目錄，需有 Android 37.1 平台）
- Android 12 以上的手機

## 執行

```sh
./gradlew :app:installDebug
```

手機需開啟 USB 偵錯並連接電腦。測試、lint 與建置指令見 [`AGENTS.md`](AGENTS.md) 的 Commands。

## 備份

手機開啟 Google 備份並設定螢幕鎖後，系統會不定期把紀錄加密備份到你的 Google 帳號，通常每天一次。以同一把簽章金鑰重新安裝時會自動還原。
