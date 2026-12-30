"""创建 GitHub Release 并上传 release APK 与 R8 mapping 归档。

用法（仓库根目录，先 `git tag -a vX.Y.Z && git push origin vX.Y.Z`）：

    python tools/github-release.py
    python tools/github-release.py --tag v2.15.6 --notes tools/release-notes/2.15.6.md

默认读取 TAG 对应版本的：
  - APK:     MelodyPlayer/dist/Melody-Player-<version>-release.apk
  - mapping: backup/mappings/Melody-Player-<version>-mapping.txt.gz
  - 说明:    tools/release-notes/<version>.md
凭据从 git credential manager 读取 —— 不读环境变量、不落盘、不打印。
重复执行是安全的：Release 已存在则复用，附件已上传则跳过。
"""
import argparse
import json
import subprocess
import urllib.error
import urllib.request

REPO = "Sanye223/Melody-Player"
DEFAULT_TAG = "v2.15.6"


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


def upload_asset(release, tok, path, content_type):
    upload_url = release["upload_url"].split("{")[0]
    name = path.rsplit("/", 1)[-1]
    with open(path, "rb") as f:
        blob = f.read()
    print(f"uploading {name} ({len(blob) / 1024 / 1024:.1f} MB)")
    try:
        asset = api(
            f"{upload_url}?name={name}",
            tok,
            blob,
            "POST",
            content_type=content_type,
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


parser = argparse.ArgumentParser()
parser.add_argument("--tag", default=DEFAULT_TAG)
parser.add_argument("--name", default=None)
parser.add_argument("--notes", default=None)
parser.add_argument("--apk", default=None)
parser.add_argument("--mapping", default=None)
args = parser.parse_args()

version = args.tag.lstrip("v")
name = args.name or f"Melody Player {version}"
notes_path = args.notes or f"tools/release-notes/{version}.md"
apk_path = args.apk or f"MelodyPlayer/dist/Melody-Player-{version}-release.apk"
mapping_path = args.mapping or f"backup/mappings/Melody-Player-{version}-mapping.txt.gz"

with open(notes_path, encoding="utf-8") as f:
    body = f.read()

tok = token()

payload = json.dumps(
    {
        "tag_name": args.tag,
        "target_commitish": "main",
        "name": name,
        "body": body,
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
        release = api(f"https://api.github.com/repos/{REPO}/releases/tags/{args.tag}", tok)
        print("release already exists:", release["html_url"])
    else:
        raise SystemExit(f"create failed {e.code}: {detail}")

upload_asset(release, tok, apk_path, "application/vnd.android.package-archive")
upload_asset(release, tok, mapping_path, "application/gzip")
