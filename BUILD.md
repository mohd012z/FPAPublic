# FPA 编译说明

本文说明如何从源码编译并打包 FPA。项目使用 Gradle 构建，Android 端为多模块工程，最终会由根工程的打包任务把各模块产物重新组装成完整 APK。

## 环境要求

- JDK 17
- Android SDK
  - `compileSdkVersion`：36（AppManager）、34（core、hook、stub、wrapper）
  - `minSdkVersion`：30（AppManager）、29（core、loader）
  - NDK：`26.2.11394342`（core）、`27.0.12077973`（lsplant、lsplantnoline）
  - CMake：`3.22.1`（AppManager、core）、`3.30.0`（lsplant、lsplantnoline）
- 可访问 Maven Central、Google Maven 与 JitPack 的网络环境

> 如果本机只安装了其它 3.30.x 版本的 CMake，可以通过 `-PfpaCmakeVersion=3.30.5` 覆盖 lsplant 使用的 CMake 版本。

### 配置 Android SDK

请在本机设置 Android SDK 路径，二选一：

1. 设置环境变量 `ANDROID_HOME` 或 `ANDROID_SDK_ROOT`。
2. 在工程根目录创建 `local.properties`（该文件已被 `.gitignore` 忽略，不会提交）：

```properties
sdk.dir=/path/to/Android/Sdk
```

Windows 下路径写成：

```properties
sdk.dir=C\:\\Android\\Sdk
```

## 构建未签名 APK

在工程根目录执行：

```bash
# Linux / macOS
./gradlew packageFpaReleaseUnsigned

# Windows
gradlew.bat packageFpaReleaseUnsigned
```

默认输出：

```text
release/~FPAApp-unsigned.Apk
```

## 构建签名 APK

### 使用自己的签名

```bash
./gradlew packageFpaRelease \
  -PfpaKeystore=/path/to/your-keystore.jks \
  -PfpaKeyAlias=your-alias \
  -PfpaKeyPassword=your-password
```

Windows 下：

```powershell
.\gradlew.bat packageFpaRelease -PfpaKeystore=C:\path\your-keystore.jks -PfpaKeyAlias=your-alias -PfpaKeyPassword=your-password
```

也可以把配置写进 `gradle.properties`（注意不要提交真实密码）：

```properties
fpa.signing.keystore=/path/to/your-keystore.jks
fpa.signing.alias=your-alias
fpa.signing.password=your-password
```

### 未配置签名时使用内置调试签名

仅当 `keystore`、`alias`、`password` 均未配置时，打包任务才会使用仓库内置的调试签名。部分配置或无效配置会导致构建失败，不会回退到调试签名：

- 文件：`gradle/fpa_debug.keystore`
- 别名：`androiddebugkey`
- 密码：`android`

此调试签名仅用于本地测试与调试，请勿用于正式发布。使用调试签名打包时：

- FPA 管理器启动后会弹出「调试版本」提示；
- 被处理的目标 App 启动后会 Toast 提示「此App由调试版FPA生成,仅供测试使用」。

默认输出：

```text
release/~FPAApp.Apk
```

## 运行时签名校验

`libfpacore.so` 在编译时会把当前签名配置的**证书 SHA-256** 写入二进制。目标 App 启动时会校验已安装的 `fun.fpa` 管理器签名证书，不一致会直接终止进程。

因此：

- 构建时使用的签名配置必须与最终安装的 FPA 管理器签名一致。
- 不要构建完成后再用其它 key 重新签名，否则目标 App 启动会失败。
- 使用内置调试签名构建时，会自动写入调试证书指纹；使用自定义签名时，会自动写入对应证书指纹，无需手动修改任何常量。

## 打包工具

仓库不附带 `android.jar`、`d8.jar`、`apksigner.jar`、`zipalign.exe` 等第三方构建工具。打包前请通过以下属性指向本机 Android SDK 中的对应文件：

- `-Pfpa.tools.d8=...` 或 `-PfpaD8=...`
- `-Pfpa.tools.androidJar=...` 或 `-PfpaAndroidJar=...`
- `-Pfpa.tools.zipalign=...` 或 `-PfpaZipalign=...`
- `-Pfpa.tools.apksigner=...` 或 `-PfpaApksigner=...`

也可以直接把这些文件放到工程根目录（文件名保持 `d8.jar`、`android.jar`、`zipalign.exe`、`apksigner.jar`），它们已被 `.gitignore` 忽略。

## 校验打包内容

```bash
./gradlew verifyFpaPackaging
```

该任务会检查最终 APK 是否包含运行所需的 `extra/*.dex` 与 `extra/*.so`。

## 清理构建产物

```bash
./gradlew clean
rm -rf release
```

Windows 下删除 `release` 目录即可。

## 常见问题

### 提示缺少工具文件

说明没有找到 `d8.jar`、`android.jar`、`zipalign.exe` 或 `apksigner.jar`。请通过 `-Pfpa.tools.*` 指定路径，或按上一节放到工程根目录。

### 找不到 Android SDK

请设置 `ANDROID_HOME`，或创建 `local.properties` 并填写 `sdk.dir`。

### 签名后应用提示「调试版本」

说明本次打包没有提供自定义签名，使用了内置调试签名。提供完整的 `-PfpaKeystore`、`-PfpaKeyAlias`、`-PfpaKeyPassword` 后重新打包即可。
