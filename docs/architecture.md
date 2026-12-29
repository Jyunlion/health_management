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
`core` 與 `app` 內部都依功能分 package：

| package | 內容 |
|---------|------|
| `journal` | 手動紀錄、首頁與歷史畫面 |
| `synced` | 外部來源同步來的睡眠、活動、運動、體重，不分來源 |
| `garmin` | Garmin 連線、金鑰、回應解析與同步流程 |
| `healthconnect` | Health Connect 權限、讀取與同步流程 |
| `weight` | 手動體重 |
| `lock` | APP 鎖 |
| `trend` | 長期變化的計算與圖表 |
| `backup` | 加密備份檔的匯出、還原，以及刪除全部資料 |
| `settings` | 設定畫面，每個區塊一個檔案 |

`journal` 可以讀 `synced`；`synced` 不可依賴任何來源的 package。新增來源時另開 package，寫入同一組 `synced` 資料表。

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

- 手動紀錄（含體重）在 `journal.db`，同步資料在 `synced.db`，兩者都納入備份。同步資料可由來源重新取得，分開存放讓它的變更不影響手動紀錄。
- 同步資料表以「來源＋外部 ID」或「來源＋日期」為主鍵，重複同步不會產生重複資料。
- `entries.tags` 以逗號分隔的列舉名稱儲存複選項目；需要依項目查詢時再拆成獨立資料表。
- `entries.local_date` 由發生時間與時區算出，寫入時一併更新，供依日期查詢。

## 設定、錯誤與日誌
- Garmin 金鑰以 Android Keystore 加密，不進備份、匯出檔或日誌。
- 日誌不得包含紀錄內容、健康數值或權杖。

## 外部來源同步
- 睡眠、活動、運動、體重各自同步並記錄結果（`sync_states`），其中一項失敗不影響其他項。
- 收到並讀懂完整回應後，才在同一個 transaction 內取代該日期範圍的資料；失敗時保留原有資料。
- 多來源在讀取時才整併，各來源的原始資料都保留：步數、靜止心率、睡眠每天各採用一個來源，依 `Source` 列舉順序，Garmin 優先；不同來源的運動若重疊超過較短者的一半，只留優先來源；體重取測量時間最新的一筆。
- Health Connect 只能讀到首次授權前 30 天。權限全部撤銷後重新授權時重新起算，讀不到的舊日期不會被清除。
- Health Connect 每天只取最長的一段睡眠；沒有睡眠階段時以整段時間計算；不同 APP 寫入的同一場運動只取較長的一筆。
- 沒有授權的項目只在設定說明，不視為同步失敗。
- 第一次讀取最近 90 天，之後從上次成功的日期往前重讀 7 天，以取得來源端的修改與刪除。
- 開啟 APP 時，距上次嘗試超過 1 小時才自動同步；離線失敗則下次開啟就重試；金鑰被拒後不自動重試。
- 回應缺少日期、編號等必要欄位時視為錯誤，不當成「沒有資料」。
- Garmin access token 只留在記憶體；過期時以金鑰重新換取一次。

## APP 鎖
- 使用系統的 `BiometricPrompt`，接受指紋或手機密碼。冷啟動或離開超過 1 分鐘（以開機後經過時間計算）時鎖定。
- 鎖定時不組成任何紀錄畫面；未儲存的內容留在 ViewModel。啟用時設定 `FLAG_SECURE`。
- 長按圖示記錄使用獨立的 `QuickLogActivity`，不對其他 APP 開放。鎖定時也能記錄，只顯示剛記下的類別。
- 開關存在不備份的偏好設定，換手機還原後預設關閉。
- 手機螢幕鎖被移除時無法驗證身分，說明後允許直接進入，避免資料永遠打不開；移除螢幕鎖本身需要手機密碼。

## 長期變化
- 30 天以每天為一點；90 天與一年以 7 天為一點，期間取 7 的倍數（91、364 天）。
- 睡眠、步數、體重取有資料日子的平均；運動時間與紀錄筆數取合計。沒有資料的區間留白，不連線。

## 備份檔
- 格式：識別字、版本與加密參數為明文檔頭，其後為 AES-256-GCM 加密的 ZIP，內含兩個資料庫。金鑰由密碼經 PBKDF2-HMAC-SHA256（600,000 次）產生，檔頭一併驗證是否遭竄改。
- 匯出以 `VACUUM INTO` 取得一致的快照；暫存檔只放在 APP 私有目錄，用完即刪。
- 還原先在暫存目錄解密、檢查完整性，並以 Room 開啟以套用 migration；確認後才整個目錄改名為待還原，重新啟動時在開啟資料庫前換上。中途被中止時，下次啟動會繼續完成。
- 較新版本 APP 匯出的備份檔不接受還原。
- 備份檔不含 Garmin 金鑰、連結狀態與 APP 鎖設定。
- 刪除全部資料時，先解除各來源並等同步結束，再清空資料庫與設定，最後重新啟動。
- 重新啟動會直接結束程序，因此之前寫入的偏好設定必須用 `commit`。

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
| 2026-12-29 | 同步使用系統內建的 `HttpURLConnection` 與 `org.json` | OkHttp、Ktor、kotlinx.serialization | 只有四個讀取端點，不需新增相依套件 | 請求變複雜時再評估 |
| 2026-12-29 | 只在開啟 APP 時同步 | WorkManager 背景排程 | 看資料時一定會開 APP；省電且流程單純 | 沒開 APP 的期間不更新，下次開啟時補齊 |
| 2026-12-29 | APP 鎖使用平台內建的 `BiometricPrompt` | AndroidX Biometric | 最低支援 Android 12，平台 API 已足夠 | 不需新增相依套件 |
| 2026-12-29 | 還原在重新啟動時換檔 | 執行中關閉並重開資料庫、逐筆匯入 | 不會有畫面或同步正在使用舊資料庫；失敗時原資料不變 | 還原後 APP 會重開 |
