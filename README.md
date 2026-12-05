# miuix-demo

一个最小的 Miuix Android Demo：**全部在 GitHub Actions 云端构建**，本地不需要装 Android SDK、Gradle、Kotlin。

## 这是什么

用 [Miuix](https://github.com/compose-miuix-ui/miuix) `0.9.5-rc04` 做的两个页面小 App：

- **首页**：`SmallTitle` 分组标题 + `Card` 卡片 + `Button` 计数按钮
- **关于**：纯文本卡片，写着版本信息
- 底部 `NavigationBar` 两个 item 切换页面，顶部 `SmallTopAppBar` 跟着变标题
- 明暗主题跟随系统（`ThemeController(ColorSchemeMode.System)`）

## 目录结构

```
.
├── .github/workflows/build.yml        # CI：装 SDK + 编译 + 上传 APK
├── build.gradle.kts                   # 根：只声明插件版本
├── settings.gradle.kts                # 仓库源 + 模块
├── gradle.properties
└── app
    ├── build.gradle.kts               # 依赖 + compileSdk 37.2
    └── src/main
        ├── AndroidManifest.xml
        ├── res/values/themes.xml
        └── kotlin/com/example/miuixdemo
            ├── MainActivity.kt         # 入口，只做 enableEdgeToEdge + setContent
            └── App.kt                  # 全部 UI 都在这一个文件里
```

**想学的话只看 `App.kt` 一个文件就够了**，177 行，全部 UI 逻辑都在里面。

## 拿 APK

1. 进仓库的 **Actions** 标签
2. 点最新的 `Build APK` 运行
3. 页面底部 **Artifacts** 里下载 `miuix-demo-apk.zip`
4. 解压得到 `app-debug.apk`，传到手机安装（debug 包，需要允许未知来源）

## 几个必须知道的版本约束

| 项 | 值 | 为什么 |
|---|---|---|
| `compileSdk` | **37 + minorApiLevel 2** | Miuix 的 AAR 元数据硬要求 `minCompileSdk=37` / `minCompileMinorSdk=2`，写成 37 或 37.2 都会被拒 |
| AGP | 9.5.3 | 上游 rc04 用的就是它 |
| Kotlin | 2.5.0 | Miuix rc04 是 Kotlin 2.5.0 编的；AGP 9.5 自带 2.2.10，太低，所以要显式顶版本 |
| Gradle | 9.9.3 | 上游对齐 |
| JDK | 21 | 上游对齐 |
| `minSdk` | 24 | Miuix 核心模块的基线 |

### AGP 9 的两个坑

1. **不能再 apply `org.jetbrains.kotlin.android`**。AGP 9 内置 Kotlin 编译，再应用会直接报
   `Cannot add extension with name 'kotlin', as there is an extension already registered with that name`。
   根 `build.gradle.kts` 里写 `apply false` 只是为了把 KGP 版本顶到 2.5.0，不是真的应用它。
2. **`android.kotlinOptions` 已被删除**。要设 Kotlin 编译选项得用顶层 `kotlin { compilerOptions { ... } }`；
   本项目直接靠 `compileOptions` 推导 jvmTarget，更省事。

## 和旧版 Miuix 的差异（如果你看过别的教程）

- rc04 起 **`miuix-icons` 被删了**，图标改用 `miuix-icons-symbol`，写法是 `MiuixIcons.Symbol.xxx`
- `MiuixIcons.Symbol.*` 是 `VariableSymbol` 不是 `ImageVector`；`NavigationBarItem` 只吃 `ImageVector`，
  所以要 `.toImageVector()` 转一次，并用 `remember` 缓存
- 没有 `MiuixTheme.typography` / `MiuixTheme.colors`，只有 `MiuixTheme.textStyles` / `MiuixTheme.colorScheme`
- `Card` 没有 `shape` / `elevation` / `border`，只有 `cornerRadius` / `insideMargin` / `colors`
