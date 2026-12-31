# 架構

## 概觀
單機 Android APP，沒有自有後端。資料存在手機的 SQLite，由 Android Auto Backup 備份到使用者的 Google 帳號。外部來源只由手機直接連線。

```mermaid
flowchart LR
  UI[Compose 畫面] --> VM[ViewModel] --> Core[core 商業規則]
  VM --> Repo[Repository] --> DB[(Room / SQLite)]
  Garmin[Garmin Personal API] --> Sync[同步] --> Repo
  HC[Health Connect] --> Sync
  VM -->|按下估算時| Claude[Claude API]
  VM -->|同意後，只送條碼| OFF[Open Food Facts]
  DB --> Backup[Android Auto Backup]
```

## 參考資料
| 參考 | 連結 | 採用的做法 |
|------|------|-----------|
| Android 架構建議 | [developer.android.com](https://developer.android.com/topic/architecture/recommendations) | UI 層與資料層分開、單向資料流、Repository、建構子注入、fake 優先於 mock |
| Auto Backup | [developer.android.com](https://developer.android.com/identity/data/autobackup?hl=en) | 上限 25 MB；只在裝置端加密可用時備份 |
| Claude API | [資料保存](https://platform.claude.com/docs/en/build-with-claude/api-and-data-retention) | 結構化輸出；資料最多保存 30 天，違反政策者可能更久；預設不用於訓練 |
| Garmin Personal API | [FAQ](https://developer.garmin.com/gc-developer-program/personal/personal-faq/) | 金鑰換取 access token；只供本人非商業使用；處理速率限制 |
| Google code scanner | [developers.google.com](https://developers.google.com/ml-kit/vision/barcode-scanning/code-scanner) | 不需相機權限，影像在裝置上處理；ML Kit 會送出裝置與使用狀況的[診斷資料](https://developers.google.com/ml-kit/android-data-disclosure) |
| Open Food Facts | [API](https://openfoodfacts.github.io/openfoodfacts-server/api/) | 每分鐘最多查 15 個商品；自訂 User-Agent；ODbL 授權，須標示來源 |
| Health Connect 讀取 | [developer.android.com](https://developer.android.com/guide/health-and-fitness/health-connect/develop/read-data?authuser=2) | 超過 30 天與背景讀取需要額外權限 |
| 開發者驗證 | [FAQ](https://developer.android.com/developer-verification/guides/faq) | 自用以 ADB 安裝不需驗證 |

## 資料夾結構
```
core/    純 Kotlin 商業規則，不依賴 Android
app/     Android 應用程式：畫面、資料庫、同步、備份
gradle/  版本目錄與 Gradle wrapper
tools/   產生內建食物資料的腳本
docs/    專案文件
```
`core` 與 `app` 內部都依功能分 package：

| package | 內容 |
|---------|------|
| `journal` | 手動紀錄、首頁與歷史畫面 |
| `synced` | 外部來源同步來的睡眠、活動、運動、體重，不分來源 |
| `remote` | 共用的 HTTPS 請求與金鑰加密儲存 |
| `estimate` | 以照片或文字請 Claude 估算一餐的營養，以及照片縮圖 |
| `product` | 掃條碼、查詢 Open Food Facts |
| `food` | 內建的食藥署食物資料與以克數記錄 |
| `garmin` | Garmin 連線、回應解析與同步流程 |
| `healthconnect` | Health Connect 權限、讀取與同步流程 |
| `weight` | 手動體重 |
| `lock` | APP 鎖 |
| `trend` | 長期變化的計算與圖表 |
| `widget` | 桌面小工具，點按後開啟快速記錄 |
| `reminder` | 選用的晚上提醒 |
| `review` | 每週回顧與看診摘要，共用同一份期間統計 |
| `pattern` | 不舒服與之前的餐點、當晚睡眠的對照 |
| `backup` | 加密備份檔的匯出、還原，以及刪除全部資料 |
| `settings` | 設定畫面，每個區塊一個檔案 |
| `ui` | 共用的主題、天空與數字卡片 |

`journal` 可以讀 `synced`；`synced` 不可依賴任何來源的 package。新增來源時另開 package，寫入同一組 `synced` 資料表。

## 模組與依賴方向
| 模組 | 職責 | 可以依賴 | 不可依賴 |
|------|------|---------|---------|
| `core` | 紀錄模型、驗證、日期歸屬、摘要計算 | Kotlin 標準函式庫、`java.time` | Android、Room、網路 |
| `app` | 畫面、儲存、外部來源、系統整合 | `core`、AndroidX | — |

## 資料庫規範
- 資料庫：SQLite（Room）。
- 命名：`snake_case`、資料表用複數、手動紀錄的主鍵為 `id`（UUID 文字）。
- 型別：時間點存 UTC epoch 毫秒，手動紀錄另存當時的時區 ID，同步的睡眠與運動另存 UTC 偏移秒數。
- Migration：Room schema 匯出並提交；已合併的 migration 不可修改；禁止 destructive migration。
- 手動紀錄（含體重）在 `journal.db`，同步資料在 `synced.db`，兩者都納入備份。同步資料可由來源重新取得，分開存放讓它的變更不影響手動紀錄。
- 同步資料表以「來源＋外部 ID」或「來源＋日期」為主鍵，重複同步不會產生重複資料。
- `entries.tags` 以逗號分隔的列舉名稱儲存複選項目；需要依項目查詢時再拆成獨立資料表。
- `meals` 是餐點庫，以名稱為主鍵。儲存有名稱的餐點時，在同一個 transaction 內更新；採用吃的時間最新、且有數值的那一次。沒填數值的紀錄不會清掉既有數值；從餐點庫移除或直接修改都不影響紀錄；直接修改的時間晚於既有紀錄，之後再存舊紀錄不會蓋掉它。
- `entries.portion` 是份量，熱量與營養素存實際吃下的量；餐點庫存一份的量。編輯時欄位一律是「一份」，由 `EditorState.serving` 保存，儲存時才乘上份量，並把填的一份直接寫進餐點庫，避免來回換算產生誤差。只改名稱、時間或備註不會重算既有數字。
- `meals.barcode` 是商品條碼，一個條碼只對應一道餐點。改名時跟著走，重新填寫時移到新的餐點，從餐點庫移除時一併移除。
- 餐點搜尋在 `core` 比對：忽略全半形、大小寫與空白，多個關鍵字須全部符合。
- `entries.local_date` 由發生時間與時區算出，寫入時一併更新，供依日期查詢。

## 設定、錯誤與日誌
- Garmin 與 Claude 金鑰各以 Android Keystore 加密，不進備份、匯出檔或日誌。
- 日誌不得包含紀錄內容、健康數值或權杖。

## 外部來源同步
- 睡眠、活動、運動、體重各自同步並記錄結果（`sync_states`），其中一項失敗不影響其他項。
- 收到並讀懂完整回應後，才在同一個 transaction 內取代該日期範圍的資料；失敗時保留原有資料。
- 多來源在讀取時才整併，各來源的原始資料都保留：步數、靜止心率、睡眠每天各採用一個來源，依 `Source` 列舉順序，Garmin 優先；不同來源的運動若重疊達較短者的一半，只留優先來源；體重取測量時間最新的一筆。
- Health Connect 只能讀到首次授權前 30 天。權限全部撤銷後重新授權時重新起算，讀不到的舊日期不會被清除。
- Health Connect 每天只取最長的一段睡眠；沒有睡眠階段時以整段時間計算；不同 APP 寫入的同一場運動只取較長的一筆。
- Garmin 每日摘要的 `calories.burnedTotal`、`burnedActive`、`burnedResting` 是消耗熱量；沒有總量就視為沒有資料。升級到 `synced.db` 版本 2 時，會重讀 90 天活動以補上舊日期。
- 熱量目標只讀今天的 `/nutrition-service/food/logs/{date}`，只留最近一次；取 `dailyNutritionGoals.calories`，不取隨活動增加的 `adjustedCalories`。沒有設定目標或回應 404 視為沒有目標，不算失敗。
- 上述欄位以 Garmin 官方 [Personal API 文件](https://developer.garmin.com/gc-developer-program/personal/swagger-docs/)為準（2026-12-30 核對）。Health Connect 不讀消耗與目標。
- 沒有授權的項目只在設定說明，不視為同步失敗。
- 第一次讀取最近 90 天，之後從上次成功的日期往前重讀 7 天，以取得來源端的修改與刪除。
- 開啟 APP 時，距上次嘗試超過 1 小時才自動同步；離線失敗則下次開啟就重試；金鑰被拒後不自動重試。
- 回應缺少日期、編號等必要欄位時視為錯誤，不當成「沒有資料」。
- Garmin access token 只留在記憶體；過期時以金鑰重新換取一次。
- API 沒有提供金鑰到期日，因此由使用者連結時選有效期，只存推算的日期；到期前 7 天在設定與首頁提示。

## AI 估算
- 只在使用者按下估算時送出那一餐的照片或文字，不附其他紀錄；沒有金鑰時不顯示入口。
- 照片縮到長邊 1,024 像素並重新編碼，因此不含拍攝地點等資訊；暫存檔處理後即刪除，不存進資料庫。縮小後的照片只在編輯畫面開著時留在記憶體，供補充食材或份量後再估一次。
- 以 JSON schema 限制回答格式，並檢查結束原因與數值範圍；不合理的數值視為沒有資料。熱量取到 10 大卡、營養素取到整數克。
- 結果只填進編輯畫面，儲存後才成為紀錄，來源標為 `AI`；手動改熱量後改標為自己估計。
- 營養標示沿用同一條路徑，但要求照抄數字、不推估；照片長邊改為 1,568 像素，結果標為「包裝標示」，只填進編輯畫面供核對。
- 模型寫在 `ClaudeMealEstimator`。換模型時要重新確認估算誤差、資料保存條款與費用，並同步設定畫面的說明。

## 條碼
- 依序找：餐點庫、Open Food Facts、拍營養標示或自己填。存過的商品不再連網。
- 條碼先驗證檢查碼，再把 12 位的 UPC-A 補成 13 位，同一商品只有一種寫法。
- 第一次查詢前詢問一次是否上網查，之後照選擇處理，可在設定更改。只送出條碼編號與 APP 名稱、版本。
- 查詢結果同時支援新舊兩種營養欄位。沒有數值就是沒有，不補 0；公開資料由網友填寫，畫面註明來源並請使用者核對。
- 「找不到」與「連不上」「服務忙碌」分開說明，後兩者可以重試。
- 掃描器由 Google Play 服務提供；不能用時改為輸入數字。
- 正式版需要 `app/proguard-rules.pro` 保留 ML Kit 註冊類別的建構子，否則按下掃描會閃退。單元測試測不到，更新掃描器或 R8 後要在正式版實際按一次。

## APP 鎖
- 使用系統的 `BiometricPrompt`，接受指紋或手機密碼。冷啟動或離開超過 1 分鐘（以開機後經過時間計算）時鎖定。
- 鎖定時不組成任何紀錄畫面；未儲存的內容留在 ViewModel。啟用時設定 `FLAG_SECURE`。
- 長按圖示記錄使用獨立的 `QuickLogActivity`，不對其他 APP 開放。鎖定時也能記錄，只顯示剛記下的類別。
- 開關存在不備份的偏好設定，換手機還原後預設關閉。
- 手機螢幕鎖被移除時無法驗證身分，說明後允許直接進入，避免資料永遠打不開；移除螢幕鎖本身需要手機密碼。

## 長期變化
- 30 天以每天為一點；90 天與一年以 7 天為一點，期間取 7 的倍數（91、364 天）。
- 睡眠、步數、體重、熱量與蛋白質取有資料日子的平均；熱量與蛋白質先加總當天有填的餐，並標示有填的餐數與是否含估計值；主要數字只取每餐都有填的日子，沒有這種日子才用全部日子的平均；運動時間與紀錄筆數取合計。沒有資料的區間留白，不連線。
- 步數、熱量與蛋白質會隨當天增加，因此平均與餐數不含今天。
- 首頁的近 7 天平均不含今天，和每週回顧用同一份計算；消耗取有資料日子的平均。
- 首頁體重的近 7 天平均包含今天，每天取一筆，至少 2 天才顯示平均；和再前 7 天比較時兩邊都至少 3 天，差距以四捨五入後的數字計算。不足時只顯示最近一次。
- 自己填的參考熱量優先於 Garmin 目標，限 1,200–6,000 大卡，存在不備份的偏好設定。
- 每週回顧與看診摘要的熱量只平均每一餐都有填的日子，並列出沒填的餐數。

## 每週回顧
- 「平常」是所選那週之前 13 週。次數與天數除以其中有記錄的週數，避免沒使用的週拉低平均；有記錄的週不到 4 週就不比較。睡眠、步數、熱量是每天的平均，兩邊都至少 3 天才寫出相差多少，並取整避免過度精確。

## 內建食物資料
- `app/src/main/res/raw/foods.tsv` 由 `tools/build_foods.py` 從食藥署[食品營養成分資料集](https://data.gov.tw/dataset/8543)（政府資料開放授權，需標示來源）產生；欄位為名稱、俗名、每 100 克的熱量／蛋白質／脂肪／碳水、一個的克數、生熟，部分食物另有「一碗」「一杯」的克數與常吃的排序。更新資料時重跑腳本，不手改。
- 第一次開「找餐點」或編輯餐點時才讀入記憶體，搜尋完全離線。記下的名稱含克數，例如「地瓜（150 克）」，因此不同克數各自存進餐點庫；來源標為 `FOOD_TABLE`，畫面顯示為估計值。
- 改克數或只改名稱裡的克數時，數字跟著重算：查得到原食物就用每 100 克的數字算，否則按比例換算。自己改過的數字不動。
- 搜尋依序列出：名稱或俗名完全相同、常吃的食物、開頭相同、其他。找不到時去掉開頭的「煮、蒸、烤、燙、熟」再找；不去掉「炸、炒、煎」，因為用油會讓熱量差很多。

## 不舒服的前後
- 在手機上計算最近 91 天或 364 天，不傳給任何外部服務；只列次數與平均，不推論原因。
- 以日為單位，只算有記錄餐點的日子，不含今天。有吃與沒吃的日子都看當天有沒有任何不舒服，不分先後，也可改看隔天（連隔天都過完的日子才算）；所以兩組相加等於不舒服的總天數。凌晨 5 點前的不舒服算前一天；每一次之前 8 小時吃的另外逐筆列出。
- 有吃與沒吃都至少 3 天才比較；睡眠平均至少 3 晚才顯示。當晚睡眠是隔天起床的那一筆；改看隔天時，比較的是不舒服前一晚的睡眠與前一天的熱量。
- 餐點名稱結尾的克數不計，同一種食物不同克數算同一道。
- 當天的熱量只取每一樣都有填熱量的日子，不舒服與其他天都至少 3 天才比較。

## 肚子餓與嘴饞
- 期間、8 小時範圍與凌晨 5 點前算前一天，都和「不舒服的前後」相同；肚子餓與嘴饞分開計算。
- 時段固定分六段（0、5、11、14、17、21 點起），依次數排列。離上一次吃東西的時間分為不到 2 小時、2 到 4 小時、4 到 8 小時，以及 8 小時內沒有記錄。
- 比較的是前一晚的睡眠，也就是當天起床的那一筆；只算有任何紀錄的日子，不含今天，兩種日子至少各 3 晚才顯示。

## 常一起吃的組合
- 不另外儲存，由最近 60 天的紀錄推算：前後相隔 30 分鐘內的有名稱餐點視為同一次，同一組名稱出現 2 次以上才列出；熱量取餐點庫目前的數字。

## 晚上提醒
- 預設關閉，時間存在不備份的偏好設定。使用 `AlarmManager` 的 10 分鐘視窗鬧鐘，不需要精確鬧鐘權限；手機進入休眠時會延到喚醒；重新開機、更新 APP、改時間或時區後重新排定。
- 觸發時才查詢當天前 5 小時是否記過餐點；延遲到隔天凌晨就略過。通知只有固定文字，不含紀錄內容。

## 備份檔
- 格式：識別字、版本與加密參數為明文檔頭，其後為 AES-256-GCM 加密的 ZIP，內含兩個資料庫。金鑰由密碼經 PBKDF2-HMAC-SHA256（600,000 次）產生，檔頭一併驗證是否遭竄改。
- 匯出以 `VACUUM INTO` 取得一致的快照；暫存檔只放在 APP 私有目錄，用完即刪。
- 還原先在暫存目錄解密、檢查完整性，並以 Room 開啟以套用 migration；確認後才整個目錄改名為待還原，重新啟動時在開啟資料庫前換上。中途被中止時，下次啟動會繼續完成。
- 較新版本 APP 匯出的備份檔不接受還原。
- 備份檔不含 Garmin 與 Claude 金鑰、連結狀態與 APP 鎖設定。
- 刪除全部資料時，先解除各來源並等同步結束，再清空資料庫與設定，最後重新啟動。
- 重新啟動會直接結束程序，因此之前寫入的偏好設定必須用 `commit`。

## 測試
- `core`：JUnit 單元測試。
- `app`：ViewModel、Room 與 Compose 畫面測試在 JVM 執行（Robolectric）。
- 測試資料一律為合成資料。
- CI：lockfile 有變的 PR 與發布 PR 都掃描相依套件漏洞；發布 PR 另外建置正式版，確認 R8 能完成（不簽章，也不能代替在手機上實際開啟）。
- 相依套件優先從 Google 的 Maven Central 鏡像下載，因為 Maven Central 會對 CI 的大型檔案限流（HTTP 429）。
- 間接相依套件有已知漏洞時，在 `app/build.gradle.kts` 的 `constraints` 指定修正版；Android lint 工具與 KSP 的套件要各自指定，不會隨 `implementation` 更新。

## 本專案的架構規則
- 缺值以 `null` 表示，永遠不以 0 代替。
- 每筆手動紀錄保留發生時間、時區、建立時間與更新時間。同步資料保留來源與歸屬日期，不另存建立與更新時間，因為可由來源重新取得。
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
| 2026-12-29 | 同步使用系統內建的 `HttpURLConnection` 與 `org.json` | OkHttp、Ktor、kotlinx.serialization | 端點少，不需新增相依套件；Claude 估算也沿用 | 請求變複雜時再評估 |
| 2026-12-29 | 只在開啟 APP 時同步 | WorkManager 背景排程 | 看資料時一定會開 APP；省電且流程單純 | 沒開 APP 的期間不更新，下次開啟時補齊 |
| 2026-12-29 | APP 鎖使用平台內建的 `BiometricPrompt` | AndroidX Biometric | 最低支援 Android 12，平台 API 已足夠 | 不需新增相依套件 |
| 2026-12-29 | 還原在重新啟動時換檔 | 執行中關閉並重開資料庫、逐筆匯入 | 不會有畫面或同步正在使用舊資料庫；失敗時原資料不變 | 還原後 APP 會重開 |
| 2026-12-29 | 營養估算使用 `claude-sonnet-5-6` | `claude-opus-5-6`、`claude-haiku-5-5` | [公開評測](https://arxiv.org/abs/2610.26538)中，前一代 Sonnet 的平均熱量偏差（−0.6%）小於 Opus（+12%）；單餐誤差仍約 17–25%。Opus 5.6 另強制保存資料 30 天 | 尚未以自己的餐點驗證 |
| 2026-12-30 | 掃條碼使用 Google code scanner | CameraX 加內建 ML Kit、ZXing | 不需相機權限，也不必自己做相機畫面；安裝檔只多約 0.5 MB | 需要 Google Play 服務，並帶入 ML Kit 診斷資料與間接相依套件 |
| 2026-12-30 | 商品資料查 Open Food Facts | 付費條碼資料庫、只存自己掃過的 | 免費、公開、不需金鑰 | 2026-12-30 標為台灣的商品只有約 3,700 項，查不到很常見，因此保留拍標示與自己填 |
