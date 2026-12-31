# 发布流程

仓库内已收拢发布相关脚本与模板，不再依赖本机临时脚本。

> **本地文件不入库**：`HANDOFF.md`、`backup/`、`tools/i18n-dec/`、`keystore.properties`、`*.keystore` 等本机私有文件已列入 `.gitignore`。其中 `HANDOFF.md` 只保存在本机，**禁止 `git add -f HANDOFF.md`、禁止移除忽略规则、禁止提交或推送到公开仓库**。

## 文件

| 路径 | 用途 |
| --- | --- |
| `tools/release.ps1` | 读取 `app/build.gradle.kts` 的版本号，跑单测 + `assembleRelease`，复制 APK 到 `MelodyPlayer/dist/`，把 R8 mapping 压缩归档到 `backup/mappings/`，可选 `-Publish` 创建/复用 GitHub Release 并上传 APK 与 mapping |
| `tools/release-notes/<version>.md` | 当前版本的 Release 正文模板（只写当前版本，不滚历史版本） |
| `tools/github-release.py` | Python 版发布脚本（与 `release.ps1 -Publish` 等价，可选） |
| `.github/workflows/android.yml` | GitHub Actions：JDK 17 + Android SDK 35，跑 `testDebugUnitTest assembleRelease`，上传测试报告、APK 与 mapping artifact |
| `tools/pack-share.ps1` | 打包可转移 ZIP（含源码、文档与 APK） |

## 发布步骤

1. 更新 `MelodyPlayer/app/build.gradle.kts` 的 `versionCode` / `versionName`，同步 `ChangelogSheet.kt` 的 `changelogEntries`（中英文）。
2. 更新 `tools/release-notes/<version>.md`（只写当前版本）；同步维护三份根 README（版本、截图与用户可见功能说明）、`MelodyPlayer/README.md`（开发细节、测试计数与工程结构）、`docs/REGRESSION.md`（回归记录）与本机 `HANDOFF.md`（版本、测试数、当前状态、工程结构与产物表；私有、不提交）。
3. 本地构建、测试并打包：

   ```powershell
   powershell -ExecutionPolicy Bypass -File tools\release.ps1
   ```

   产物在 `MelodyPlayer/dist/Melody-Player-<version>-release.apk`；mapping 在 `backup/mappings/Melody-Player-<version>-mapping.txt.gz`（`backup/` 不入库）。
4. 按 `docs/REGRESSION.md` 在真机 / 模拟器回归，确认 `aapt` 的 versionCode / versionName 与 SHA256。
5. 提交并打 tag：

   ```bash
   git add -A && git commit -m "feat(release): Melody Player <version>"
   git tag -a v<version> -m "Melody Player <version>"
   git push origin main && git push origin v<version>
   ```

6. 发布 GitHub Release 并上传 APK 与 mapping：

   ```powershell
   powershell -ExecutionPolicy Bypass -File tools\release.ps1 -SkipBuild -Publish
   ```

   脚本通过 `git credential fill` 取 token，不落盘、不打印；重复执行安全，已存在的 Release 和附件会跳过。
7. 发布后在本地私有 `HANDOFF.md`（不随仓库发布）中记录 commit / tag / Release id / APK 与 mapping 大小及 SHA256，并更新第 5/6/8 节与文档状态。

## R8 mapping 归档

- 本地：`tools/release.ps1` 自动把 `app/build/outputs/mapping/release/mapping.txt` gzip 到 `backup/mappings/Melody-Player-<version>-mapping.txt.gz`。
- 远端：`-Publish`（或 `tools/github-release.py`）把该 `.gz` 作为 `Melody-Player-<version>-mapping.txt.gz` 上传到对应 GitHub Release，供崩溃堆栈反混淆。
- CI：`.github/workflows/android.yml` 每次构建都会把 `mapping.txt` 作为 `release-artifacts` artifact 上传（保留 14 天）。
- 注意：mapping 必须与发布的 APK 来自同一次构建；修改代码后重新构建前，先把旧版本 mapping 归档好。

## 签名

见 `docs/SIGNING.md`。默认无配置时回退 debug 签名；正式 keystore 通过 `MelodyPlayer/keystore.properties` 或环境变量提供，绝不入库。
