# 路況快拍圈（Traffic CCTV APK）

將「路況快拍圈 — 全螢幕地圖浮動 UI」打包為獨立 Android APK（`com.trafficcctv.app`，目前版本 **`v1.7.2`**），解除純瀏覽器對 `http://`、CORS 與 HLS (`.m3u8`) 串流的限制。

## 下載 APK

- Repo 內建置檔案：[`releases/traffic-cctv-v1.7.2.apk`](releases/traffic-cctv-v1.7.2.apk)（`859,514 bytes`，debug 簽章）
- 也可由 GitHub Releases 下載 `v1.7.2` 對應的 APK 檔案。

## APK 解鎖與主要功能

### 網路與串流限制解除
- **允許 `http://` 與混合內容**：`AndroidManifest.xml` 啟用 `usesCleartextTraffic="true"`，`network_security_config.xml` 允許明文連線，`WebView` 設定 `MIXED_CONTENT_ALWAYS_ALLOW`。
- **內建免 CORS 代理 (`/__proxy`)**：在 [`MainActivity.kt`](app/src/main/java/com/trafficcctv/app/MainActivity.kt) 透過 `shouldInterceptRequest` 代抓目標網址（移除 `Referer`、支援重導向、補齊 `Access-Control-Allow-Origin: *`）；若一般 TLS 連線失敗會改用寬鬆 TLS 重試。
- **支援 HLS (`.m3u8`) 與 MJPEG**：整合 `hls.js` 與代理端 `.m3u8` 相對路徑重寫；圖片優先直連，失敗時自動 fallback 至備援串流與內建代理。
- **本機選檔匯入與返回鍵**：實作 `onShowFileChooser`（支援 `.json` / `.xml`）、Android 返回鍵處理、`onRenderProcessGone` 自動重載，以及系統列安全邊距 (`systemWindowInset`)。

### 全台資料圖層（免 API Key）
- **高公局國道 CCTV**：`https://tisvcloud.freeway.gov.tw/history/motc20/CCTV.xml`
- **公路局省道／快速道路 CCTV**：`https://cctv-maintain.thb.gov.tw/opendataCCTVs.xml`（快拍牆優先使用輕量 `VideoImageURL` 縮圖，點開放大視窗播即時 `VideoStreamURL`）
- **國道 CMS 看板／即時事件**：`CMS.xml` + `CMSLive.xml`，依內容標示警示（紅）／注意（橘）／一般（藍），點開可一鍵抓附近 5 公里鏡頭。
- **即時降雨雷達疊圖**：RainViewer 公開圖資，已依免費層級上限設定 `maxNativeZoom: 7, maxZoom: 18`。
- **GPS 定位與附近鏡頭**：含 `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` 權限，定位後自動抓出 5 公里內鏡頭。

### 介面與效能設計
- **自由圈選與道路／路段篩選**：支援在地圖上直接畫圈、儲存常用圈至 `localStorage`；點選道路膠囊會清除舊圈選、自動飛到該路段，並展開路段下拉選單。
- **方向切換與里程排序**：
  - 提供 `全部 / 南向 / 北向 / 東向 / 西向 / 雙向` 切換膠囊與 `順向 / 反向` 按鈕。
  - 依 `LocationMile` 里程排序：**北向由低到高**、**南向由高到低**（缺里程時以緯度備援）。
- **無上限分批捲動與 `6格` 預設版面**：
  - 預設 **`6格`（2 欄 × 3 列）** 緊湊檢視，可循環切換 `6格 → 2欄 → 1欄`。
  - 每批建立 20 張卡片，滑到底部自動接續載入；搭配 `IntersectionObserver`（`rootMargin: '40px 0px'`）與 **1.5 秒延遲卸載**，避免輕滑即中斷播放並控制 MJPEG 連線數。
- **地圖效能**：啟用 Leaflet `preferCanvas: true`；可視範圍超過 550 支時改採均勻抽樣（避免只顯示排在前面的國道1號）；CMS 看板同樣以 Canvas `circleMarker` 繪製並採點擊才建立 Popup。

## 專案結構

```text
traffic-cctv-apk/
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── assets/index.html
│       ├── java/com/trafficcctv/app/MainActivity.kt
│       └── res/
├── releases/
│   └── traffic-cctv-v1.7.2.apk
├── build.gradle.kts
├── gradle.properties
└── settings.gradle.kts
```

## 自行建置

環境需求：Java 17/21、Gradle 8.13、Android SDK 35（AGP `8.7.3`、Kotlin `2.0.21`）。

1. 建立 `local.properties`（已列入 `.gitignore`）：
   ```properties
   sdk.dir=/path/to/android-sdk
   ```
2. 執行 debug 建置：
   ```sh
   gradle :app:assembleDebug
   ```
3. 產出位置：`app/build/outputs/apk/debug/app-debug.apk`

## 已知限制

- 各縣市市區路口 CCTV 與觀光署景點即時影像未內建（部分需 TDX API 金鑰或個別縣市授權），但可透過右上角 **「匯入」** 手動載入 JSON / XML。
- 前端 UI 套件（Tailwind、Leaflet、Lucide、hls.js）仍由 CDN 載入，需有網路連線。
- 內附 APK 為 debug 簽章建置。
