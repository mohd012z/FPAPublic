# FPA
 FPA 免root xposed框架
开源仅供参考,此为二改

详细编译与打包说明见 [BUILD.md](./BUILD.md)。

## Gradle 打包

现在完整编译与打包流程已经整合到根工程，可直接在项目根目录执行：

### 生成未签名 APK

```powershell
.\gradlew.bat packageFpaReleaseUnsigned
```

输出文件默认位于：`release/~FPAApp-unsigned.Apk`

### 生成签名 APK

正式发布请自行准备 keystore。仓库内置的调试签名仅供测试；仅在未配置任何自定义签名属性时使用，部分或无效配置会导致构建失败：

```powershell
.\gradlew.bat packageFpaRelease -PfpaKeystore=<path-to-keystore> -PfpaKeyAlias=<alias> -PfpaKeyPassword=<password>
```

输出文件默认位于：`release/~FPAApp.Apk`

应用内的默认签名已移除，请在应用内导入自己的 jks 后再使用重打包签名功能。

### 可选属性

- `-Pfpa.signing.keystore=...` 或 `-PfpaKeystore=...`（自定义签名时必填）
- `-Pfpa.output.signed=...` 或 `-PfpaOutput=...`
- `-Pfpa.output.unsigned=...` 或 `-PfpaUnsignedOutput=...`
- `-Pfpa.tools.d8=...` 或 `-PfpaD8=...`
- `-Pfpa.tools.androidJar=...` 或 `-PfpaAndroidJar=...`
- `-Pfpa.tools.zipalign=...` 或 `-PfpaZipalign=...`
- `-Pfpa.tools.apksigner=...` 或 `-PfpaApksigner=...`

### 校验打包内容

```powershell
.\gradlew.bat verifyFpaPackaging
```

## 构建工具

仓库不附带 `android.jar`、`d8.jar`、`apksigner.jar`、`zipalign.exe` 等第三方构建工具。请通过上面的 `-Pfpa.tools.*` 属性指向本机 Android SDK 中的对应文件，或自行放置到工程根目录。
