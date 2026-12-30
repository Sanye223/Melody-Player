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
TAG = "v2.15.2"
NAME = "Melody Player 2.15.2"
APK = "MelodyRetro/dist/Melody-Player-2.15.2-release.apk"

BODY = """本地优先的 Android 音乐播放器，视觉语言参考 [RetroMusicPlayer](https://github.com/RetroMusicPlayer/RetroMusicPlayer)，以 **GPL-3.0** 开源。

## 2.15.2 更新

### 2.15.2：首次打开自动弹出更新日志、弹窗高度调整

- **首次打开自动弹更新日志**：更新或首次安装后第一次打开自动弹出更新日志弹窗，并记录已读版本号；同一版本后续启动不再重复弹（debug 构建不弹）
- **更新日志弹窗高度调整**：关于页「更新日志」与启动自动弹窗共用同一个底部弹窗，默认约 60% 屏高，顶部继续上滑可展开到全屏（不覆盖状态栏），标题固定、内容在弹窗内滚动，支持中文与英文
- **测试**：411 项通过（34 个测试类，含真实联网冒烟）

## 2.15.1 更新

### 2.15.1：通知栏随机 / 收藏按钮与更新日志弹窗

- **通知栏随机 + 收藏按钮**：通知栏媒体控件新增「随机播放」与「收藏当前歌曲」两个自定义按钮，图标状态与 App 内播放页、队列面板实时同步；随机播放仍走真实重排队列逻辑，收藏同步到「我的最爱」；通知栏小图标换成应用自己的音符（Android 13+ 展开媒体卡片可见两个自定义按钮，折叠态与厂商系统由系统决定）
- **更新日志底部弹窗**：关于页「更新日志」不再跳转 GitHub，改为应用内底部弹窗；默认半展开，可上滑查看完整历史，带关闭按钮；内容直接内置 2.15.2～2.14.0 更新记录，支持中文与英文
- **测试**：409 项通过（34 个测试类，含真实联网冒烟）

## 2.15.0 更新

### 2.15.0：队列自动滚动、4 款新图标、倍速与音调、均衡器、备份恢复

- **播放队列拖拽自动滚动**：按住左侧 48dp 手柄拖动排序时，拖到列表上 / 下边缘会按越界距离自动滚动（最高 1200px/s），被拖行以浮层跟手；折叠态拖动时随自动滚动同步展开到全屏，并补偿手指位置保持跟手；列表可见底边扣除导航栏，松手正确落位
- **4 款 MD3 新图标与切换**：新增浅蓝、紫色、深色、单色 4 款 MD3 风格图标，设置 → 外观 → 应用图标可预览并切换；切换时先以新图标别名新建任务，再禁用旧别名，直接在新图标下重新打开主界面，不再闪退退回桌面或留下重复任务
- **睡眠按钮状态**：播放页睡眠按钮未开启时为空心的月亮、开启后为实心，颜色与相邻的倍速 / 收藏按钮一致
- **播放速度与音调**：播放速度 0.5–2.0×（步进 0.05）与音调 -6~+6 半音，带快捷档；播放页操作行新增 Speed 按钮打开弹窗，设置首页「播放」入口也可调整，持久化保存
- **均衡器**：系统 5 段均衡器（60Hz / 230Hz / 910Hz / 3.6kHz / 14kHz），预设：平直 / 流行 / 摇滚 / 爵士 / 古典 / 人声 / 自定义；支持开关、预设弹窗、5 段滑杆与重置，部分机型或蓝牙设备不支持时静默降级
- **备份与恢复**：将设置、歌单、收藏、播放历史与手动导入歌词导出为 JSON 文件（不包含音乐文件与封面缓存）；选择备份文件后可合并恢复（歌单、收藏、播放历史合并去重）或覆盖恢复（替换全部数据），恢复后主题、语言与媒体库自动刷新；只在本机通过系统文件选择器读写，不上传
- **多语言**：新增播放速度、音调、均衡器、应用图标、备份与恢复等文案，简体中文 / 繁體中文 / English / 日本語 / 한국어 / Español / Français / Deutsch 全部同步
- **测试**：401 项通过（32 个测试类，含真实联网冒烟）

## 安装

1. 下载下面的 `Melody-Player-2.15.2-release.apk`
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
