# ZV Link

**用 Android 手机挑选 Sony ZV-E10 II 存储卡里的照片，也能把手机当作无线监视器和快门。**

[下载 v0.1.4 签名 APK](https://github.com/CREAYBOYLOVE/ZV-Link/releases/download/v0.1.4/ZV-Link-0.1.4-release.apk) · [版本说明与校验值](https://github.com/CREAYBOYLOVE/ZV-Link/releases/tag/v0.1.4) · [连接及故障排查](docs/GUIDE.md) · [English](docs/EN.md)

ZV Link 是一款独立开发的开源相机助手，使用 Kotlin 和 Android 原生控件。手机直接加入相机热点，拍完后先看缩略图，挑好再传。无需账号、云端服务或家庭路由器。感谢 [alpha2go](https://github.com/Knallli/alpha2go) 公开 Sony 相机通信实现，ZV Link 将其中的 Go 协议代码改写为 Kotlin，并针对 ZV-E10M2 做了真机适配。

> **预发布版** · Android 10 及以上。实测组合为 ZV-E10M2 固件 1.02 和一台 Android 16 手机。真机验证使用 Debug 构建，签名 Release 已通过构建和验签，尚未单独上机。请先用一组非重要照片测试，并保留存储卡原件。

## 第一次用，先传一张

1. 在 [Releases](https://github.com/CREAYBOYLOVE/ZV-Link/releases) 下载文件名以 `-release.apk` 结尾的附件。手机提示时只为本次使用的安装来源授权。GitHub 自动生成的 Source code 压缩包用于开发。
2. 打开机身的 **网络 → 连接/遥控拍摄 → 遥控拍摄功能 → 遥控拍摄**，设为开。进入 **Wi-Fi Direct 信息**，保持机身唤醒。
3. 在手机 Wi-Fi 设置中加入同名热点，输入机身显示的热点密码。系统提示无法访问互联网时选择保持连接。无需关闭移动数据。
4. 打开 ZV Link，点 **连接相机**。在实测的直连模式下无需填写 IPv4、访问用户名或指纹。不要关闭访问认证。遇到 SSH 提示请先核对连接模式，详见 [连接指南](docs/GUIDE.md)。
5. 打开 **照片相册**，勾一张同时有 JPEG 和 ARW 的照片。点 **下载 → JPEG + RAW**，核对文件数和容量，再确认。缺少任一格式的组合会跳过。
6. 在文件管理器检查 `Pictures/ZV Link/JPEG/` 和 `Pictures/ZV Link/RAW/`。系统相册可能无法显示 ARW，可以用支持 Sony RAW 的工具打开。系统拒绝写入时，可在设置里选择有写入权限的本地文件夹。

## 快速挑片

| 手势 | 结果 |
| --- | --- |
| 轻点缩略图右上角圆圈 | 勾选或取消这一张 |
| 长按圆圈，向后跨行拖动 | 按网格顺序连续勾选，停在上下边缘可滚动 |
| 在同一次拖动中往回滑 | 缩小选择范围，保留原来勾好的照片 |
| 另起一次向上拖动 | 批量取消选中 |
| 点缩略图，左右滑动 | 全屏逐张浏览，双击或双指缩放，右下角打勾 |
| 查看已选 | 复查照片，拖动可批量取消，返回全部照片继续挑选 |

浏览优先读取缩略图或 ARW 内嵌的 JPEG 预览。预览清晰度不代表 RAW 分辨率。原图仅在手动确认后传输，JPEG 与 ARW 独立判断重复。应用不提供删除卡上照片、自动导入全部照片或视频下载。

## 遥控拍摄

退出相册后再进入遥控拍摄。建议在机身把 **静态影像保存目的地** 设为 **仅拍摄装置**。当相机报告双端保存且允许调整时，应用会在拍照前尝试切换到仅存卡，确认回读后拍摄，退出时不会自动恢复原设置。

- **白键** · 短按拍照，按住半按对焦，松开拍摄，滑出按钮取消。橙圈表示半按，合焦结果以机身为准。
- **红键** · 开始或停止机身录像。初次建议在视频档试录。录像期间先停录再拍照。断线或退出页面不会主动停止录像，务必查看机身 REC 状态。
- **取景** · 点画面隐藏或恢复控件，用 ↻ 选择自动、横屏或竖屏。横屏保留画面比例，左侧滚动参数，右侧控制拍摄。
- **参数** · ISO、光圈、快门、EV、白平衡、AF 和模式选项来自机身。只读或没有可选值的项目不可调。各模式下的实际效果尚未逐项验证。

## 使用边界与隐私

- 通过 Android Wi-Fi 网络与相机通信。实测直连会话没有 SSH 加密层，请使用自己控制的相机热点。其他固件和 SSH 分支尚未验证。
- 蓝牙仅用于可选扫描。尚无 Sony 私有蓝牙配对、唤醒、扫码连接或自动优选 5 GHz。旧版 Android 的附近设备扫描可能需要定位权限。
- 应用使用本地存储、系统文件选择器及传输前台服务。无广告、分析 SDK 或照片上传功能。请勿公开带有网络地址、凭证、设备标识或私人文件名的诊断日志。
- 已实现分段读取、暂停和继续。换卡、进程回收、长时间锁屏后的恢复尚未充分测试。若出现写卡提示，请等机身存取灯熄灭后再处理。
- [测试数据与限制](docs/TESTING.md) · [使用、排障与签名构建](docs/GUIDE.md) · [参与贡献](CONTRIBUTING.md) · [版本记录](CHANGELOG.md)

## 从源码构建

用 Android Studio 打开仓库根目录，安装 Android SDK 36，并设置 Gradle JDK。已验证环境为 Windows、JBR 25、AGP 9.4.1 和 Gradle Wrapper 9.6.0。首次构建需要联网。

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

macOS 或 Linux 可运行 `./gradlew testDebugUnitTest assembleDebug`。调试包在 `app/build/outputs/apk/debug/app-debug.apk`。Debug 包名为 `link.zv.debug`，Release 为 `link.zv`，数据独立。自行签名的 APK 无法覆盖不同签名的发行版。

## 许可证与致谢

项目采用 [Apache License 2.0](LICENSE)。保留了 [上游 NOTICE](NOTICE) 和代码中的改写说明。[第三方来源](docs/ATTRIBUTION.md) 列出了原始提交、协议参考、依赖及许可。欢迎在保留署名和许可的前提下继续改进。

Sony、Alpha 和相关产品名称归各自权利人所有。本项目与 Sony 无隶属关系，未获 Sony 官方背书。
