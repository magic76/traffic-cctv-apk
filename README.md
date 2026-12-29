# 路況快拍圈（Traffic CCTV APK）

將「路況快拍圈 — 全螢幕地圖浮動 UI」打包為獨立 Android APK（`com.trafficcctv.app`，目前版本 **`v1.9.1`**），解除純瀏覽器對 `http://`、CORS 與 HLS (`.m3u8`) 串流的限制。

## 下載 APK

- Repo 內建置檔案：[`releases/traffic-cctv-v1.9.1.apk`](releases/traffic-cctv-v1.9.1.apk)（`865,802 bytes`，debug 簽章）
- 也可由 GitHub Releases 下載 `v1.9.1` 對應的 APK 檔案。

## APK 解鎖與主要功能

### 網路與串流限制解除
- **允許 `http://` 與混合內容**：`AndroidManifest.xml` 啟用 `usesCleartextTraffic="true"`，`network_security_config.xml` 允許明文連線，`WebView` 設定 `MIXED_CONTENT_ALWAYS_ALLOW`。
- **內建單幀快拍 (`/__snap`)**：從高公局無限 MJPEG 串流讀取第一張完整 JPEG 影格（`FF D8 ... FF D9`）後立即關閉連線，避免多張卡片佔滿 Chromium 每主機 6 條連線上限導致黑屏；點開卡片放大視窗時仍播放即時連續 MJPEG／HLS 串流。
- **內建免 CORS 代理 (`/__proxy`)**：在 [`MainActivity.kt`](app/src/main/java/com/trafficcctv/app/MainActivity.kt) 透過 `shouldInterceptRequest` 代抓目標網址（移除 `Referer`、支援重導向、補齊 `Access-Control-Allow-Origin: *`、逾時 `6s / 8s`）；若一般 TLS 連線失敗會改用寬鬆 TLS 重試。
- **支援 HLS (`.m3u8`) 與 MJPEG**：整合 `hls.js` 與代理端 `.m3u8` 相對路徑重寫；圖片優先直連，失敗時自動 fallback 至備援串流與內建代理。
- **WebView 穩定性與原生整合**：實作 `onShowFileChooser`（支援 `.json` / `.xml`）、Android 返回鍵處理、`onPause` / `onResume` 生命週期轉發、`onRenderProcessGone` 重建 WebView、`onConsoleMessage` 錯誤紀錄（`TrafficCCTV-JS`），以及系統列安全邊距 (`systemWindowInset`)。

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
- **無上限分批捲動與「沿線橫向縮圖條」預設版面**：
  - 預設 **`橫條`（方案 1）**：底部高度 `268px` 保留上方約 65–70% 完整地圖，支援 `scroll-snap-type: x proximity` 單手左右滑動；並以 `L.polyline` 高亮同道路路線。
  - **地圖 ⇄ 橫向條雙向連動**：左右滑縮圖條時，畫面中央卡片加亮藍框、地圖同步高亮並輕微平移至視野內；點地圖上的點位則自動將橫向條滑到對應卡片。
  - **圈選多條路自動鎖定主幹道**：圈選範圍涵蓋多條道路時，預設自動鎖定鏡頭數最多的道路，並提供「圈內道路」膠囊一鍵切換其他道路。
  - 可循環切換 **`橫條 → 6格 → 2欄 → 1欄`**；每批建立 20 張卡片，滑動自動接續載入，搭配 `IntersectionObserver` 與 **1.5 秒延遲卸載**。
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
│   └── traffic-cctv-v1.9.1.apk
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
