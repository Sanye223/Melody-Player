# 签名策略

Melody Player 的 release 构建支持两套签名方式，优先级从高到低：

1. **正式 keystore（可选）**：读取 `MelodyPlayer/keystore.properties`；该文件不存在时读取环境变量
   - `MELODY_KEYSTORE_FILE`
   - `MELODY_KEYSTORE_PASSWORD`
   - `MELODY_KEY_ALIAS`
   - `MELODY_KEY_PASSWORD`
2. **debug keystore（默认回退）**：上述配置缺失或 keystore 文件不存在时，release 构建继续使用 Android 默认 debug 签名，方便本地和 CI 直接安装体验。

配置逻辑在 `MelodyPlayer/app/build.gradle.kts` 顶部与 `signingConfigs` / `buildTypes.release` 中；示例见 `MelodyPlayer/keystore.properties.example`。`keystore.properties`、`*.jks`、`*.keystore` 均已加入 `.gitignore`，密钥与密码**绝不入库、绝不贴到聊天或日志**。

## 当前状态

- 本机已生成并启用正式签名，release 构建使用正式签名；密钥、`keystore.properties` 与备份均放在本机私有目录（已被 `.gitignore` 忽略），公开仓库和文档不记录具体路径、别名、密码或证书指纹。
- 已验证：`assembleRelease` 产物用 `apksigner verify --print-certs` 显示非 Debug 证书；模拟器卸载旧 debug 签名版后成功安装正式签名版并启动。
- 注意：已发布的 2.15.5 及更早版本仍是 **debug 签名**；从 2.15.6 起使用正式签名，老用户需要先卸载旧版再安装（本地数据会丢失，建议先导出备份）。

## 生成正式 keystore

在仓库根目录执行（密码自己设置，不要写进脚本或仓库）：

```bash
mkdir -p MelodyPlayer/keystore
keytool -genkeypair -v \
  -keystore MelodyPlayer/keystore/melody-release.jks \
  -alias melody \
  -keyalg RSA -keysize 2048 -validity 10000
```

复制 `MelodyPlayer/keystore.properties.example` 为 `MelodyPlayer/keystore.properties` 并填入 `storeFile`、`storePassword`、`keyAlias`、`keyPassword`。然后在仓库根目录执行：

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

## 签名变更的历史与风险

2.15.5 及更早发布的 APK 使用 **debug keystore 签名**；2.15.6 起改用正式签名（见上文“当前状态”）。Android 不允许用不同签名覆盖安装：

- 从 2.15.5 或更早版本升级到 2.15.6 及之后版本：必须先卸载旧版再装新版，本地数据（歌单、统计、设置）会随卸载丢失；建议先在应用内「备份与恢复」导出备份，重装后再导入。
- 2.15.6 起各版本使用同一正式签名，可直接覆盖升级。
- 未配置正式 keystore 时仍回退 debug 签名，仅方便本地安装体验；这类包不能覆盖已发布的正式签名版，也不能作为正式发布产物。
- 正式 keystore 与密码请自行离线备份；丢失后无法再对已发布应用做覆盖升级。
