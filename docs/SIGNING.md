# 签名策略

Melody Player 的 release 构建支持两套签名方式，优先级从高到低：

1. **正式 keystore（可选）**：读取 `MelodyRetro/keystore.properties`；该文件不存在时读取环境变量
   - `MELODY_KEYSTORE_FILE`
   - `MELODY_KEYSTORE_PASSWORD`
   - `MELODY_KEY_ALIAS`
   - `MELODY_KEY_PASSWORD`
2. **debug keystore（默认回退）**：上述配置缺失或 keystore 文件不存在时，release 构建继续使用 Android 默认 debug 签名，方便本地和 CI 直接安装体验。

配置逻辑在 `MelodyRetro/app/build.gradle.kts` 顶部与 `signingConfigs` / `buildTypes.release` 中；示例见 `MelodyRetro/keystore.properties.example`。`keystore.properties`、`*.jks`、`*.keystore` 均已加入 `.gitignore`，密钥与密码**绝不入库、绝不贴到聊天或日志**。

## 当前状态（2026-12-30）

- 已生成正式 keystore 并启用：`MelodyRetro/keystore/melody-release.jks`，别名 `melody`，配置在 `MelodyRetro/keystore.properties`（两者均被 `.gitignore` 忽略；密码只存在本机该文件中，不在文档或聊天里）。
- 另有一份备份在 `backup/signing/`（同样不入库），并已复制到 U 盘 `G:\Melody-Signing\`（含 `melody-release.jks`、`keystore.properties` 与 `README.txt`；U 盘盘符变化时以实际为准）。**请把 keystore 与 `keystore.properties` 长期离线保存**；丢失后无法再对已发布应用做覆盖升级。
- 证书信息：`CN=Melody Player, O=Melody, C=CN`；SHA-256 `05d518316ed912b19d588565f6df6571f0f7410055c34bb6f686cd312d05d908`。
- 已验证：`assembleRelease` 产物用 `apksigner verify --print-certs` 显示上述证书；模拟器卸载旧 debug 签名版后成功安装正式签名版并启动。
- 注意：已发布的 2.15.5 及更早版本仍是 **debug 签名**；从下一个正式版本起使用正式签名，老用户需要先卸载旧版再安装（本地数据会丢失，建议先导出备份）。

## 生成正式 keystore

在仓库根目录执行（密码自己设置，不要写进脚本或仓库）：

```bash
mkdir -p MelodyRetro/keystore
keytool -genkeypair -v \
  -keystore MelodyRetro/keystore/melody-release.jks \
  -alias melody \
  -keyalg RSA -keysize 2048 -validity 10000
```

复制 `MelodyRetro/keystore.properties.example` 为 `MelodyRetro/keystore.properties` 并填入 `storeFile`、`storePassword`、`keyAlias`、`keyPassword`。然后在仓库根目录执行：

```powershell
powershell -ExecutionPolicy Bypass -File tools\release.ps1
```

脚本会打印 APK 路径、大小与 SHA256；R8 `mapping.txt` 会压缩归档到 `backup/mappings/Melody-Player-<version>-mapping.txt.gz`。`backup/` 已在 `.gitignore` 中；发布时脚本会把 mapping 作为 GitHub Release 附件上传。

## CI 中使用正式签名

在 GitHub 仓库 Settings → Secrets and variables → Actions 添加：

- `MELODY_KEYSTORE_BASE64`：keystore 文件的 base64（`base64 -w0 melody-release.jks`）
- `MELODY_KEYSTORE_PASSWORD`
- `MELODY_KEY_ALIAS`
- `MELODY_KEY_PASSWORD`

在 workflow 中解码 keystore 到临时文件并设置 `MELODY_KEYSTORE_FILE` 指向它即可；不要提交 keystore 文件。当前 `.github/workflows/android.yml` 只做测试与默认 debug 签名回退的 release 构建，不会接触正式密钥。

## 切换签名的风险

目前历史发布的 APK 都是 **debug keystore 签名**。Android 不允许用不同签名覆盖安装：

- 一旦切到正式 keystore，已安装旧版本的用户必须先卸载旧版再装新版，本地数据（歌单、统计、设置）会随卸载丢失。
- 建议切换前先用应用内「备份与恢复」导出备份，卸载重装后再导入。
- 如果暂时不想影响现有用户，保持默认回退即可；正式 keystore 配置好之后也只会影响新构建。
- 正式 keystore 与密码请自行离线备份；丢失后无法再对已发布应用做覆盖升级。
