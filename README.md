# BiliPureCDN (LibXposed API 102)

低功耗 B 站 Android PCDN 拦截与跨节点池自由多选 BTR 并发加速模块。

## v1.2.0 核心改进
- **跨节点池自由多选加速节点**：摒弃旧版「只能整池单选一个节点池」的限制，改为在大陆主干、港澳台/海外、地方运营商节点池与自定义节点中自由勾选任意节点组成加速池，并支持按池全选/取消、按需测速及自动增选最快 Top 3。
- **自定义节点与内置池无缝融合**：自定义节点支持单条添加/删除/独立勾选及标星设为首选主节点，可与任意内置节点混合加速。
- **白名单协同防误杀**：用户在「节点挑选」中主动勾选的地方 `cn-*` 或自定义节点会自动免受「屏蔽大陆省内 BCache」拦截，其余未勾选的劣质节点继续拦截。
- **完整保留低功耗与防 403 架构**：LibXposed API 102 (`exceptionMode=protective`)、MCDN 直接阻断、绝不伪造 Web Referer、BTR 默认关闭且空闲 15 秒回收线程。

## 云端编译
将本工程推送至 GitHub 仓库 `main` 分支后，GitHub Actions（`.github/workflows/build.yml`）会自动运行全部 JUnit 单元测试并构建签名好的 `BiliPureCDN-release.apk`。

## 本地编译

```bash
# 需要 JDK 17 + Android SDK (compileSdk 35) + Gradle 8.11.1
gradle testDebugUnitTest --no-daemon
gradle assembleRelease --no-daemon
# 产物：app/build/outputs/apk/release/app-release-unsigned.apk
```

签名（可选，debug keystore 仅供直接侧载）：

```bash
BT=$ANDROID_HOME/build-tools/35.0.0
$BT/zipalign -f -p 4 app-release-unsigned.apk aligned.apk
$BT/apksigner sign --ks ~/.android/debug.keystore --ks-key-alias androiddebugkey \
  --ks-pass pass:android --key-pass pass:android --out BiliPureCDN-release.apk aligned.apk
```

## 适用范围

LSPosed 作用域：`tv.danmaku.bili`、`com.bilibili.app.in`、`com.bilibili.app.blue`、`tv.danmaku.bilibilihd`。

## 本仓库相对上游的本地修复

推送前修复了上游源码包的三处编译错误（上游 zip 内源码损坏）：

| 文件 | 问题 | 修复 |
|---|---|---|
| `core/CdnClassifier.kt` | 9 处 `Regex("^\d...")` 用单反斜杠，Kotlin 普通字符串不允许 | 改为原始字符串 `"""..."""` |
| `core/CdnNodeCatalog.kt` | `HOST_REGEX` 同类单反斜杠 | 改为原始字符串 |
| `ui/MainActivity.kt` | 三行字符串字面量被压成真实换行，跨行未闭合 | 恢复为 `\n` 转义续行 |
| `core/CdnClassifier.kt` | `classify()` 中端口启发式排在 MCDN 判断之前，导致 `mcdn.bilivideo.cn:8082` 被误判为 PCDN | MCDN 判定前置（单测覆盖） |

修改后本地 `clean assembleRelease testDebugUnitTest` 通过，12/12 单测绿。

## License

上游未声明许可证；本仓库为个人构建用途。若原作者提出异议请联系删除。
