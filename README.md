# ClickSound / 点击音效

一个 Android 全局点击音效工具。通过系统无障碍服务监听界面点击事件，并使用 `SoundPool` 低延迟播放用户导入的音效。

> 注意：本项目不是只在本 App 内点击发声，而是借助 Android 无障碍服务监听其他普通 App 的点击事件。

## 功能

- 全局监听普通界面点击并播放音效
- 支持导入 `wav`、`mp3`、`ogg`
- 导入后支持试听、删除、设为固定音效
- 支持随机播放 / 固定播放
- 支持总开关
- 支持应用内音量调节
- 音效跟随系统“音乐、视频、游戏”媒体音量
- 支持“音效重叠”开关
- 无用户音效时自动使用内置默认“滴”声
- 自动检测无障碍服务状态，并可跳转系统无障碍设置
- 80ms 点击防抖，避免重复触发
- 忽略本应用内部点击，避免试听时与全局音效叠加

## 技术栈

- 语言：Kotlin
- 平台：Android 原生
- UI：XML 布局 + 原生 View
- 点击监听：`AccessibilityService` + `TYPE_VIEW_CLICKED`
- 音效播放：`SoundPool`
- 文件导入：系统文件选择器 SAF（`ACTION_OPEN_DOCUMENT`）
- 配置保存：`SharedPreferences`
- 音效存储：应用私有目录 `filesDir/click_sounds`

## 核心文件

```text
app/src/main/kotlin/com/example/clicksound/
├── MainActivity.kt
├── ClickAccessibilityService.kt
└── SoundEngine.kt

app/src/main/res/
├── layout/activity_main.xml
├── xml/accessibility_service_config.xml
└── values/strings.xml
