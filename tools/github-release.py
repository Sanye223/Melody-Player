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
TAG = "v2.15.3"
NAME = "Melody Player 2.15.3"
APK = "MelodyRetro/dist/Melody-Player-2.15.3-release.apk"

BODY = """本地优先的 Android 音乐播放器，视觉语言参考 [RetroMusicPlayer](https://github.com/RetroMusicPlayer/RetroMusicPlayer)，以 **GPL-3.0** 开源。

## 2.15.3 更新

### 2.15.3：更新日志弹窗按播放队列方式重做

- **自定义底部弹层**：不再使用会顶到状态栏的系统弹窗，改为参考播放队列的自定义覆盖层；弹层顶部始终停在状态栏下沿，不覆盖通知栏 / 状态栏
- **上滑 / 下滑手势**：默认约 60% 屏高；上滑实时跟手展开到全屏（状态栏下沿），松手按距离与速度展开 / 回弹；全屏下滑先收回到约 60% 并停住，再下滑一次才关闭；折叠态直接下拉退出；标题固定、内容区滚动，点遮罩 / 关闭按钮 / 返回键均可收起
- **测试**：411 项通过（34 个测试类，含真实联网冒烟）

## 安装

1. 下载下面的 `Melody-Player-2.15.3-release.apk`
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
