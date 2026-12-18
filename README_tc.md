# FG Cam

[English](./README.md) | [简体中文](./README_zh.md) | [繁體中文](./README_tc.md)

**FG Cam** 是一個 Xposed 虛擬攝影機模組：將指定應用程式的相機預覽與拍照替換為 `/sdcard/DCIM/Camera1` 中你選擇的影片與圖片（`virtual.mp4` 與 `1000.bmp`）。它是開源專案 [android_virtual_cam](https://github.com/w2016561536/android_virtual_cam) 的現代化延續版本，更名為 FG Cam（套件名稱 `com.fgcam`，原 `com.example.vcam` / 「VCAM」）。

> ## ⚠️ 免責聲明
>
> **請勿用於任何非法用途，所有後果自負。**
>
> FG Cam 僅用於在你自己擁有或已獲授權測試的裝置上進行合法測試、品質驗證、自動化、隱私研究與教育用途。嚴禁用於欺騙他人、冒充身份、侵犯隱私、繞過身分驗證、詐欺，或違反任何法律及平台政策的行為。作者與貢獻者不對任何濫用或損害承擔責任。

## 相容性

| 項目 | 說明 |
| --- | --- |
| Android 版本 | 7.0+（API 24），針對 Android 16/17（API 36/37）建置並測試 |
| Root 框架 | LSPosed、Vector |
| 免 Root 框架 | LSPatch（整合模式，將模組嵌入單一已打補丁的應用程式） |
| 目標 API | Camera1（`android.hardware.Camera`）與 Camera2（`android.hardware.camera2`） |
| 模組套件名稱 | `com.fgcam`（`assets/xposed_init` → `com.fgcam.HookMain`） |

並非所有相機應用程式都能被 Hook。系統原生相機以及使用私有/原生相機管線的應用程式可能無法生效（見[限制](#限制)）。

## 功能

- 用循環播放的 `virtual.mp4` 替換即時預覽（Camera1 Surface 與 Camera2 工作階段）
- 用 `1000.bmp` 替換 JPEG/YUV 拍照回呼
- 應用程式內提供 **選擇替換影片** / **選擇替換照片** 按鈕，自動將所選媒體複製到 `DCIM/Camera1` 並命名為正確檔案名稱
- 可選擇相機預覽顯示的內容：替換影片（`virtual.mp4`，預設）或替換照片（`1000.bmp`），對應開關「相機預覽顯示替換照片」（`preview_image.jpg`）
- 支援 Camera2 拍照與 CameraX / 需要真實 JPEG 流的 HAL：替換圖片直接寫入應用程式真實 ImageReader 緩衝區，真實 JPEG 緩衝區過小時回退到影子 ImageReader
- **Intent 相機模擬**：透過 `ACTION_IMAGE_CAPTURE` 呼叫系統相機的應用程式會直接收到 `1000.bmp`（寫入 `EXTRA_OUTPUT` 或作為縮圖回傳），不再開啟真實相機；可用 `no_intent_mock.jpg` 關閉
- **單一應用程式覆寫**：放在目標應用程式自己的 `Android/data/<套件名稱>/files/Camera1/` 中的媒體與標記檔案優先
- 現代卡片式設定介面：設定狀態清單、素材縮圖、應用程式內影片/照片預覽、解析度與長寬比提示、**移除已選影片與照片**、**單一應用程式設定**、**備份/還原**（zip）、說明/LSPatch 指南與診斷
- 前置相機鏡像選項（`mirror_front.jpg`）：前置相機時鏡像注入的照片/YUV、圖片預覽與（GL 渲染）影片預覽
- GL 影片預覽渲染器（`MediaPlayer -> SurfaceTexture -> GLES`），支援置中裁切填滿（`preview_crop.jpg`）
- 單一應用程式素材設定：可為單一應用程式選擇專屬影片與照片
- 設定介面開關：播放影片聲音、強制每個應用程式使用私有目錄、關閉提示訊息
- 適配分區儲存 / 新版 Android：公用目錄不可讀取時自動回退到目標應用程式的私有目錄
- 唯讀、防路徑穿越的媒體 ContentProvider（`com.fgcam.files`）
- 不申請 `INTERNET` 權限，無統計、無遙測；應用程式資料不參與備份

## 安裝

### 有 Root（LSPosed / Vector）

1. 安裝 FG Cam APK，Xposed 管理器（LSPosed/Vector）會將其識別為模組。
2. 啟用模組，並將作用域設為**目標應用程式**，而不是 System Framework。
3. 安裝目標應用程式並授予相機權限；如需使用公用 `DCIM/Camera1` 目錄，同時授予其儲存權限。
4. 開啟 FG Cam，依提示授予**所有檔案存取權限**，然後選擇替換影片與照片。
5. 強制停止並重新開啟目標應用程式，開啟其相機。

### 免 Root（LSPatch）

將 FG Cam APK 嵌入目標應用程式並打補丁：

```bash
java -jar lspatch.jar -m app/build/outputs/apk/release/app-release-unsigned.apk -o patched -f target.apk
```

安裝打補丁後的目標應用程式，先開啟一次 FG Cam 授予儲存權限並選擇媒體，然後開啟目標應用程式的相機。

> 注意：LSPatch 的框架只執行在被打補丁的應用程式內，而 Android 11+ 限制應用程式在沒有儲存權限時讀取 `DCIM/Camera1`。模組會自動重定向到目標應用程式的私有目錄：`/sdcard/Android/data/<目標套件名稱>/files/Camera1/`。FG Cam 可以幫你自動把素材放進去：
>
> 1. 開啟 FG Cam，選擇替換影片與照片（會儲存到 `DCIM/Camera1`）。
> 2. 點擊**複製素材到其他應用程式的私有目錄**，捲動清單並選擇打補丁後的應用程式。
> 3. FG Cam 透過唯讀 ContentProvider 授予所選應用程式讀取 `virtual.mp4` 與 `1000.bmp` 的權限並開啟該應用程式；應用程式內的 FG Cam 模組會把素材複製到它自己的私有 `Camera1` 目錄並顯示提示。
>
> 也可以手動用 adb 複製：`adb push virtual.mp4 /sdcard/Android/data/<目標套件名稱>/files/Camera1/`。

## 選擇替換素材

FG Cam 設定介面有兩個按鈕：

- **選擇替換影片** — 選擇影片，複製為 `/sdcard/DCIM/Camera1/virtual.mp4`。
- **選擇替換照片** — 選擇圖片，複製為 `/sdcard/DCIM/Camera1/1000.bmp`（任意圖片格式均可，模組使用 `BitmapFactory` 解碼）。

複製採用暫存檔 + 重新命名的原子方式，拒絕空檔案，在背景執行緒執行，並顯示目前檔案名稱與大小。

Toast 會跟隨系統語言（預設英文，系統為中文時顯示中文），每條資訊類 Toast 在每個應用程式處理程序內只顯示一次，不會洗版。可使用 `no_toast.jpg` 關閉 Toast。對於用 LSPatch 打補丁的應用程式，請使用**複製素材到其他應用程式的私有目錄**功能推送素材。

## 手動設定

除應用程式內開關外，所有設定都是 `/sdcard/DCIM/Camera1/` 下的標記檔案（即時生效，無需重啟）：

| 檔案 | 作用 |
| --- | --- |
| `virtual.mp4` | 替換影片（必需）。解析度應與模組 Toast/日誌報告的一致。 |
| `1000.bmp` | 替換照片（選用）。解析度與模組報告的拍照解析度一致。 |
| `preview_image.jpg` | 相機預覽顯示替換照片 `1000.bmp`（而不是播放 `virtual.mp4`）。 |
| `no-silent.jpg` | 播放替換影片的聲音（預設靜音）。 |
| `private_dir.jpg` | 強制每個應用程式使用私有目錄 `Android/data/<套件名稱>/files/Camera1/`。 |
| `no_toast.jpg` | 關閉模組提示訊息。 |
| `no_intent_mock.jpg` | 關閉 `ACTION_IMAGE_CAPTURE` 相機 Intent 模擬（讓系統相機正常開啟）。 |
| `mirror_front.jpg` | 前置相機時鏡像注入的照片/YUV、圖片預覽與（GL）影片預覽。 |
| `preview_crop.jpg` | 置中裁切預覽影片以填滿畫面（使用 GL 渲染器）。 |
| `disable.jpg` | 暫時關閉模組。 |
| `force_show.jpg` | 每次強制顯示目錄重定向提示（預設每個應用程式只顯示一次）。 |
| `has_shown` | 模組寫入私有目錄的內部標記，表示已顯示過重定向提示。 |

私有目錄中的 `Camera1` 只對單一應用程式生效。未設定 `private_dir.jpg` 時，目標應用程式能讀取公用目錄則使用 `/sdcard/DCIM/Camera1/`，否則靜默重定向到私有目錄。

## 從原始碼建置

環境：JDK 17、Android SDK（platform 37.2、build-tools 37.0.0）。

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk
./gradlew :app:assembleDebug          # 除錯用模組 APK
./gradlew :app:assembleRelease        # R8 壓縮、未簽署發行 APK
./gradlew :app:lintDebug              # lint 必須零錯誤
./gradlew :app:testDebugUnitTest      # 單元測試
```

發行輸出：`app/build/outputs/apk/release/app-release-unsigned.apk`。安裝前請使用自己的金鑰簽署；不要信任第三方提供的預編譯 APK。

## 安全與隱私

FG Cam 是 Xposed 模組：啟用後會**執行在你指定作用域的應用程式處理程序內**並 Hook 其相機 API，能力很強，需要信任。請注意：

- **無網路存取**：應用程式未宣告 `INTERNET` 權限，不做統計、遙測或自動更新，不收集、不傳輸任何資料。
- **不匯出應用程式資料**：應用程式資料已排除在雲端備份與裝置間移轉之外。
- **唯讀、防路徑穿越的 Provider**：`com.fgcam.files` 僅從 `DCIM/Camera1` 提供檔案；僅接受純檔案名稱（禁止路徑分隔符、`.`/`..`、空位元組、超過 128 字元）；僅允許唯讀模式；且僅在 FG Cam 自身持有儲存權限時可用，拒絕寫入。
- **最小權限**：唯一敏感權限是儲存權限，用於讀寫媒體和標記檔案。
- **R8 壓縮發行**：release 建置啟用壓縮與資源裁剪，並明確保留 Xposed 入口（`com.fgcam.HookMain`）、Provider 與 `VideoToFrames`。
- **只安裝來源可信的模組**並校驗 APK 簽章/校驗和。不要向不信任的應用程式授予所有檔案存取權限或 Xposed 作用域。
- **不繞過安全機制**：FG Cam 不是 Root 漏洞利用，不繞過 Android 權限或 DRM，也無法在有硬體級相機認證或反 Hook 保護的應用程式中生效。
- 如需回報安全問題，請依 [SECURITY.md](./SECURITY.md) 私下聯絡。

## 已驗證測試

- **未 Root 的 Android 17 手機（LSPatch）**：Camera1/Camera2 預覽替換與拍照驗證通過。
- **已 Root 的 Android 15 手機（Vector）**：Camera1/Camera2 預覽與拍照驗證通過，包括 CameraX 相機應用程式的拍照。
- `assembleDebug`、`assembleRelease`（R8）、`lintDebug`（0 錯誤）、`testDebugUnitTest` 全部通過。

## 限制

- 使用純 Surface 相機管線、廠商私有相機 HAL、硬體認證或反 Hook 偵測的應用程式可能無法生效。
- Camera2 支援取決於應用程式，盡力而為；Camera1 是最充分驗證的路徑。
- 影片/照片解析度必須與目標應用程式請求的一致（模組會報告）。請用影片編輯軟體縮放/裁剪。
- 前置鏡頭替換通常需要把影片水平翻轉並順時針旋轉 90°。
- 黑畫面通常是目標應用程式無法 Hook，或 `virtual.mp4` 不在模組使用的目錄中。

## 致謝

- 原專案：[android_virtual_cam](https://github.com/w2016561536/android_virtual_cam)，作者 w2016561536（MIT）
- Hook 方法參考：[wangwei1237/CameraHook](https://github.com/wangwei1237/CameraHook)
- H.264 硬解：[zhantong/Android-VideoToImages](https://github.com/zhantong/Android-VideoToImages)
- JPEG-YUV 轉換：[參考文章](https://blog.csdn.net/jacke121/article/details/73888732)

## 授權條款

MIT，詳見 [LICENSE](./LICENSE)。保留原始著作權聲明。
