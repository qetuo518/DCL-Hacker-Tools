# DCL 黑客工具 · DCL Hacker Tools

> 装进口袋里的安全测试工具 —— 一个基于 Shizuku、**免 Root** 的 Android 安全测试工具箱。

![platform](https://img.shields.io/badge/platform-Android%208.0%2B-brightgreen)
![minSdk](https://img.shields.io/badge/minSdk-26-blue)
![license](https://img.shields.io/badge/license-MIT-green)
![version](https://img.shields.io/badge/version-1.1.0-informational)

界面采用 Material 3 明亮风格，以**功能选择**为主，不需要记命令行参数，点几下就能跑完一次常规安全测试。
所有能力通过 Shizuku 以 shell 身份执行，**无需 Root，也无需解锁 Bootloader**。

---

## 功能

| 功能 | 说明 |
| --- | --- |
| **局域网扫描** | 扫描当前 Wi-Fi / 热点网段，列出在线设备（IP、MAC、在线状态、常见端口），点击卡片可继续操作 |
| **服务探测** | 对目标设备执行 Nmap 服务/版本识别，扫描中显示实时日志，完成后自动收起日志并展示图形化端口开放面板 |
| **压力测试** | 16 并发、可指定端口的有界压测，输出请求数、成功率、平均延迟与速率 |
| **网站目录爆破** | DIRB 图形化封装，自动补全协议，实时统计命中路径，可切换自定义字典 |
| **SQLMap 注入检测** | 图形化 SQLMap：注入检测 / 枚举数据库 / 枚举数据表 / 导出数据，可设参数、检测深度 |
| **九头蛇登录审计** | 图形化 Hydra：SSH / MySQL / FTP / Telnet / HTTP 基本认证 弱口令检测；HTTP 模式先预检 401 + Basic 质询并支持自定义认证路径，命中后直接展示凭据 |
| **压缩包暴力破解** | John the Ripper：选择 ZIP / RAR，用内置或自定义字典恢复密码 |
| **WiFi 工具** | 进入即通过 Shizuku 扫描周边 WiFi 并显示当前连接信息，支持信息查看与当前网络压力测试 |
| **字典生成器** | 按字符集预设/自定义字符集与长度范围穷举生成密码字典，支持固定前后缀、条数上限、自定义输出目录（工作目录 / 下载目录 / 任意绝对路径），可直接用作九头蛇或哈希爆破字典 |
| **哈希识别与爆破** | 自动识别 MD5/NTLM、SHA 系列、bcrypt、phpass、$1$/$5$/$6$ 等常见哈希类型，也可手动指定类型，调用 John the Ripper 用内置或自定义字典恢复明文 |

内置工具链（随 APK 一起打包，首次启动自动释放到 `/data/local/tmp/dcl_hacker_tools`）：
`nmap`、`hydra`、`dirb`、`sqlmap`（含 Python 运行时）、`curl`、`john`（含 `zip2john` / `rar2john`），以及 Python 3.14 运行时（用于字典生成与 SQLMap）。

内置字典：

- 密码字典 `password.lst`：SecLists `xato-net-10-million-passwords-1000000.txt`（约 8 MB / 100 万条）
- 目录字典 `common.txt`：SecLists `DirBuster-2007_directory-list-lowercase-2.3-big.txt`（约 13 MB / 118 万行）

两项都可以在界面上替换为自己的字典。

---

## 运行要求

1. Android 8.0（API 26）及以上，**arm64** 设备。
2. 安装并启动 [Shizuku](https://shizuku.rikka.app/)（通过无线调试或 ADB 启动服务）。
3. **首次进入必须授予 Shizuku 权限**，未授权会停留在浅色授权拦截页，无法进入主界面。
4. 高版本 Android 需要「应用列表」可见性才能检测 Shizuku，本项目已在 Manifest 中声明 `QUERY_ALL_PACKAGES`。

首次启动会把约 45 MB 的运行时解压到 `/data/local/tmp/dcl_hacker_tools`（解压后约 130 MB），请预留空间。

---

## 构建

环境：JDK 17、Android SDK（compileSdk 36 / build-tools 36.0.0）、Gradle 9.x。

```bash
export JAVA_HOME=/path/to/jdk17
export ANDROID_HOME=/path/to/android-sdk
export ANDROID_SDK_ROOT=$ANDROID_HOME
./gradlew :app:assembleRelease
```

产物：`app/build/outputs/apk/release/app-release.apk`

签名：仓库**不包含**签名密钥（`keystore/` 已在 `.gitignore` 中排除）。
如需发布自有签名版本，请在 `keystore/keystore.properties` 中配置：

```properties
storeFile=../keystore/your-release.jks
storePassword=******
keyAlias=******
keyPassword=******
```

或直接改用 `assembleDebug` 生成可安装的调试包。

### 运行时资产

`app/src/main/assets/tools-aarch64.bin` 是 gzip 压缩的 tar 包，顶层目录为 `usr/`（aarch64 可执行文件 + 共享库 + 字典）。
**扩展名必须是 `.bin`**：AGP 会自动处理 `.tar.gz` 导致资源被改名/解压。

如需替换其中的工具或字典，解包 → 修改 → 重新打包并升级 `ToolEngine.BUNDLE_VERSION`：

```bash
mkdir -p /tmp/dclrt && tar -C /tmp/dclrt -xzf app/src/main/assets/tools-aarch64.bin
# 修改 /tmp/dclrt/usr/...
tar -C /tmp/dclrt -czf app/src/main/assets/tools-aarch64.bin usr
```

`BUNDLE_VERSION` 变化后，已安装的设备会在下次启动时重新释放运行时。

---

## 项目结构

```
app/src/main/java/dclnb/hacker/tools/
├── MainActivity.java      # 全部界面：Shizuku 授权门禁 + 功能中心 + 8 个功能页
├── ToolEngine.java        # Shizuku 进程启动、运行时释放、脚本构造、文件推送
├── LanScanner.java        # 局域网设备发现（ARP 扫描 + 本机识别 + 端口探测）
├── WifiScanner.java       # WiFi 扫描（Shizuku IWifiManager + WifiManager + shell 兜底）
└── StressTester.java      # 有界并发压力测试
```

## 技术要点

- **免 Root 执行**：通过 `Shizuku.newProcess(String[], String[], String)`（反射调用，13.1.5 中为 private）启动 `sh -c`，配合 `Session.stop()` 中断任务。
- **运行时释放**：Shizuku 侧 `tar -xzf -` 边收边解，避免在应用私有目录占用双份空间；只对关键二进制做单点 `chmod`，不做递归 `chmod`（Android toybox 会跟随失效软链接而报错）。
- **大输出处理**：输出按块回传，UI 侧做 ANSI 转义清理与长度上限截断，避免 OOM。

---

## 免责声明

本项目仅供**已获授权的安全测试、教学与研究**使用。
请在你拥有或已获得书面授权的系统上使用；未经授权对他人系统进行扫描、爆破或数据导出可能违反法律，后果由使用者自行承担。
作者不对任何滥用行为负责。

## 第三方组件与许可

本项目以 MIT 协议开源，但打包进 APK 的第三方工具各自遵循其原始许可，请一并遵守：

| 组件 | 许可 |
| --- | --- |
| Nmap | Nmap Public Source License (GPLv2 派生) |
| Hydra | AGPL-3.0 |
| DIRB | GPL-2.0 |
| SQLMap | GPL-2.0 |
| cURL | curl License |
| John the Ripper (Jumbo) | GPL-2.0 |
| SecLists 字典 | MIT |
| Shizuku API | Apache-2.0 |
| Termux 运行时组件 | 各组件原始许可 |

分发或商用前请自行核对上述许可的合规要求。