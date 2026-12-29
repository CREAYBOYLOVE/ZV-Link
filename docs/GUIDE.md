## 第一次连接

1. 在相机插入存储卡，准备一组已知的 JPEG 和 ARW。退出 Creators’ App 的相机会话。
2. 在相机 MENU → 网络 → 连接/遥控拍摄 → 遥控拍摄功能 → 遥控拍摄，设为开。进入「Wi-Fi Direct 信息」。让相机保持在这个界面，不要进入智能手机配对。
3. 手机系统 Wi-Fi 选择屏幕上的 SSID，输入该页热点密码。若提示无互联网，选保持连接。可保留移动数据。频段由机身、地区和手机决定。若系统自动切回家里网络，请重新选择相机热点。
4. 回到 ZV Link，点「连接相机」。已测固件 1.02 的直连服务明确报告不需要 PTP 配对、此会话不支持 SSH。应用核对服务声明后直连，不用再输入用户名、访问密码、指纹或 IPv4。请使用相机自己的受保护热点，不要关闭机身安全设置。该模式依靠热点访问控制，PTP 本身没有 SSH 层的身份验证和加密。
5. 仅当其他连接方式明确要求 SSH 时，才在设置中使用 SSH 身份验证。用户名和访问密码来自机身「网络 → 网络选项 → 访问身份验证信息」，请注意区分热点密码。核对机身指纹，完全一致才确认。此分支未在本机型验证。成功后用 Android Keystore 保护本地连接信息，可在设置移除。
6. 也可先在设置点「发现相机 · 无需密码」。此步骤仅尝试 Sony DigitalImaging 服务发现，不能证明身份认证成功。蓝牙按钮只扫描广播名称，不会进行 Sony 私有配对。
7. 进入照片相册，先看 RAW 计数。轻点右上角圆圈勾选一张。长按圆圈，按从左到右、从上到下的顺序往后拖可连续勾选，原路回滑恢复之前的勾选。另起一次向上拖可批量取消。停在上下边缘可自动滚动。在「查看已选」中拖动会取消沿途选择。点图进入全屏，左右滑动、双击或双指缩放，右下角勾选。点下载，核对格式和缺失项，再确认。双格式选项跳过缺少任意一项的照片。
8. 默认 Pictures/ZV Link/JPEG 和 RAW。系统不接收 ARW 时在设置选择已授权的本地文件夹。共用文件夹以随机后缀防止覆盖。完成后对比卡和手机文件的字节数及 SHA-256，可在 Windows 使用 Get-FileHash -Algorithm SHA256。仅文件头和长度检查不能证明 RAW 完整。
9. 进入遥控拍摄前，在机身 MENU → 网络 → 连接/遥控拍摄 → 遥控拍摄设置 → 静态影像保存目的地，选择「仅拍摄装置」。避免机身在拍照后等待向手机回传。若遥控会话回报双端保存且提供可写的仅存卡选项，应用会在白键拍照前切为仅存卡，并核对回读。不会自动切回双端保存。待传标志不再锁定按钮。机身未就绪时暂停新拍摄，录像中保留停止入口。试录前把机顶开关切到视频档。听从机身的写卡提示。

### 横屏与拍摄手势

右下角 ↻ 可选自动旋转、横屏或竖屏。退出遥控页恢复系统方向。横屏左侧上下滑动查看参数，右侧为白色快门与红色录像键。单击画面隐藏或恢复全部控件。画面保持原比例，边缘可能留黑。按住白键让机身半按对焦，快门高亮圈表示正在半按，不保证合焦。松开拍一张，滑出按钮取消。短点也可拍摄。镜头及机身应启用 AF。

红键切换录像。刚拍照可直接点红键，应用等快门释放后最多约 2.3 秒再核对状态并发一次开录。退出遥控或断线时取消等待。录像期间需先停录再拍照。机身状态是最终依据。遇到超时或断线先在机身检查，避免重复触发。退出页面不会发送停止录像指令。正在写入期间不要拔卡、拔电池或强制断电，等存取灯熄灭后再处理。详见 [保存设置](https://helpguide.sony.net/ilc/2430/v1/zh-cn/contents/201h_remote_shoot_setting.html) 和 [插入或取出存储卡](https://helpguide.sony.net/ilc/2430/v1/zh-cn/contents/0002D_insert_memorycard.html)。

## 故障定位

- Wi-Fi 已连但 SSH 失败。确认当前热点来自遥控拍摄功能，机身仍处于唤醒状态，访问身份验证为开。若系统回到了家中网络，重新选择相机热点或用设置中的请求加入功能。只有已知相机 IPv4 时才手填。不要关闭安全保护。
- 指纹不符立即取消。首次核对超过 75 秒请重新连接。更换相机时先移除旧设备。
- 已认证但无列表。固件 1.02 使用 9212 切换传输模式，再读取标准 PTP 对象。浏览期间机身可能显示正在导入。请退出相册后再使用遥控。断线后重新连接并等待目录重新读取。
- 系统通知未显示时检查应用通知权限。传输中断后再次连接并读取同一卡片，核对后点继续。可从剩余照片重新勾选单一失败文件。手动取消会清理该批临时分段。
- 诊断入口在右上角设置。导出使用系统文件选择器。日志只记录阶段、时间、能力代码、错误类型和传输字节等，不记录明文口令、完整指纹、照片或取景 URL。

## 开发和签名

用 Android Studio 打开本目录。已验证 Windows、Android Studio 自带 JBR 25、SDK 36、AGP 9.4.1、Gradle Wrapper 9.6.0。设置 JAVA_HOME 和 ANDROID_HOME，运行以下命令。首次构建需要联网拉取依赖，应用运行不需要公网。

    .\gradlew.bat testDebugUnitTest assembleDebug
    .\Sign.ps1

Sign.ps1 在本 Windows 用户的 %LOCALAPPDATA%\ZVLink-signing 下使用 personal.p12 和 password.dpapi。后者由当前 Windows 账户 DPAPI 加密。不要提交、公开或删除。换机前应在原账户安全备份密钥和可恢复的密码至私人密码管理器，单独复制 DPAPI 文件无法保证换机解密。新环境自动创建的新密钥无法覆盖原签名。升级前增加 versionCode，务必核对发布签名证书 SHA256 为 ef86d7c28933a41556445eaedc88d0dbd36e448141803495240986a5eb19f49d。签名脚本只通过环境变量传给构建工具。Release 使用 R8，保留 SSH 反射类，忽略未使用的可选桌面组件。

## 开源项目与协议依据

- [alpha2go 固定版本](https://github.com/Knallli/alpha2go/tree/02883425c9445c653b2950210187cdd1547320c2) 的 Apache-2.0 协议实现改写成 Kotlin。沿用会话、属性、读卡、取景帧与按键时序。改动包括改用 Android Network、JSch、机型校验、手动确认、去除删除和非照片操作。LICENSE、NOTICE 随附。测试资源 a6700-9209.bin 只进单元测试。
- [alpha6700-ios](https://github.com/class-undefined/alpha6700-ios) 用于交叉核对发现和认证流程。[SonyPhotoTransfer](https://github.com/Morning-Sea/SonyPhotoTransfer) 主要实测初代机型，参考了 D8B1 缩略图属性和事件保活方式，未引入其 libptp 或 UI。
- [JSch](https://github.com/mwiede/jsch) 用于 SSH 主机密钥核对及 direct-tcpip 通道。录像状态编码参考 [公开属性表](https://github.com/Fireflaker/Sony-Camera-Image-Edge-REPLACEMENT/blob/main/ptp_property_reference.md)，本机型在一次启停中回读 0 → 1 → 0，更多状态尚待验证。
- [索尼遥控拍摄](https://helpguide.sony.net/ilc/2430/v1/zh-cn/contents/0903_pc_remote_function.html) · [访问身份验证信息](https://helpguide.sony.net/ilc/2430/v1/zh-cn/contents/221h_access_authentication_information.html) · [传送目标](https://helpguide.sony.net/ilc/2430/v1/en/contents/201h_transfer_select_on_camera.html)
- [Camera Remote Command](https://support.d-imaging.sony.co.jp/app/cameraremotecommand/en/index.html) 列明 ZV-E10M2。按页面下载入口选择地区，阅读许可并由本人决定是否接受，依页面要求申请或下载。取得资料后优先查 README 的机型接口、Command Reference 的 Compatibility、固件和操作限制。[Camera Remote SDK](https://support.d-imaging.sony.co.jp/app/sdk/en/index.html) 未打包进本应用。官方列出支持机型不代表第三方 Android 应用已取得全部无线访问能力。
