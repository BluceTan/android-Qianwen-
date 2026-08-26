# TestApplication

一个基于 Kotlin + Jetpack Compose 的安卓项目。除了 Compose 入门示例（计数器、状态演示），核心功能是「千问智发」：通过无障碍服务 + 悬浮窗，在通义千问等目标 App 内自动拼接提示词并发送；同时整合了讯飞 SparkChain 语音听写，把语音识别结果自动填入输入框并发送。

## 技术栈

| 项 | 版本 / 说明 |
| --- | --- |
| Kotlin | 2.2.10 |
| AGP | 9.2.1 |
| Compose BOM | 2026.06.01 |
| Navigation Compose | 2.9.8 |
| Material | Material 3 |
| 讯飞语音 | SparkChain Android SDK 2.1.3（AAR 本地集成） |

配置项：`compileSdk 36`、`targetSdk 36`、`minSdk 24`，应用包名 `com.test.testapplication`。

## 目录结构

```text
app/src/main/java/com/test/testapplication/
├── MainActivity.kt                 # 入口 + NavHost 路由
├── automation/
│   ├── AutomationScreen.kt         # 千问智发控制页（权限、配置、听写测试、错误弹窗）
│   ├── FloatOverlayManager.kt      # 悬浮窗（千问智发 / 语音两个按钮）
│   ├── IatRecognizer.kt            # 讯飞 SparkChain 语音听写封装
│   └── MyAccessibilityService.kt   # 无障碍服务（监控前台、读写输入框、点发送）
├── ui/
│   ├── components/                 # StateDemo、MyCounter 等 Compose 示例
│   ├── screens/                    # HomeScreen、DetailScreen
│   └── theme/                      # 主题
└── util/
    └── AppLog.kt                   # 统一日志（debug 打印、release 静默）
```

路由：`home`（首页）、`detail`（详情页）、`automation`（千问智发控制页）。

## 千问智发 + 语音听写流程

1. 开启无障碍服务、悬浮窗权限、麦克风权限。
2. 打开通义千问，悬浮按钮自动显示。
3. 点「千问智发」：读取输入框文字，前面拼接预设提示词，写回后自动点发送。
4. 点「🎤 语音」：调讯飞听写，识别结束后把「预设词 + 识别文字」填入输入框并自动发送。
5. 控制页里的「语音听写测试」可单独验证听写链路，不依赖目标 App。

## 讯飞 SDK 集成说明

讯飞 SDK 已经作为本地 AAR 打进工程，不需要再单独下载 MSC 或 SparkChain SDK。

```text
app/libs/SparkChain.aar
```

依赖声明在 `app/build.gradle.kts`：

```kotlin
implementation(files("libs/SparkChain.aar"))
```

鉴权三元组（AppID / APIKey / APISecret）不在代码里，也不显示在界面上，而是从本地文件读取：

```text
app/src/main/assets/spark_keys.properties
```

这个文件已经加入 `.gitignore`，不会提交到仓库。格式如下：

```properties
spark.appId=你的APPID
spark.apiKey=你的APIKey
spark.apiSecret=你的APISecret
```

所以拉取代码后，只需要本地重建这一个密钥文件，不需要重新下载 SDK。

## 运行要求

- 使用真实安卓手机（`arm64-v8a`）。`x86_64` 模拟器会因为缺少 `libSparkChain.so` 而崩溃，SparkChain 不支持该架构。
- 手机开启开发者选项里的 `USB 调试`、`USB 调试（安全设置）`、`USB 安装`。
- 需要授权：无障碍服务、悬浮窗、麦克风、网络。
- 语音听写需要联网。

## 关键权限

`AndroidManifest.xml` 中已声明：

```text
SYSTEM_ALERT_WINDOW（悬浮窗）
RECORD_AUDIO（麦克风）
INTERNET / ACCESS_NETWORK_STATE / ACCESS_WIFI_STATE（网络）
```

并注册了 `MyAccessibilityService` 无障碍服务。

## 常见问题

`libSparkChain.so not found`：当前设备不是 `arm64-v8a`，请换真机。

`18801 / websocket 401`：鉴权失败，检查 `spark_keys.properties` 三项是否来自同一个已开通「语音听写」能力的应用。

`INSTALL_FAILED_USER_RESTRICTED`：小米把「通过 USB 安装应用」关了，去开发者选项打开即可。

## 日志

业务日志统一走 `util/AppLog.kt`，debug 构建输出到 Logcat，release 构建静默。悬浮窗与语音识别相关日志 tag 为 `QianWenBot`。
