"""创建 GitHub Release 并上传 dist 里的 release APK。

用法（仓库根目录，先 `git tag -a vX.Y.Z && git push origin vX.Y.Z`）：

    python tools/github-release.py

发新版本时改下面四个常量：TAG / NAME / APK / BODY。
凭据从 git credential manager 读取 —— 不读环境变量、不落盘、不打印。
重复执行是安全的：Release 已存在则复用，附件已上传则跳过。
"""
import json
import subprocess
import urllib.request

REPO = "Sanye223/Melody-Player"
TAG = "v2.14.7"
NAME = "Melody Player 2.14.7"
APK = "MelodyRetro/dist/Melody-Player-2.14.7-release.apk"

BODY = """本地优先的 Android 音乐播放器，视觉语言参考 [RetroMusicPlayer](https://github.com/RetroMusicPlayer/RetroMusicPlayer)，以 **GPL-3.0** 开源。

## 2.14.7 更新

### 2.14.7：设置二级菜单、关于页、许可证页与检查更新

- **设置页改为按类型归类的二级菜单**：设置首页保留 6 个入口（外观 / 播放页外观 / 歌词设置 / 媒体库 / 语言 / 关于），每行带图标、标题、当前值摘要（如主题模式、播放页主题、歌词字号、已扫描歌曲数、当前语言、版本号）和右箭头；外观、播放页外观、歌词设置、媒体库、关于点击进入对应分类子页，**语言入口留在设置首页，点击直接弹出语言选择**；原有全部设置项与弹窗（主题模式、动态取色、AMOLED、Manrope、自定义主色、首页网格样式、播放页主题、封面样式与动效、轮播、雪花、模糊强度、歌曲信息、睡眠定时、在线歌词、歌词字号 / 间距 / 偏移、在线封面与补全、重新扫描、最短时长、排除文件夹、应用语言）都保留
- **新增独立「关于」页**：从设置页「关于」行进入，包含应用图标、名称、版本号（含 versionCode）、一句话简介、作者与版权信息（整张卡片可点击打开 GitHub 仓库）、以 GPL-3.0 开源、项目链接（GitHub 仓库 / 更新日志 / 问题反馈，用系统浏览器打开）、隐私说明，以及放在最底部的开源许可（查看许可证展示 GPL-3.0 全文、第三方致谢 RetroMusicPlayer / Halcyon / Jetpack Compose / Media3）
- **应用内许可证页**：关于页「查看许可证」进入，展示 GPL-3.0 许可证全文（随 APK 打包，离线可看，支持长按选择复制）
- **检查更新**：关于页可手动点「检查更新」，启动时也会自动检查（默认开启，每天最多检查一次；关掉开关后启动不联网检查，手动检查仍可用）。有新版本时在关于页显示「发现新版本 vX.Y.Z」并可点「前往下载」打开 Release 页，设置页「关于」行同步显示「有新版本 vX.Y.Z」；已是最新显示「已是最新版本」，失败提示检查网络后重试。GitHub API 匿名限流时自动改走 Releases 跳转页取版本号，仍能正常检查
- **多语言**：新增关于页、检查更新、许可证与设置摘要等文案，简体中文 / 繁體中文 / English / 日本語 / 한국어 / Español / Français / Deutsch 全部同步
- **测试**：382 项通过（29 个测试类，含真实联网冒烟）

## 安装

1. 下载下面的 `Melody-Player-2.14.7-release.apk`
2. 直接安装（**debug keystore 签名**，方便体验，不用于上架）
3. 首次启动授予「音乐和音频」权限（Android 13+ 是 `READ_MEDIA_AUDIO`）
4. 如果已装 2.12.x / 2.13.x 的 Melody Player（`com.melody.player`），可直接覆盖安装，数据保留
5. 如果你之前装的是 `Melody Retro`（`com.melody.retro`），它会保留为另一个独立应用；需要自行卸载，数据不会自动带过来

要求 Android 7.0（API 24）及以上，targetSdk 35。

## 文档

- [中文](https://github.com/Sanye223/Melody-Player#readme) · [English](https://github.com/Sanye223/Melody-Player/blob/main/README.en.md) · [日本語](https://github.com/Sanye223/Melody-Player/blob/main/README.ja.md)

## 致谢

设计规范与交互参考 [RetroMusicPlayer](https://github.com/RetroMusicPlayer/RetroMusicPlayer)（GPL-3.0），歌词动效参考 [Kifranei/Halcyon](https://github.com/Kifranei/Halcyon)（Apache-2.0）。
"""



def token() -> str:
    out = subprocess.run(
        ["git", "credential", "fill"],
        input="protocol=https\nhost=github.com\n\n",
        capture_output=True,
        text=True,
        check=True,
    ).stdout
    for line in out.splitlines():
        if line.startswith("password="):
            return line[len("password="):].strip()
    raise SystemExit("no credential found")


def api(url, tok, data=None, method="GET", accept="application/vnd.github+json", content_type=None):
    req = urllib.request.Request(url, data=data, method=method)
    req.add_header("Authorization", f"Bearer {tok}")
    req.add_header("Accept", accept)
    req.add_header("X-GitHub-Api-Version", "2022-11-28")
    if content_type:
        req.add_header("Content-Type", content_type)
    with urllib.request.urlopen(req) as resp:
        return json.loads(resp.read().decode())


tok = token()

payload = json.dumps(
    {
        "tag_name": TAG,
        "target_commitish": "main",
        "name": NAME,
        "body": BODY,
        "draft": False,
        "prerelease": False,
    }
).encode()

try:
    release = api(
        f"https://api.github.com/repos/{REPO}/releases",
        tok,
        payload,
        "POST",
        content_type="application/json",
    )
    print("created release:", release["html_url"])
except urllib.error.HTTPError as e:
    detail = e.read().decode()
    if e.code == 422 and "already_exists" in detail:
        release = api(f"https://api.github.com/repos/{REPO}/releases/tags/{TAG}", tok)
        print("release already exists:", release["html_url"])
    else:
        raise SystemExit(f"create failed {e.code}: {detail}")

upload_url = release["upload_url"].split("{")[0]
name = APK.rsplit("/", 1)[-1]
with open(APK, "rb") as f:
    blob = f.read()

print(f"uploading {name} ({len(blob) / 1024 / 1024:.1f} MB)")
try:
    asset = api(
        f"{upload_url}?name={name}",
        tok,
        blob,
        "POST",
        accept="application/vnd.github+json",
        content_type="application/octet-stream",
    )
except urllib.error.HTTPError as e:
    detail = e.read().decode()
    if e.code != 422:
        raise SystemExit(f"upload failed {e.code}: {detail}")
    existing = api(f"https://api.github.com/repos/{REPO}/releases/{release['id']}/assets", tok)
    asset = next(a for a in existing if a["name"] == name)
    print("asset already uploaded")
print("asset:", asset["name"], asset["size"], "bytes")
print("download:", asset["browser_download_url"])
