# BiliPureCDN (LibXposed API 102)

低功耗 B 站 Android PCDN 拦截、跨节点池自由多选 BTR 加速与不断流多线路直播加速模块。

## v1.3.0 核心改进
- **不断流多线路直播加速**：
  - 新增「直播线路」池与「启用不断流多线路直播加速」开关。
  - **首包前秒切、首包后锁流**：FLV 直播仅在首包到达前 3.5s 内自动顺延切换多条 `gotcha` 线路；首包送达后立即锁定该连接并保持 30s 读超时，绝不在中途插写第二个 HTTP 200 响应头（根治旧插件直播断流问题）。
  - **HLS 安全旁路 + 原生备选扩充**：`.m3u8` 播放列表不走 `127.0.0.1` 回环（避免相对分片路径 404），改为在播放器备选列表层面扩展官方 `gotcha` 备线并保留 `originalUrl` 末尾兜底。
- **跨节点池自由多选与自定义节点**：大陆主干、港澳台/海外、地方池与自定义节点可自由混选并自动豁免 BCache 拦截。

## 云端编译
推送到 `main` 分支后，GitHub Actions（`.github/workflows/build.yml`）会自动跑单元测试、构建并签名 APK，
产物在该次运行的 Artifacts 中下载。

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

上游 v1.3.0 源码包存在以下编译错误，推送前已修复：

| 文件 | 问题 | 修复 |
|---|---|---|
| `core/CdnClassifier.kt` | 9 处 `Regex("^\d...")` 用单反斜杠，Kotlin 普通字符串不允许 | 改为原始字符串 `"""..."""` |
| `core/CdnNodeCatalog.kt` | `HOST_REGEX` 同类单反斜杠 | 改为原始字符串 |
| `ui/MainActivity.kt` | 字符串字面量被压成真实换行，跨行未闭合 | 恢复为 `\n` 转义续行 |
| `core/CdnClassifier.kt` | `classify()` 中端口启发式排在 MCDN 判断之前，`mcdn.bilivideo.cn:8082` 被误判为 PCDN | MCDN 判定前置 |

修复后本地 `assembleRelease testDebugUnitTest` 通过，12/12 单测绿。

## 版本历史

- **v1.3.0** — 不断流多线路直播加速（首包前秒切 / 首包后锁流）+ 跨节点池多选
- **v1.2.0** — 跨节点池自由多选加速节点

## License

上游未声明许可证；本仓库为个人构建用途。若原作者提出异议请联系删除。

