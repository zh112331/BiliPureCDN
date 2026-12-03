# BiliPureCDN (LibXposed API 102)

低功耗 B 站 Android PCDN 拦截与跨节点池自由多选 BTR 并发加速模块。
本模块为个人AI自己生成并使用模块，觉得还可以就放上面开源了，目前比较稳定。
有任何问题都可以提交issues

## v1.2.0 核心改进
- **跨节点池自由多选加速节点**：摒弃旧版「只能整池单选一个节点池」的限制，改为在大陆主干、港澳台/海外、地方运营商节点池与自定义节点中自由勾选任意节点组成加速池，并支持按池全选/取消、按需测速及自动增选最快 Top 3。
- **自定义节点与内置池无缝融合**：自定义节点支持单条添加/删除/独立勾选及标星设为首选主节点，可与任意内置节点混合加速。
- **白名单协同防误杀**：用户在「节点挑选」中主动勾选的地方 `cn-*` 或自定义节点会自动免受「屏蔽大陆省内 BCache」拦截，其余未勾选的劣质节点继续拦截。
- **完整保留低功耗与防 403 架构**：LibXposed API 102 (`exceptionMode=protective`)、MCDN 直接阻断、绝不伪造 Web Referer、BTR 默认关闭且空闲 15 秒回收线程。

## 云端编译
将本工程推送至 GitHub 仓库 `main` 分支后，GitHub Actions（`.github/workflows/build.yml`）会自动运行全部 JUnit 单元测试并构建签名好的 `BiliPureCDN-release.apk`。



## 适用范围

LSPosed 作用域：`tv.danmaku.bili`、`com.bilibili.app.in`、`com.bilibili.app.blue`、`tv.danmaku.bilibilihd`。



## License

上游未声明许可证；本仓库为个人构建用途。若原作者提出异议请联系删除。
