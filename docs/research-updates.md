# 產品研究

每次研究新增一節，最新的在最上面。建議只是想法，由自主開發依 `docs/product.md` 決定是否採用；改變方向的項目由擁有者決定。

## 2026-12-30（第一次完整研究）

範圍：症狀與心情紀錄、飲食紀錄、手錶平台三類產品，加上平台規則與台灣資料來源。評價取自商店頁公開顯示的少數評論與二手整理，只能看出常見抱怨，不能當成比例。標「競品撰寫」的來源由同業發布，立場偏向自家產品。

### 本週重點
- **安裝方式會受影響**：Google 從 2027 年 1 月起在全球推行 Android 開發者驗證，先從 7 家商店開始，之後幾個月擴大到所有安裝來源。直接安裝的 APK 屆時若沒有登記，就不能照現在的方式安裝或更新。單人自用時，到時在手機開一次進階安裝流程即可，現在不用處理。
- **「先存再補」方向正確**：同業最常被抱怨的是設定複雜、步驟變多、關鍵功能要付費。一項研究中，簡化記錄的持續率中位數是 97%，詳細記錄是 49%。
- **AI 估算不適合看單餐**：2026 年的研究顯示平均值可以接近，單餐誤差仍大，而且常低估蛋白質。
- **台灣資料是明顯缺口**：Open Food Facts 標為台灣的商品只有 3,684 項；食藥署有 2,213 種食物的免費營養資料，但不含便當、牛肉麵這類整份外食。

### 競品動態
| 產品 | 現況與變化 | 對本專案的意義 | 來源 |
|------|-----------|----------------|------|
| Bearable | Google Play 4.6 分、50 萬次以上下載；Premium 約 US$34.99／年。優點是自動找關聯、可給醫生看；抱怨是設定費時、每天要填 2–3 次、只有 6 小時時段而沒有確切時間 | 一鍵記錄與確切時間是差異所在，不要增加必填項目 | [Google Play](https://play.google.com/store/apps/details?id=com.bearable&hl=en_CA)（2026-12-16 更新）、[aelívra](https://aelivra.co/explore/compare/bearable-app-review)（2026-11，競品撰寫） |
| mySymptoms | 4.1 分、10 萬次以上下載；關聯分析要付費。評論說分析沒有最短間隔，較晚才出現的反應會被誤判；也有人付費半年仍覺得「最可疑食物」不準 | 「不舒服的前後」要能看隔天，並避免排出嫌疑名單 | [Google Play](https://play.google.com/store/apps/details?id=com.sglabs.mysymptoms&hl=en_US)（評論 2026-07、2026-09） |
| Daylio | 點選式心情日記；Premium US$35.99／年；備份要手動 | 點選優先可行；自動備份是優勢 | [評測](https://www.choosingtherapy.com/daylio-app-review/)（2026-07-29 更新） |
| MyFitnessPal | 2026 年以 Today 畫面取代日記，不能換回。抱怨是步驟變多、不能只複製單一食物、連續天數不能隱藏；免費版看不到營養素克數 | 保留單項再記一次、不顯示連續天數 | [官方公告](https://blog.myfitnesspal.com/myfitnesspal-today-screen-progress-tab-update/)（2026-02-20）、[整理](https://www.mycallie.app/en/blog/myfitnesspal-new-update-today-screen)（2026-10-12，競品撰寫） |
| Google Health（原 Fitbit） | 2026-05-19 改版。拍照與對話記錄屬 Premium，US$9.99／月。抱怨是食物記錄變難、資料庫過時、改依記錄時間而不是餐別排列 | 大平台已把 AI 記錄當成付費標準功能；本專案的價值不在「有 AI」 | [整理](https://www.kygo.app/post/fitbit-food-tracking-got-an-ai-coach-owners-want-the-old-log-back)（2026-12，競品撰寫）、[Google](https://blog.google/products-and-platforms/products/google-health/fitbit-google-health-updates/)（2026-10-12） |
| Garmin Connect+ | 2026-01 加入飲食記錄，US$69／年，有條碼與照片辨識。抱怨是照片份量預設 100 克、部分國家商品查不到 | 印證以本 APP 為主要飲食紀錄；Garmin 飲食只當補充 | [DC Rainmaker](https://www.dcrainmaker.com/2026/01/garmin-connect-nutrition-logging-connect.html)（2026-01-05） |
| HealthWorkbench | 免費開源的電腦版工具，可匯入台灣健康存摺的 JSON／XML，資料留在本機 | 證明一般人可以自行匯入健康存摺，見「方向以外的機會」 | [INSIDE](https://www.inside.com.tw/article/42123-health-workbench-local-health-records-open-source)（2026-08-19）、[GitHub](https://github.com/notoriouslab/health-workbench) |

### 使用者回饋與趨勢
- 飲食紀錄的常見阻礙是費時（每天約 15–20 分鐘）、缺少在地與自煮食物、沒有條碼。使用天數會快速下降，例如 MyFitnessPal 組從每週 5.4 天降到 1.4 天。（[JMIR 文獻回顧](https://pmc.ncbi.nlm.nih.gov/articles/PMC13085986/)，2026-04-01；97% 與 49% 也出自這篇）
- 8 位專業人員各自判讀 17 份飲食與症狀日誌，對「哪種食物引發症狀」幾乎沒有共識（α = 0.07）。作者建議改用標準化分析或個人對照試驗。只列次數、不下結論的做法應該保留。（[J Clin Med](https://www.mdpi.com/2077-0383/6/11/105)，2017）
- 802 餐秤重試驗中，8 個通用 AI 模型有 5 個的整日平均誤差在 10% 內，但只有 1 個勉強達到個別日 30% 的標準；全部低估蛋白質。測試的是 Claude 5.5 世代，不是本專案使用的 `claude-sonnet-5-6`。（[arXiv 預印本](https://arxiv.org/abs/2610.26538)，2026-10-22）
- 只有照片時，熱量誤差約 30.5%；同時提供食材時降到 13.9%。（[Nutrients](https://www.mdpi.com/2072-6643/17/22/3613)，2025-11，數字引自[整理](https://www.mycallie.app/en/blog/ai-calorie-accuracy-research)）

### 技術、資安與法規
- **Android 開發者驗證**：
  - 2027 年 1 月從 Google Play、Galaxy Store、小米等 7 家開始，之後幾個月擴大到所有國家與安裝來源；尚未公布台灣的日期。（[Google](https://developer.android.com/blog/posts/android-developer-verification-2027)，2026-11-19）
  - 沒登記的 APP 只能經由進階流程或 ADB 安裝與更新。進階流程要等一天。官方沒有說明已安裝的 APP 會不會受影響。（[FAQ](https://developer.android.com/developer-verification/guides/faq)）
  - 「有限發布」帳號免費、不需政府證件，最多 50 台裝置；需要兩步驟驗證與 Google 付款資料中的姓名地址。（[說明](https://developer.android.com/developer-verification/guides/limited-distribution)）
- **Garmin 個人金鑰會到期**：有效期可選 30、90、180 天或一年，期滿要重建；步數一次最多查 28 天，睡眠 31 天。目前 APP 要等同步失敗才會說明可能過期。（[整理](https://appsforstrava.com/blog/garmin-connect-developer-program-personal-api-key)，2026-12-27；[官方頁](https://developer.garmin.com/gc-developer-program/personal/personal-api/)只確認要選有效期）
- **Health Connect**：正式版仍是 1.1.0，與專案相同。1.2.0-alpha05 修正 Android 13 以下的 intent 安全與簽章驗證，但還沒有正式版。Android 17 新增症狀紀錄類型，Jetpack 程式庫的版本說明還沒提到。（[版本說明](https://developer.android.com/jetpack/androidx/releases/health-connect)、[API 37 差異](https://developer.android.com/sdk/api_diff/37/changes/pkg_android.health.connect.datatypes)）
- **Room 3**：3.0.3 已是正式版，但套件名稱與 migration 介面都改了。專案的 2.8.5 沒有急迫理由更換。（[版本說明](https://developer.android.com/jetpack/androidx/releases/room3)）
- **自動備份**：超過 25 MB 時系統會停止雲端備份。（[Android](https://developer.android.com/identity/data/autobackup)）
- 沒有針對相依套件逐一查漏洞，仍由發布 PR 的 CI 掃描。也沒有查到會影響單人自用的健康資料法規變動，但這部分只做了附帶搜尋。

### 建議
| 建議 | 理由與來源 | 類別 | 價值 | 成本 |
|------|-----------|------|------|------|
| 不登記開發者帳號；手機擋下更新時，再開一次進階安裝流程並選擇永久允許 | 擁有者 2026-12-30 表示不打算發布；只有一支手機時不需要登記，見上方開發者驗證 | 品質與基礎設施 | 中 | 低 |
| 內建食藥署食品營養資料，找餐點時可離線查常見食物，並標示每 100 克與來源 | 補上在地與自煮食物。資料採政府資料開放授權，免費，有 CSV／JSON（[資料集](https://data.gov.tw/dataset/8543)，2026-10-05）。已實際檢查，見下方「台灣食物資料檢查」 | 記錄與回顧 | 高 | 中 |
| 「不舒服的前後」可選「當天」或「隔天」 | 目前只比同一天，晚餐後隔天才不舒服會漏掉；同業也因時間差被批評 | 記錄與回顧 | 高 | 中 |
| 請 AI 估算前可補一句食材或份量，並在蛋白質旁說明可能偏低 | 補食材後誤差明顯較小；各模型都低估蛋白質 | 記錄與回顧 | 高 | 低 |
| 連結 Garmin 時可填金鑰到期日，到期前一週在設定與首頁提示 | 到期後同步會中斷；使用者容易以為是手錶沒資料 | 外部資料 | 中 | 低 |
| 含 AI 估計的熱量以每週平均為主，單日標示「大約」 | 平均值比單餐可靠 | 記錄與回顧 | 中 | 低 |
| 設定顯示自動備份的資料大小，接近 25 MB 時提醒匯出 | 超過上限會停止備份。先用三年份資料量測，遠低於上限就不做 | 隱私與資料安全 | 中 | 低 |
| 暫不做：升級 Room 3、改用 Health Connect 1.2 alpha、寫入症狀到 Health Connect | 沒有使用者看得到的好處，或還沒有正式版 | 品質與基礎設施 | 低 | 高 |

### 台灣食物資料檢查
2026-12-30 直接下載與查詢的結果：

| 來源 | 內容 | 限制 |
|------|------|------|
| [食藥署食品營養成分資料集](https://data.gov.tw/dataset/8543) | 2,213 種食物，全部有熱量，約 98% 以上有蛋白質與脂肪。原始 JSON 130 MB；只留名稱、俗名、熱量與三大營養素時約 190 KB，壓縮後約 57 KB，可直接放進 APP | 以食材與單品為主：有白飯、茶葉蛋、豆漿、水餃、菠蘿麵包，查不到便當與牛肉麵。只有 1,140 種附每單位重量，其餘要自己輸入克數。名稱偏學術，例如地瓜寫成「甘藷」，搜尋要一併比對俗名 |
| [Open Food Facts](https://world.openfoodfacts.org/countries) | 標為台灣的商品 3,684 項；預設排序的前 100 項中，88 項有熱量，51 項是台灣條碼（471 開頭） | 前 100 項不是隨機抽樣，實際完整度可能較低。沒有掃實體商品，不知道常買商品的命中率 |

結論：食藥署資料適合補「自煮與單品」，外食仍要靠餐點庫、包裝標示或 AI 估算。

### 方向以外的機會
- **匯入健康存摺**：健保的檢驗、就醫與成人健檢紀錄可下載成 JSON，但只保留約三年（[INSIDE](https://www.inside.com.tw/article/42123-health-workbench-local-health-records-open-source)；沒有找到健保署的官方格式文件）。匯入後能長期保存，並和生活紀錄一起看；這次看過的國外同業都沒有提到支援。會把第一版排除的健檢報告提前，而且不必靠 AI 辨識。影響高、成本高：需要新的資料表、檔案解析與更嚴格的隱私說明，也要有一份去識別的樣本。
- **個人小試驗**：選一項改變，例如一種食物，以幾天有、幾天沒有的方式記錄，再並列結果。比事後找關聯更能回答「是不是它」。會從「回顧」走向「引導嘗試」；若涉及避開食物，要避開診斷與飲食限制。影響中、成本中。（[J Clin Med](https://www.mdpi.com/2077-0383/6/11/105)）
- **目前方向可能有錯的地方**：熱量放在首頁，但拍照估算的單日數字並不可靠。這是擁有者的選擇，先以標示改善，不建議移除。沒有找到「快速記錄優先」有錯的證據。
- 看過但不建議：ChatGPT 的健康功能已能連結個人健康資料，但只限美國、網頁與 iOS，沒有提到 Android（[OpenAI](https://openai.com/index/health-in-chatgpt/)，2026-07-23）。

### 過往建議追蹤
- 這是第一次研究，沒有過往建議。
