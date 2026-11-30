# JavaXposedRelay（关联启动）

一个 Xposed 模块：启动某个分组中的任意应用时，自动将同一分组内的其他应用恢复为启用状态（解冻）。

模块只注入 `system_server`（`android` 框架进程），不注入被启动的普通应用。

## 亲测设备

以下设备已实机验证可用：模块已启用、作用域勾选「系统框架」，系统 `relay_beat` 心跳正常写入，hook 已注入运行。

| 项目 | 实测版本 / 型号 |
| --- | --- |
| 设备 | OnePlus PKX110（一加 13T，型号 `PKX110`，设备代号 `OP60F5L1`） |
| 系统版本 | Android 15 / API 35，构建号 `PKX110_15.0.2.108(CN01)` |
| 内核 | `6.6.30-android15-8-g06c41a4a6e98-abogki395793266-4k` |
| Root / 框架载体 | KernelSU v3.2.5（`me.weishu.kernelsu`） |
| Xposed 框架 | NexAlloy / ReVanced Xposed 2.0.112（`io.github.chsbuffer.revancedxposed`） |
| 模块作用域 | 系统框架（`android`） |

## 工作原理

模块入口 `RelayEntry` 仅在 `packageName == "android"` 时安装 hook，挂载点为 `com.android.server.wm.ActivityStarter` 的全部 `execute` 方法。

```mermaid
flowchart LR
    A[启动任意应用] --> B[ActivityStarter.execute before]
    B --> C[取出 mRequest.intent 的目标包名]
    C --> D{包名在某个组内?}
    D -- 是 --> E[遍历同组其他应用]
    E --> F[setApplicationEnabledSetting ENABLED]
    D -- 否 --> G[不做处理]
    B --> H[写心跳 Settings.System relay_beat]
```

要点：

- 配置在 `system_server` 进程**本次开机内只读取一次**（首次触发启动时），之后全部走内存缓存。保存分组后必须重启系统或软重启框架才会生效。
- 通过 `XSharedPreferences` 读取本模块私有 `SharedPreferences` 的原始 XML；界面保存后会用反射补上配置文件的 others 读权限，避免 `system_server` 读取时遇到 `EACCES`。
- 解冻使用 `PackageManager.setApplicationEnabledSetting(..., ENABLED, DONT_KILL_APP)`；调用前清除 Binder 调用方身份，避免包可见性过滤或 `SettingsProvider` 拒绝。
- 每次 execute 触发最多写一次心跳，60 秒节流；主界面据此显示“模块运行中”或“模块未运行”。

## 功能特性

- 分组管理：创建、编辑、删除启动组，组内应用数量实时显示。
- 应用选择：按应用名或包名搜索，已选应用排在列表前面。
- 互斥归属：同一个应用只能属于一个组；其他组已占用的应用不会出现在候选列表中。
- 空组自动清理：组内没有应用时不保存该组，后续组自动补位。
- 模块状态提示：主界面显示模块是否运行及最近一次活动时间。
- 列表全量可见：声明 `QUERY_ALL_PACKAGES`，满足 Android 11+ 的应用枚举需求。

## 环境要求

- Android 8.0 / API 26 及以上（`minSdk 26`，`targetSdk 35`）。
- 已安装 Xposed 兼容框架（如 LSPosed），模块 API 版本不低于清单声明的 `xposedminversion=93`；编译时使用 `libs/api-82.jar`（仅编译期依赖）。
- 模块作用域需勾选「系统框架」（`android`），清单已声明 `xposedscope` 仅包含 `android`。
- 需要框架可用的设备环境（root / 框架已激活）。

## 安装与启用

1. 安装 APK（应用名为「关联启动」）。
2. 打开应用，创建至少一个启动组并勾选应用。
3. 在 Xposed 框架中启用本模块，作用域勾选「系统框架」。
4. 重启系统或软重启框架，使 hook 与配置重新加载。
5. 回到主界面，状态行显示绿色「模块运行中」即表示 hook 已生效。

## 使用说明

- 主界面右上角 `+` 新建启动组；点击已有组进入编辑。
- 编辑页顶部搜索框支持应用名 / 包名过滤，点击条目切换选中状态，右上角「确定」保存。
- 组名按顺序自动生成：`启动组1`、`启动组2`……不支持自定义名称。
- 清空组内所有应用后保存，会删除该组。
- **每次修改分组后必须重启系统（或软重启框架）**，否则 `system_server` 仍使用旧配置。
- 状态行红色「模块未运行」表示未读取到心跳：请检查模块是否启用、作用域是否勾选了「系统框架」、设备是否已重启。

## 配置与存储

| 项 | 值 |
| --- | --- |
| SharedPreferences 文件 | `relay.xml`（应用私有目录） |
| 分组键 | `groups`，值为 JSON 二维数组 `[[package, ...], ...]` |
| 心跳键 | `relay_beat`（`Settings.System`，毫秒时间戳） |
| 备份 | `allowBackup=false`，清除应用数据会一并删除配置 |

组名不落盘，按索引实时计算，因此删除中间分组后名称自动重排。

## 项目结构

| 文件 | 职责 |
| --- | --- |
| `app/src/main/java/com/xposed/relay/RelayEntry.java` | Xposed 入口，限定只在 `android` 进程加载 hook |
| `app/src/main/java/com/xposed/relay/RelayHook.java` | `ActivityStarter.execute` hook、配置单次加载、心跳、解冻同组应用 |
| `app/src/main/java/com/xposed/relay/Util.java` | 目标包名解析、Application/ContentResolver 获取、解冻调用 |
| `app/src/main/java/com/xposed/relay/Config.java` | 分组配置读写、JSON 解析、prefs 权限修正、XML 原值读取 |
| `app/src/main/java/com/xposed/relay/MainActivity.java` | 启动组列表与模块状态展示 |
| `app/src/main/java/com/xposed/relay/GroupActivity.java` | 分组编辑、应用搜索与多选 |
| `app/src/main/assets/xposed_init` | Xposed 入口声明：`com.xposed.relay.RelayEntry` |
| `app/src/main/AndroidManifest.xml` | 模块元数据、作用域、权限与 Activity 声明 |
| `app/src/main/res/values/arrays.xml` | `xposed_scope` 作用域数组（仅 `android`） |
| `libs/api-82.jar` | Xposed API，`compileOnly` 依赖 |

## 构建

- JDK 17，Android SDK Platform 35，Android Gradle Plugin 8.11.1。
- 仓库未包含 Gradle Wrapper，可用 Android Studio 打开，或使用本地 Gradle 执行：

```bash
gradle :app:assembleRelease
```

- Release 产物：`app/build/outputs/apk/release/app-release.apk`。
- 注意：`release` 构建类型当前复用 `signingConfigs.debug`，即使用 debug 密钥签名，适合自行侧载，不适用于需要正式签名分发的渠道。
- 本地 Gradle 依赖需联网解析 `google()` 与 `mavenCentral()`；本仓库 `gradle.properties` 已配置本机代理。

## 已知限制

- 配置仅在开机后首次启动应用时读取，改组后不重启不会生效。
- hook 依赖 `ActivityStarter` 的内部字段（`mRequest`）与方法名，不同 Android 版本框架实现可能存在差异。
- 只有已安装的应用可被加入分组；已被禁用的应用仍会出现在候选中，解冻动作在启动时执行。
- 「模块运行中」仅代表心跳写入成功，不等同于每个 hook 分支都执行成功。

## 版本

当前版本：`1.0.0`（`versionCode 1`，Initial Release）。
