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
TAG = "v2.14.6"
NAME = "Melody Player 2.14.6"
APK = "MelodyRetro/dist/Melody-Player-2.14.6-release.apk"

BODY = """本地优先的 Android 音乐播放器，视觉语言参考 [RetroMusicPlayer](https://github.com/RetroMusicPlayer/RetroMusicPlayer)，以 **GPL-3.0** 开源。

## 2.14.6 更新

### 2.14.6：网格大小 1~4 列、播放队列手势与队列行重做

- **右上角「网格大小」只保留 4 档**：歌曲 / 专辑 / 艺术家 / 歌单四页的「网格大小」子菜单原先有 1~8 八个选项，现精简为 1 / 2 / 3 / 4 四档，与上游的 4 个选项对齐
- **旧设置自动回落**：如果你之前在 2.14.5 选过 5~8 列，升级后会自动夹回 4 列，不会出现超出菜单范围的值；默认排版不变（歌曲 / 歌单 1 列，专辑 / 艺术家 2 列）
- **For you 首页专辑恢复默认样式**：「最多播放的专辑」「最近播放的专辑」两组恢复为默认的方形卡片样式；旧数据里若存过彩色卡片等非默认样式，升级时会一次性恢复默认（之后仍可在设置 → 网格样式里改回）
- **全部 18 套播放页主题控件跟随封面滑动**：睡眠 / 收藏按钮与分页圆点在左滑去歌词页时随封面一起滑出，从歌词页右滑回封面时随封面一起滑入，不再定在原地；歌词页仍不显示这些控件
- **播放队列手势重做**：折叠态（约 8 行）直接下滑关闭（拖出 ≥64dp 或快速甩）；折叠态上滑跟手展开，一甩上滑展开后列表继续惯性滚动；展开态下滑先滚列表回顶部，到顶后同一次手势把弹层收回到折叠高度并停住（带弹簧弹性、不退出），再下滑一次才关闭；快速下滑靠惯性到顶时同样只收到折叠高度，惯性还没结束时立刻再下滑也能直接关闭，不会卡住
- **播放队列行调整**：去掉右侧上移 / 下移箭头；左侧拖动手柄改为按住即可拖动（无需长按等待）并加宽，歌曲内容整体右移；拖动中的歌曲有对比色底色，不再出现灰色块；提示文案改为「拖动左侧手柄排序」
- **测试**：358 项通过（28 个测试类，含真实联网冒烟）

## 主要特性

- **主题色来自当前歌曲封面**：`Palette` 取 `vibrant`，整屏竖向渐变、播放按钮、进度条、迷你播放器、歌词高亮同色，换歌即换色
- **歌词多级兜底**：手动导入 `.lrc` → 同名 `.lrc` → 音频内嵌标签（FLAC Vorbis / ID3v2 USLT，离线）→ QQ 音乐（多候选取带时间轴的）→ LRCLIB
- **歌词动效**：焦点行固定在视口 24%，换行时各行按距离错峰弹簧追上去，形成自上而下的波浪；远处的行渐淡并轻微虚化。全部走 `graphicsLayer`，不参与布局，绝不跳行
- **自绘进度条**：两端各留一个拇指半径的 inset，按下与拖动都不偏移
- **不需要账号**：无后端、无埋点。网络请求只用于在线歌词与在线封面，两项都能单独关闭

## 安装

1. 下载下面的 `Melody-Player-2.14.6-release.apk`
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
