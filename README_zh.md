# FG Cam

[English](./README.md) | [简体中文](./README_zh.md) | [繁體中文](./README_tc.md)

**FG Cam** 是一个 Xposed 虚拟摄像头模块：把指定应用的相机预览和拍照替换为 `/sdcard/DCIM/Camera1` 中你选择的视频和图片（`virtual.mp4` 与 `1000.bmp`）。它是开源项目 [android_virtual_cam](https://github.com/w2016561536/android_virtual_cam) 的现代化延续版本，已更名为 FG Cam（包名 `com.fgcam`，原 `com.example.vcam` / “VCAM”）。

> ## ⚠️ 免责声明
>
> **请勿用于任何非法用途，所有后果自负。**
>
> FG Cam 仅用于在自己拥有或已获授权测试的设备上进行合法测试、质量验证、自动化、隐私研究与教育用途。严禁用于欺骗他人、冒充身份、侵犯隐私、绕过身份验证、欺诈，或违反任何法律及平台政策的行为。作者与贡献者不对任何滥用或损害承担责任。

## 兼容性

| 项目 | 说明 |
| --- | --- |
| Android 版本 | 7.0+（API 24），针对 Android 16/17（API 36/37）构建并测试 |
| Root 框架 | LSPosed、Vector |
| 免 Root 框架 | LSPatch（集成模式，将模块嵌入单个已打补丁的应用） |
| 目标 API | Camera1（`android.hardware.Camera`）与 Camera2（`android.hardware.camera2`） |
| 模块包名 | `com.fgcam`（`assets/xposed_init` → `com.fgcam.HookMain`） |

并非所有相机应用都能被 Hook。系统原生相机以及使用私有/原生相机管线的应用可能无法生效（见[限制](#限制)）。

## 功能

- 用循环播放的 `virtual.mp4` 替换实时预览（Camera1 Surface 与 Camera2 会话）
- 用 `1000.bmp` 替换 JPEG/YUV 拍照回调
- 应用内提供 **选择替换视频** / **选择替换照片** 按钮，自动把所选媒体复制到 `DCIM/Camera1` 并命名为正确文件名，无需手动管理文件
- 可选择相机预览显示的内容：替换视频（`virtual.mp4`，默认）或替换照片（`1000.bmp`），对应开关“相机预览显示替换照片”（`preview_image.jpg`）
- 支持 Camera2 拍照与 CameraX / 需要真实 JPEG 流的 HAL：替换图片直接写入应用真实 ImageReader 缓冲区，真实 JPEG 缓冲区过小时回退到影子 ImageReader
- **Intent 相机模拟**：通过 `ACTION_IMAGE_CAPTURE` 调用系统相机的应用会直接收到 `1000.bmp`（写入 `EXTRA_OUTPUT` 或作为缩略图返回），不再打开真实相机；可用 `no_intent_mock.jpg` 关闭
- **单应用覆盖**：放在目标应用自己的 `Android/data/<包名>/files/Camera1/` 中的媒体与标记文件优先；**复制素材到其他应用的私有目录**按钮会同时同步媒体与开关状态
- 现代卡片式配置界面：设置状态清单、素材缩略图、应用内视频/照片预览、分辨率与宽高比提示、**移除已选视频和照片**、**单应用设置**、**备份/恢复**（zip）、帮助/LSPatch 指南与诊断；开关变化时自动同步到最后选择的应用
- 前置摄像头镜像选项（`mirror_front.jpg`）：前置摄像头时镜像注入的照片/YUV、图片预览与（GL 渲染）视频预览
- GL 视频预览渲染器（`MediaPlayer -> SurfaceTexture -> GLES`），支持居中裁剪填满（`preview_crop.jpg`），应用内预览使用同一渲染器
- 单应用素材配置：在单应用设置中为单个应用选择专属视频和/或照片
- 配置界面开关：播放视频声音、强制每个应用使用私有目录、关闭提示消息
- 适配分区存储 / 新版 Android：公共目录不可读时自动回退到目标应用的私有目录
- 只读、防路径穿越的媒体 ContentProvider（`com.fgcam.files`），供没有直接存储权限的目标应用读取
- 不申请 `INTERNET` 权限，无统计、无遥测；应用数据不参与备份

## 安装

### 有 Root（LSPosed / Vector）

1. 安装 FG Cam APK，Xposed 管理器（LSPosed/Vector）会将其识别为模块。
2. 启用模块，并将作用域设为**目标应用**，而不是 System Framework。
3. 安装目标应用并授予相机权限；如需使用公共 `DCIM/Camera1` 目录，同时授予其存储权限。
4. 打开 FG Cam，按提示授予**所有文件访问权限**，然后选择替换视频和照片。
5. 强制停止并重新打开目标应用，打开其相机。

### 免 Root（LSPatch）

将 FG Cam APK 嵌入目标应用并打补丁，无需 Root 或 Xposed 管理器：

```bash
java -jar lspatch.jar -m app/build/outputs/apk/release/app-release-unsigned.apk -o patched -f target.apk
```

安装打补丁后的目标应用，先打开一次 FG Cam 授予存储权限并选择媒体，然后打开目标应用的相机。

> 注意：LSPatch 的框架只运行在被打补丁的应用内，而 Android 11+ 限制应用在没有存储权限时读取 `DCIM/Camera1`。模块会自动重定向到目标应用的私有目录：`/sdcard/Android/data/<目标包名>/files/Camera1/`。FG Cam 可以帮你自动把素材放进去：
>
> 1. 打开 FG Cam，选择替换视频和照片（会保存到 `DCIM/Camera1`）。
> 2. 点击**复制素材到其他应用的私有目录**，滚动列表并选择打补丁后的应用。
> 3. FG Cam 通过只读 ContentProvider 授予所选应用读取 `virtual.mp4` 和 `1000.bmp` 的权限并打开该应用；应用内的 FG Cam 模块会把素材复制到它自己的私有 `Camera1` 目录并弹出提示。
>
> 也可以手动用 adb 复制：`adb push virtual.mp4 /sdcard/Android/data/<目标包名>/files/Camera1/`。

## 选择替换素材

FG Cam 配置界面有两个按钮：

- **选择替换视频** — 选择视频，复制为 `/sdcard/DCIM/Camera1/virtual.mp4`。
- **选择替换照片** — 选择图片，复制为 `/sdcard/DCIM/Camera1/1000.bmp`（任意图片格式均可，模块使用 `BitmapFactory` 解码）。

复制采用临时文件 + 重命名的原子方式，拒绝空文件，在后台线程执行，并显示当前文件名与大小。

模块会通过 Toast 与 Xposed 日志报告目标应用请求的分辨率，分辨率匹配方法见 FAQ。Toast 会跟随系统语言（默认英文，系统为中文时显示中文），每条信息类 Toast 在每个应用进程内只显示一次，不会刷屏。可使用 `no_toast.jpg` 关闭 Toast。

对于用 LSPatch 打补丁的应用（无 Root / Xposed 管理器），请使用上面介绍的**复制素材到其他应用的私有目录**功能，把所选素材推送到目标应用的私有 `Camera1` 目录。

## 手动配置

除应用内开关外，所有配置都是 `/sdcard/DCIM/Camera1/` 下的标记文件（实时生效，无需重启）：

| 文件 | 作用 |
| --- | --- |
| `virtual.mp4` | 替换视频（必需）。分辨率应与模块 Toast/日志报告的一致。 |
| `1000.bmp` | 替换照片（可选）。分辨率与模块报告的拍照分辨率一致。 |
| `preview_image.jpg` | 相机预览显示替换照片 `1000.bmp`（而不是播放 `virtual.mp4`）。 |
| `no-silent.jpg` | 播放替换视频的声音（默认静音）。 |
| `private_dir.jpg` | 强制每个应用使用私有目录 `Android/data/<包名>/files/Camera1/`（可为各应用分配不同视频）。 |
| `no_toast.jpg` | 关闭模块提示消息。 |
| `no_intent_mock.jpg` | 关闭 `ACTION_IMAGE_CAPTURE` 相机 Intent 模拟（让系统相机正常打开）。 |
| `mirror_front.jpg` | 前置摄像头时镜像注入的照片/YUV、图片预览与（GL）视频预览。 |
| `preview_crop.jpg` | 居中裁剪预览视频以填满画面（使用 GL 渲染器）。 |
| `disable.jpg` | 临时关闭模块。 |
| `force_show.jpg` | 每次强制显示目录重定向提示（默认每个应用只显示一次）。 |
| `has_shown` | 模块写入私有目录的内部标记，表示已显示过重定向提示。 |

私有目录中的 `Camera1` 只对单个应用生效。未设置 `private_dir.jpg` 时，目标应用能读取公共目录则使用 `/sdcard/DCIM/Camera1/`，否则静默重定向到私有目录。

## 从源码构建

环境：JDK 17、Android SDK（platform 37.2、build-tools 37.0.0），在 `local.properties` 或 `ANDROID_HOME` 中指向 SDK。

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk
./gradlew :app:assembleDebug          # 调试用模块 APK
./gradlew :app:assembleRelease        # R8 压缩、未签名发行 APK
./gradlew :app:lintDebug              # lint 必须零错误
./gradlew :app:testDebugUnitTest      # 单元测试
```

发行输出：`app/build/outputs/apk/release/app-release-unsigned.apk`。安装前请使用自己的密钥签名；不要信任第三方提供的预编译 APK。

## 安全与隐私

FG Cam 是 Xposed 模块：启用后会**运行在你指定作用域的应用进程内**并 Hook 其相机 API，能力很强，需要信任。请注意：

- **无网络访问**：应用未声明 `INTERNET` 权限，不做统计、遥测或自动更新，不收集、不传输任何数据。
- **不导出应用数据**：应用数据已排除在云备份与设备间迁移之外（`data_extraction_rules.xml`、`backup_rules.xml`）。
- **只读、防路径穿越的 Provider**：`com.fgcam.files` 仅从 `DCIM/Camera1` 提供文件；仅接受纯文件名（禁止路径分隔符、`.`/`..`、空字节、超过 128 字符）；仅允许只读模式；且仅在 FG Cam 自身持有存储权限时可用，拒绝写入。
- **最小权限**：唯一敏感权限是存储权限，用于读写媒体和标记文件。`requestLegacyExternalStorage` 仅对旧版 Android 生效；Android 11+ 通过系统“所有文件访问权限”页面授权。
- **R8 压缩发行**：release 构建启用压缩与资源裁剪，并显式保留 Xposed 入口（`com.fgcam.HookMain`）、Provider 与 `VideoToFrames`。
- **只安装来源可信的模块**并校验 APK 签名/校验和。Xposed/LSPosed/Vector/LSPatch 会在运行时修改应用行为，恶意模块可以做到目标应用能做到的一切。不要向不信任的应用授予所有文件访问权限或 Xposed 作用域。
- **不绕过安全机制**：FG Cam 不是 Root 漏洞利用，不绕过 Android 权限或 DRM，也无法在有硬件级相机认证或反 Hook 保护的应用中生效。
- 如需报告安全问题，请按 [SECURITY.md](./SECURITY.md) 私下联系。

## 已验证测试

- **未 Root 的 Android 17 手机（LSPatch）**：用 `lspatch.jar` 嵌入模块，旧版 Xposed 模块加载成功；Camera1/Camera2 预览替换与拍照验证通过，包括预览图片开关与把媒体/设置推送到应用私有目录。
- **已 Root 的 Android 15 手机（Vector）**：启用并限定作用域；Camera1/Camera2 预览与拍照验证通过，包括 CameraX 相机应用的拍照。
- 构建检查：`assembleDebug`、`assembleRelease`（R8）、`lintDebug`（0 错误）、`testDebugUnitTest` 全部通过。

## 限制

- 使用纯 Surface 相机管线、厂商私有相机 HAL、硬件认证或反 Hook 检测的应用可能无法生效。
- Camera2 支持取决于应用，尽力而为；Camera1 预览与拍照 Hook 是验证最充分的路径。
- 视频/照片分辨率必须与目标应用请求的一致（模块会通过 Toast 与 Xposed 日志报告）。请用视频编辑软件缩放/裁剪。
- 前置摄像头替换通常需要把视频水平翻转并顺时针旋转 90°，需按应用自行判断。
- 黑屏通常是目标应用无法 Hook，或 `virtual.mp4` 不在模块使用的目录中（检查是否重复创建了 `DCIM/Camera1/Camera1/virtual.mp4`）。

## 致谢

- 原项目：[android_virtual_cam](https://github.com/w2016561536/android_virtual_cam)，作者 w2016561536（MIT）
- Hook 方法参考：[wangwei1237/CameraHook](https://github.com/wangwei1237/CameraHook)
- H.264 硬解：[zhantong/Android-VideoToImages](https://github.com/zhantong/Android-VideoToImages)
- JPEG-YUV 转换：[参考文章](https://blog.csdn.net/jacke121/article/details/73888732)

## 许可证

MIT，详见 [LICENSE](./LICENSE)。保留原始版权声明。
