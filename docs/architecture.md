# 架構

## 概觀
單機 Android APP，沒有自有後端。資料存在手機的 SQLite，由 Android Auto Backup 備份到使用者的 Google 帳號。外部來源只由手機直接連線。

```mermaid
flowchart LR
  UI[Compose 畫面] --> VM[ViewModel] --> Core[core 商業規則]
  VM --> Repo[Repository] --> DB[(Room / SQLite)]
  Garmin[Garmin Personal API] --> Sync[同步] --> Repo
  HC[Health Connect] --> Sync
  DB --> Backup[Android Auto Backup]
```

## 參考資料
| 參考 | 連結 | 採用的做法 |
|------|------|-----------|
| Android 架構建議 | [developer.android.com](https://developer.android.com/topic/architecture/recommendations) | UI 層與資料層分開、單向資料流、Repository、建構子注入、fake 優先於 mock |
| Auto Backup | [developer.android.com](https://developer.android.com/identity/data/autobackup?hl=en) | 上限 25 MB；只在裝置端加密可用時備份 |
| Garmin Personal API | [FAQ](https://developer.garmin.com/gc-developer-program/personal/personal-faq/) | 金鑰換取 access token；只供本人非商業使用；處理速率限制 |
| Health Connect 讀取 | [developer.android.com](https://developer.android.com/guide/health-and-fitness/health-connect/develop/read-data?authuser=2) | 超過 30 天與背景讀取需要額外權限 |
| 開發者驗證 | [FAQ](https://developer.android.com/developer-verification/guides/faq) | 自用以 ADB 安裝不需驗證 |

## 資料夾結構
```
core/    純 Kotlin 商業規則，不依賴 Android
app/     Android 應用程式：畫面、資料庫、同步、備份
gradle/  版本目錄與 Gradle wrapper
docs/    專案文件
```
`core` 與 `app` 內部都依功能分 package，例如 `journal`。

## 模組與依賴方向
| 模組 | 職責 | 可以依賴 | 不可依賴 |
|------|------|---------|---------|
| `core` | 紀錄模型、驗證、日期歸屬、摘要計算 | Kotlin 標準函式庫、`java.time` | Android、Room、網路 |
| `app` | 畫面、儲存、外部來源、系統整合 | `core`、AndroidX | — |

## 資料庫規範
- 資料庫：SQLite（Room）。
- 命名：`snake_case`、資料表用複數、主鍵 `id`（UUID 文字）。
- 型別：時間點存 UTC epoch 毫秒，另存當時的時區 ID。
- Migration：Room schema 匯出並提交；已合併的 migration 不可修改；禁止 destructive migration。

- `entries.tags` 以逗號分隔的列舉名稱儲存複選項目；需要依項目查詢時再拆成獨立資料表。
- `entries.local_date` 由發生時間與時區算出，寫入時一併更新，供依日期查詢。

## 設定、錯誤與日誌
- Garmin 金鑰以 Android Keystore 加密，不進備份、匯出檔或日誌。
- 日誌不得包含紀錄內容、健康數值或權杖。

## 測試
- `core`：JUnit 單元測試。
- `app`：ViewModel、Room 與 Compose 畫面測試在 JVM 執行（Robolectric）。
- 測試資料一律為合成資料。
- 相依套件優先從 Google 的 Maven Central 鏡像下載，因為 Maven Central 會對 CI 的大型檔案限流（HTTP 429）。

## 本專案的架構規則
- 缺值以 `null` 表示，永遠不以 0 代替。
- 每筆資料保留來源、發生時間、時區、建立時間與更新時間。
- 紀錄的日期依「發生當下的時區」計算，之後換時區也不變。
- 沒有任何外部來源時，手動記錄必須完整可用。

## 決策紀錄
| 日期 | 決策 | 考慮過的選項 | 理由 | 影響 |
|------|------|-------------|------|------|
| 2026-12-29 | Kotlin + Jetpack Compose | Flutter、React Native | 只做 Android，且重度依賴 Health Connect、Keystore、生物辨識與系統備份 | 之後要做電腦版需另寫介面 |
| 2026-12-29 | 不建後端 | 自架 API 加資料庫 | 單人單機即可滿足需求，少一個健康資料外洩點與費用 | 同步只在手機上執行 |
| 2026-12-29 | 以 Android Auto Backup 自動備份 | Google Drive API、自選雲端檔案 | 免費、端對端加密、不需另外申請憑證 | 約每天一次、時間由系統決定；重裝時須用同一把簽章金鑰 |
| 2026-12-29 | 商業規則放在純 Kotlin 的 `core` | 全部放在 `app` | 不需 Android 環境就能快速測試 | 多一個 Gradle 模組 |
| 2026-12-29 | 最低支援 Android 12 | Android 9、Android 14 | 只需維護一套備份規則，並涵蓋較舊的手機 | 更舊的手機不能安裝 |
