# 语燕输入法 · Android

只为输入而存在 —— 基于 [Rime 引擎](https://github.com/rime/librime) 的离线中文输入法，支持九宫格、全键盘、双拼、手写、笔画，不获取网络权限，输入数据不上传。

- 官网与完整介绍：<https://www.emzz.cn/>
- 隐私政策：<https://www.emzz.cn/privacypolicy.html>（仓库内镜像：[privacypolicy.md](./privacypolicy.md)）

## 三端一览

三端各自成仓，共用同一套 Rime 引擎与词库，均为 **clone 即可构建**：

| 平台 | 包名 | 形态 | 仓库 |
|---|---|---|---|
| Android | `com.yuyan.pinyin` | 输入法服务 | [gurecn/YuyanIme-android](https://github.com/gurecn/YuyanIme-android)（本仓库） |
| iOS | `com.yuyan.pinyin` | 主应用 + 键盘扩展 | [gurecn/YuyanIme-iOS](https://github.com/gurecn/YuyanIme-iOS) |
| HarmonyOS | `com.yuyan.pinyin.hm` | 输入法定制扩展 | [gurecn/YuyanIme-ohos](https://github.com/gurecn/YuyanIme-ohos) |

## 安装

- 直接下载安装包：[GitHub Releases](https://github.com/gurecn/YuyanIme-android/releases)，国内可用 [Gitee Releases](https://gitee.com/gurecn/YuyanIme-android/releases)。
- 应用市场：华为应用市场**上架后更新**，Google Play**上架后更新**。

扫码下载：

| GitHub | Gitee |
|---|---|
| ![github](images/download/github.png) | ![gitee](images/download/gitee.png) |

## 功能概览

全拼（九宫格 / 全键）、双拼（小鹤、智能 ABC、自然码、紫光、微软、搜狗、乱序 17）、手写、五笔画、智能英文；
单手键盘、悬浮键盘、键盘数字行、深色主题自动切换；
剪切板联想、常用语、符号与花漾字、全面屏导航栏优化、隐藏输入法图标。

逐项功能与三端差异见官网。

## 目录结构

```
YuyanIme/
├── app/          应用壳：Application、输入法声明、method.xml
├── imesdk/       输入法核心：键盘 UI、候选与方案管理、词库与预编译库
│   ├── libs/                         libyuyanime.so / libyuyanwriting.so
│   └── src/main/assets/rime/         编译好的词库（build/*.bin）与 opencc 映射
├── images/       文档配图与下载二维码
└── keystore/     签名材料（已 gitignore，不入库）
```

Gradle 侧两个模块：`:app` 依赖 `:imesdk`（见 `settings.gradle`）。

## 编译构建

### 环境要求

| 项 | 值 |
|---|---|
| JDK | OpenJDK 17 |
| Gradle | 8.13（wrapper 自带，无需本机安装） |
| Android Gradle Plugin | 8.12.2 |
| Kotlin | 2.3.0 |
| compileSdk / targetSdk / minSdk | 36 / 36 / 23 |
| IDE | Android Studio Rabbit 2 2026.2.2 |

### 命令行

```sh
git clone git@github.com:gurecn/YuyanIme-android.git
cd YuyanIme-android
export ANDROID_HOME=~/Library/Android/sdk   # Windows 改成自己的 SDK 路径
./gradlew assembleDebug
```

产物在 `app/build/outputs/apk/debug/yuyanIme_<versionCode>_debug.apk`。未配置签名材料时，debug 变体使用 AGP 自带的调试证书，可直接安装调试。

### Android Studio

导入根目录即可，IDE 会自动配置 Android 开发环境；选择目标设备后运行，设备会自动安装并启动语燕输入法。

### 发布签名

发布签名需自备证书。在项目根目录新建 `keystore/`，放入 `*.jks` 与 `keystore.properties`：

```properties
storeFile=keystore/your-release.jks
storePassword=testPassword
keyAlias=testalias
keyPassword=testPassword
```

`keystore/` 整个目录已在 `.gitignore` 中，**不要提交任何密钥材料**。

## 已知问题

- **小米手机键盘菜单点击设置无反应**：跳转应用界面需借助`后台弹出界面`权限，请手动开启：设置 → 应用管理 → 语燕输入法 → 权限管理 → 允许`后台弹出界面`。
- **三星手机按键音量调节无效**：本应用以系统`通知`音量作为按键音量基准，三星则跟随`系统`音量；手机静音时无按键音。

## 许可证与授权声明

本仓库源码依据 [BSD-3-Clause License](./LICENSE) **永久免费开源**（含商用，无需公开你的项目源码），采用**双授权模式**：

**一、开源代码（BSD 3-Clause）** — 可自由使用、研究、修改、分发本仓库公开源码，分发时需保留版权声明与免责声明。

**二、预编译库（`.so`）不适用 BSD** — 内置技术保护措施：

- *未获商业授权*：可集成调试、测试、试用；**不得擅自修改或更换应用包名**，否则核心验证失败，输入功能无法初始化。
- *获得商业授权*：为你指定的包名提供专属预编译库，解除试用期与包名绑定限制。

上述限制**仅针对我们分发的闭源 `.so`**。本仓库公开的是上层调用框架与接口层代码，**不含**对 librime 核心的优化与修改；若需不受包名限制的核心库，可自行改造上游 [librime](https://github.com/rime/librime)（同为 BSD 3-Clause），或联系作者获取商业授权版本。

上游 librime 的完整版权声明见 [NOTICE](./NOTICE)。

## 鸣谢

感谢以下优秀的开源社区贡献：
- [RIME](http://rime.im)
- [同文输入法](https://github.com/osfans)
- [小企鹅输入法](https://github.com/fcitx5-android/fcitx5-android)
- [雾凇拼音](https://github.com/iDvel/rime-ice)
- [白霜拼音](https://github.com/gaboolic/rime-frost)

## 反馈与联系

遇到问题欢迎提 [issue](https://github.com/gurecn/YuyanIme-android/issues)、应用内反馈或邮件：<gurecn@163.com>。  
更多资源：<https://github.com/gurecn>

## Star History

[![Star History Chart](https://api.star-history.com/svg?repos=gurecn/YuyanIme-android&type=Date)](https://star-history.com/#gurecn/YuyanIme-android&Date)
