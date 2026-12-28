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
TAG = "v2.12.2"
NAME = "Melody Player 2.12.2"
APK = "MelodyRetro/dist/Melody-Player-2.12.2-release.apk"

BODY = """本地优先的 Android 音乐播放器，视觉语言参考 [RetroMusicPlayer](https://github.com/RetroMusicPlayer/RetroMusicPlayer)，以 **GPL-3.0** 开源。

## 2.12.2 更新

- **应用名与包名**：应用名改为 **Melody Player**；applicationId 与 namespace 统一为 `com.melody.player`。旧版 `com.melody.retro` 与新版是两个独立应用，收藏、播放历史和设置不会自动迁移
- **睡眠定时**：设置或播放页可选择 15 / 30 / 60 分钟后自动暂停，或播完当前歌曲后暂停；关闭播放页后仍然有效
- **在线歌词与封面**：QQ 音乐旧搜索接口失效，改用联想搜索 + 单曲详情补齐专辑、时长与封面 mid；标题带括号、cover 等说明时自动尝试精简关键词；LRCLIB 不再带 album_name 参数，并支持精简标题重试
- **稳定性修复**：切歌时请求被取消不再误报 `JobCancellationException` 或覆盖新歌的歌词；无音频权限时不再在权限页底部露出多余的播放页面板
- 单元测试：141 项通过

## 主要特性

- **主题色来自当前歌曲封面**：`Palette` 取 `vibrant`，整屏竖向渐变、播放按钮、进度条、迷你播放器、歌词高亮同色，换歌即换色
- **歌词四段兜底**：同名 `.lrc` → 音频内嵌标签（FLAC Vorbis / ID3v2 USLT，离线）→ QQ 音乐（多候选取带时间轴的）→ LRCLIB
- **歌词动效**：焦点行固定在视口 24%，换行时各行按距离错峰弹簧追上去，形成自上而下的波浪；远处的行渐淡并轻微虚化。全部走 `graphicsLayer`，不参与布局，绝不跳行
- **自绘进度条**：两端各留一个拇指半径的 inset，按下与拖动都不偏移
- **不需要账号**：无后端、无埋点。网络请求只用于在线歌词与在线封面，两项都能单独关闭

## 安装

1. 下载下面的 `Melody-Player-2.12.2-release.apk`
2. 直接安装（**debug keystore 签名**，方便体验，不用于上架）
3. 首次启动授予「音乐和音频」权限（Android 13+ 是 `READ_MEDIA_AUDIO`）
4. 如果你之前装的是 `Melody Retro`（`com.melody.retro`），它会保留为另一个独立应用；需要自行卸载，数据不会自动带过来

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
