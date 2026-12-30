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

## 2.14.6 更新（包含 2.14.5 / 2.14.4 / 2.14.3 / 2.14.2 / 2.14.1 / 2.14.0 的更新）

### 2.14.6：网格大小 1~4 列、播放队列手势与队列行重做

- **右上角「网格大小」只保留 4 档**：歌曲 / 专辑 / 艺术家 / 歌单四页的「网格大小」子菜单原先有 1~8 八个选项，现精简为 1 / 2 / 3 / 4 四档，与上游的 4 个选项对齐
- **旧设置自动回落**：如果你之前在 2.14.5 选过 5~8 列，升级后会自动夹回 4 列，不会出现超出菜单范围的值；默认排版不变（歌曲 / 歌单 1 列，专辑 / 艺术家 2 列）
- **For you 首页专辑恢复默认样式**：「最多播放的专辑」「最近播放的专辑」两组恢复为默认的方形卡片样式；旧数据里若存过彩色卡片等非默认样式，升级时会一次性恢复默认（之后仍可在设置 → 网格样式里改回）
- **全部 18 套播放页主题控件跟随封面滑动**：睡眠 / 收藏按钮与分页圆点在左滑去歌词页时随封面一起滑出，从歌词页右滑回封面时随封面一起滑入，不再定在原地；歌词页仍不显示这些控件
- **播放队列手势重做**：折叠态（约 8 行）直接下滑关闭（拖出 ≥64dp 或快速甩）；折叠态上滑跟手展开，一甩上滑展开后列表继续惯性滚动；展开态下滑先滚列表回顶部，到顶后同一次手势把弹层收回到折叠高度并停住（带弹簧弹性、不退出），再下滑一次才关闭；快速下滑靠惯性到顶时同样只收到折叠高度，惯性还没结束时立刻再下滑也能直接关闭，不会卡住
- **播放队列行调整**：去掉右侧上移 / 下移箭头；左侧拖动手柄改为按住即可拖动（无需长按等待）并加宽，歌曲内容整体右移；拖动中的歌曲有对比色底色，不再出现灰色块；提示文案改为「拖动左侧手柄排序」
- **测试**：358 项通过（28 个测试类，含真实联网冒烟）

### 2.14.5：Metro 风格菜单 + 播放队列下拉分档 + 歌词页与底栏修复

- **右上角菜单改成 Metro 风格两级菜单**：歌曲 / 专辑 / 艺术家 / 歌单四页的 ⋮ 菜单改为圆角分组菜单，点带箭头的条目进入子菜单——「网格大小」（1~4 列）、「网格样式」（正常 / 卡片 / 彩色卡片 / 圆形 / 图片 / 渐变图片）、「排序」、艺术家页的「显示专辑艺术家」、歌单页的「新建歌单」，底部是「设置」。歌曲在网格大小 >1 时以卡片网格显示，专辑 / 艺术家 / 歌单的列数、样式与排序分别保存；对应设置全部持久化并即时生效
- **For you 首页**：去掉原来的三点菜单，右上角改为设置齿轮；首页艺术家 / 专辑网格样式移回设置页的「网格样式」分组
- **播放队列下拉分两档，不再一口气退出**：刚打开时停在约 8 行的初始高度；展开后往下拖会先收回到这个初始高度并停住——一口气滑到底也不会退出；在初始高度停顿约 0.2 秒后继续往下滑，才会关闭队列回到播放页。列表区下拉同样先滚回顶部、再收起到初始高度，停顿后继续下拉才退出；折叠状态直接下拉仍然立即关闭（此规则在 2.14.6 已改为：展开态下滑只收回到折叠高度并停住，无需停顿，再从折叠高度下滑一次关闭）
- **队列打开与上滑更跟手**：刚打开还在滑入时立刻快速上滑也能马上展开（不再被当成点遮罩而瞬间关掉）；同一手势上滑展开后可继续滚动列表；关闭用平滑下滑动画
- **切到歌词页不再整体下移**：睡眠定时 / 收藏操作行与分页圆点在歌词页仍隐藏，但保留与封面页相同高度的占位，封面与歌词不再跟着下移约 10dp；隐藏的控件不可点击、不进入无障碍语义
- **多语言底栏不再折行错位**：底部 5 个 Tab 的标签强制单行并按可用宽度自动缩字（12sp→7sp），西班牙语 Canciones、日语 アーティスト / プレイリスト 在 360dp 宽屏下也保持单行、五个 Tab 图标与文字对齐
- **测试**：349 项 / 27 个测试类 / 0 失败（含真实联网冒烟；本次 347 通过、2 项 LRCLIB 联网用例因网络不可达自动跳过）

### 2.14.4：进度条跳转有慢速弹簧回弹，歌词不再挤压重叠

- **点进度条 / 连续多次点击跳转时歌词不再挤压重叠**：跨多行跳转时停用逐行弹簧，整页用带明显回弹的弹簧滚动——约 0.8 秒冲到最远、最多过冲约 160px 后回弹，约 1.3 秒回到目标附近并停稳；整页一起平移，行距全程不变，连点也会从当前画面接续、最终对齐
- **2:40 以后也能滚到焦点位**：保留 56dp 最小底部留白后，歌曲后段列表会提前滚到底；现在用整页视觉上抬补偿把高亮行补到歌词视口 24%，手动拖动时补偿清零，不会出现大片空白
- **修正高亮歌词行的落点**：之前跳转后当前行会停在屏幕中部偏下（约 48%），现在回到歌词区 24% 的位置（屏幕偏上）；正常换行不受影响
- **保留原有动效**：相邻行的正常换行仍有自上而下的波浪弹簧；手动拖动时的渐淡 + 模糊、松手 2 秒自动回正、大幅上滑不空白保持原样
- **测试**：338 项通过（25 个测试类，含真实联网冒烟）

### 2.14.3：大幅滑动歌词不再消失

- **大幅上滑 / 甩动歌词后不再整屏空白**：列表末尾原本预留约四分之三屏的尾部空白，快甩时会滚进空白区、只剩一两行歌词，松手 2 秒后自动回正才恢复；现在尾部只保留最小留白
- **惯性滑动期间不再叠加逐行弹簧**：松手后列表还在滑行时，行级弹簧与布局移动叠加会让行错位 / 重叠；现在等滚动停下后再恢复波浪动效
- **保留原有滑动渐淡 + 模糊效果**：非焦点行仍按离当前播放行的距离渐淡、虚化，修 bug 不会把拖动时的层次效果改成全亮
- **测试**：333 项通过（25 个测试类，含真实联网冒烟）

### 2.14.2：显示选项移到各页右上角

- **设置页移除「网格样式」「歌曲列表」两节**：不再堆在设置里，改为各页右上角的三点菜单
- **For you 首页**：右上角菜单调整首页艺术家 / 首页专辑样式（各 5 种）
- **专辑 / 艺术家页**：右上角菜单调整各自列表网格样式（6 种）
- **歌曲页**：右上角菜单调整排序方式（标题 / 添加时间 / 艺术家 / 专辑 / 时长 / 年份）
- **歌单页**：右上角菜单调整「卡片列表 / 双列网格」；默认仍是卡片列表
- **测试**：334 项通过（25 个测试类，含真实联网冒烟）

### 2.14.1：歌词页修复

- **拖动歌词时半屏消失（首轮修复）**：绘制层不再把「暂时查不到布局位置」的行隐藏成透明；大幅甩动到末尾及惯性滑动的剩余问题在 2.14.3 彻底修复
- **歌词页不再显示封面操作区**：滑到歌词页后，睡眠定时（月亮）、收藏（爱心）和分页圆点会隐藏，只保留歌词、来源行、进度条和播放控制；封面页不受影响
- **测试**：334 项通过（25 个测试类，含真实联网冒烟）

### 2.14.0 新增

- **首页 / 列表网格样式独立设置**：首页艺术家、首页专辑（5 种样式）与列表艺术家、列表专辑（6 种样式）分别设置；艺术家列表改为网格，默认仍是圆形
- **歌曲菜单补全 + 歌曲详情弹窗**：下一首播放、加入队列、添加到歌单、收藏、歌曲详情、跳到专辑 / 艺术家、分享文件 / 文字、设为铃声、从设备删除
- **播放页外观与个性化**：18 套播放页主题、6 种封面样式、8 种封面切换动效；封面轮播、雪花、模糊强度；纯黑 AMOLED、Manrope 字体、自定义主色、壁纸取色、深色降饱和、全应用封面取色（默认主题仍是与 2.13.3 相同的「自适应」）
- **桌面小组件 7 款**：全图封面 / 卡片 / 圆形封面 / 经典 / MD3 卡片 / 小尺寸 / 极简文字；显示当前歌曲并支持播放 / 上一曲 / 下一曲
- **多语言 8 种**：简体中文、繁體中文、English、日本語、한국어、Español、Français、Deutsch（另有跟随系统）；设置里切换即时生效
- **测试**：334 项通过（25 个测试类，含真实联网冒烟）

### 2.13.3：播放页布局修正

- **封面与歌名不再上移**：睡眠定时（月亮）与收藏（爱心）按钮改为叠在封面区底部空白里的覆盖层，不占用布局高度；封面、歌名、歌手、歌曲信息回到原位，PageDots 与下方进度条/控制区也不再被推下去
### 2.13.2：真机反馈修复

- **播放页底栏**：队列入口移到底部控制区最右侧（替换原来的随机键）；随机播放开关移到播放队列弹窗的标题栏
- **播放页操作按钮**：睡眠定时（月亮）与收藏（爱心）从右上角移到歌曲信息下方、PageDots 上方的居中按钮行，封面页和歌词页都可用；顶栏只保留返回与居中标题
- **迷你播放器左右滑切歌**：改为三页跟手轮播——左滑时下一首的封面和歌名从右侧滑入并居中，右滑时上一首从左侧滑入；松手过阈值吸附切换、未过阈值回弹，切换时保持原来的播放 / 暂停状态
- **歌词页**：已有歌词（手动 / 本地 / 内嵌 / 在线）时不再显示本地歌词导入图标；仅无歌词状态保留「导入 .lrc 歌词」按钮，手动导入的歌词仍可移除
### 2.13.0 新增

- **播放队列**：查看真实播放顺序，点选跳播、长按拖动或上下移重排、删除；歌曲行新增「下一首播放 / 加入播放队列」；随机播放重排真实队列，一轮内不重复
- **自建歌单**：底部导航新增「歌单」，支持新建 / 重命名 / 删除、添加 / 移出 / 上下移歌曲
- **扫描设置与排序**：最短时长 0~5 分钟可调、排除指定文件夹；新增按专辑 / 时长 / 年份排序
- **手动导入歌词**：歌词页可通过系统文件选择器导入 `.lrc`，优先于同名文件、内嵌标签和在线歌词；支持移除
- **歌词时间偏移**：设置页 ±5 秒可调（正数 = 歌词延后），点击歌词跳转自动扣除偏移
- **界面细节**：For you 标题双色 `Melody Player`，底部导航 5 个 Tab（For you / 歌曲 / 专辑 / 艺术家 / 歌单）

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
