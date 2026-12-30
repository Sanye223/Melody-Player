#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""校验 Melody Player 的运行时翻译资源与 Android 资源。

用法（在 MelodyPlayer 或任意目录执行均可）：
    python tools/i18n/verify.py                 # 校验当前源码 vs assets/i18n/*.json + values-xx
    python tools/i18n/verify.py --strict        # 把“多余键 / 与源文相同 / extracted.json 过期”也当作错误
    python tools/i18n/verify.py --todo          # 额外生成 tools/i18n/todo.json（缺失清单，给译者）
    python tools/i18n/verify.py --no-res        # 不检查 res/values-xx
    python tools/i18n/verify.py --langs en,ja   # 只检查指定语言

检查项：
1) JSON 可解析、UTF-8、顶层是对象、键值均为非空字符串、无重复键。
2) 当前源码里每条含中文的词条在每个语言 JSON 中都存在（缺失=错误）；JSON 多余的键=警告。
3) 占位符（$name、${expr}、printf 的 %s/%d/%1$s 等）数量与名字一致；换行数量一致；
   片段键（" · " 开头/结尾、"，"/"；" 开头、"；"/"，" 结尾、"\n" 开头）翻译后保留对应边界。
4) res/values-en|ja|ko|zh-rTW 的 strings.xml / widget_strings.xml 覆盖 values/ 下的默认同名资源，
   且 printf 占位符一致（若对应目录/文件不存在则报缺失）。
5) extracted.json 是否与当前源码一致（过期=警告，--strict 时报错）。

退出码：0 无错误；1 有错误；2 脚本自身异常。
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from collections import Counter
from pathlib import Path
from xml.etree import ElementTree as ET

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]  # MelodyPlayer/
sys.path.insert(0, str(HERE))
from extract import extract, DEFAULT_SRC, CJK_RE  # noqa: E402

DEFAULT_ASSETS = ROOT / "app" / "src" / "main" / "assets" / "i18n"
DEFAULT_RES = ROOT / "app" / "src" / "main" / "res"
DEFAULT_LANGS = ["en", "ja", "ko", "zh-TW", "es", "fr", "de"]
RES_DIRS = {
    "en": "values-en",
    "ja": "values-ja",
    "ko": "values-ko",
    "zh-TW": "values-zh-rTW",
}

PRINTF = re.compile(r"%(\d+\$)?[-+#0,( ]*\d*(\.\d+)?[a-zA-Z]")


def reconfig_stdio() -> None:
    try:
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")
        sys.stderr.reconfigure(encoding="utf-8", errors="replace")
    except Exception:
        pass


def placeholders(text: str) -> list[str]:
    """与 AppLanguage.findPlaceholders 同规则的占位符提取（用于校验）。"""
    out: list[str] = []
    i, n = 0, len(text)
    while i < n:
        c = text[i]
        if c == "$" and i + 1 < n:
            nxt = text[i + 1]
            if nxt == "{":
                depth, j = 1, i + 2
                while j < n and depth > 0:
                    if text[j] == "{":
                        depth += 1
                    elif text[j] == "}":
                        depth -= 1
                    j += 1
                if depth == 0:
                    out.append(text[i:j])
                    i = j
                    continue
            elif nxt == "_" or (nxt.isascii() and nxt.isalpha()):
                j = i + 1
                while j < n and (text[j] == "_" or (text[j].isascii() and text[j].isalnum())):
                    j += 1
                out.append(text[i:j])
                i = j
                continue
        if c == "%" and i + 1 < n:
            m = PRINTF.match(text, i)
            if m:
                out.append(m.group(0))
                i = m.end()
                continue
        i += 1
    return out


def load_json_object(path: Path, errors: list[str]):
    """读取 JSON；返回 (dict, duplicates)。失败时记录错误并返回 (None, [])。"""
    if not path.is_file():
        errors.append(f"缺少翻译文件：{path}")
        return None
    try:
        raw = path.read_bytes()
        if raw.startswith(b"\xef\xbb\xbf"):
            errors.append(f"{path.name}: 含 UTF-8 BOM，请去掉")
        text = raw.decode("utf-8-sig")
        dup: list[str] = []

        def hook(pairs):
            seen = set()
            for k, _ in pairs:
                if k in seen:
                    dup.append(k)
                seen.add(k)
            return dict(pairs)

        obj = json.loads(text, object_pairs_hook=hook)
    except Exception as exc:  # noqa: BLE001
        errors.append(f"{path.name}: JSON 解析失败：{exc}")
        return None
    if not isinstance(obj, dict):
        errors.append(f"{path.name}: 顶层必须是 JSON 对象 {{源中文字符串: 译文}}")
        return None
    for k, v in obj.items():
        if not isinstance(k, str) or not isinstance(v, str):
            errors.append(f"{path.name}: 键和值都必须是字符串：{k!r} -> {v!r}")
        elif not v:
            errors.append(f"{path.name}: 译文为空：{k!r}")
    return obj, dup


def check_fragment_boundary(key: str, trans: str) -> str | None:
    """片段键的边界符号是否在译文中保留。返回问题描述或 None。"""
    if key.startswith(" · ") and not trans.startswith(" · "):
        return '片段以 " · " 开头，译文未保留'
    if key.endswith(" · ") and not trans.endswith(" · "):
        return '片段以 " · " 结尾，译文未保留'
    if key.startswith("\n") and not trans.startswith("\n"):
        return "片段以换行开头，译文未保留"
    if key.startswith("，") and trans[:1] not in (",", "，", "、"):
        return '片段以 "，" 开头，译文应以 ", " / "，" / "、" 开头'
    if key.startswith("；") and trans[:1] not in (";", "；"):
        return '片段以 "；" 开头，译文应以 "; " / "；" 开头'
    if key.endswith("，"):
        tail = trans.rstrip()
        if not tail or tail[-1] not in (",", "，", "、", ";", "；"):
            return '片段以 "，" 结尾，译文应以逗号/顿号结尾（如 ", "）'
    return None


def check_resources(res_dir: Path, langs: list[str]) -> tuple[list[str], list[str]]:
    """校验 values-xx 覆盖 values 下的字符串资源。返回 (errors, warnings)。"""
    errors: list[str] = []
    warnings: list[str] = []
    values_dir = res_dir / "values"
    default_xmls = sorted(p for p in values_dir.glob("*.xml"))
    # 默认资源名 -> 源字符串（只统计 <string name=...>）
    default: dict[str, dict[str, tuple[str, str]]] = {}  # file -> name -> (text, source)
    for xml in default_xmls:
        try:
            root = ET.fromstring(xml.read_text(encoding="utf-8"))
        except Exception as exc:  # noqa: BLE001
            errors.append(f"{xml.name}: 解析失败：{exc}")
            continue
        strings = {
            el.get("name"): ("".join(el.itertext()), xml.name)
            for el in root.findall("string")
            if el.get("name")
        }
        if strings:
            default[xml.name] = strings

    for lang in langs:
        if lang not in RES_DIRS:
            # es/fr/de 没有对应 values 目录要求（app_name 可只跟随系统语言），跳过。
            continue
        dir_name = RES_DIRS[lang]
        target_dir = res_dir / dir_name
        if not target_dir.is_dir():
            errors.append(f"缺少资源目录：{dir_name}/")
            continue
        # 每个默认 xml 中出现的 string name 都应在目标目录有同名文件覆盖。
        for fname, strings in default.items():
            target = target_dir / fname
            if not target.is_file():
                errors.append(f"{dir_name}/{fname}: 文件缺失（需覆盖 {len(strings)} 条字符串）")
                continue
            try:
                root = ET.fromstring(target.read_text(encoding="utf-8"))
            except Exception as exc:  # noqa: BLE001
                errors.append(f"{dir_name}/{fname}: XML 解析失败：{exc}")
                continue
            got = {
                el.get("name"): ("" if el.text is None else el.text)
                for el in root.findall("string")
                if el.get("name")
            }
            for name, (src_text, _) in strings.items():
                if name not in got:
                    errors.append(f"{dir_name}/{fname}: 缺少字符串 {name}（源：{src_text!r}）")
                    continue
                if not got[name]:
                    errors.append(f"{dir_name}/{fname}: {name} 译文为空")
                # printf 占位符一致性（XML 资源不翻 ${...}，但 %s/%d 需要保留）
                a = Counter(re.findall(r"%(\d+\$)?[-+#0,( ]*\d*(\.\d+)?[a-zA-Z]", src_text))
                b = Counter(re.findall(r"%(\d+\$)?[-+#0,( ]*\d*(\.\d+)?[a-zA-Z]", got[name]))
                if a != b:
                    errors.append(f"{dir_name}/{fname}: {name} 占位符不一致 {dict(a)} != {dict(b)}")
            extra = [n for n in got if n not in strings]
            if extra:
                warnings.append(f"{dir_name}/{fname}: 多出默认资源没有的字符串 {extra}")
    return errors, warnings


def main() -> int:
    reconfig_stdio()
    ap = argparse.ArgumentParser(description="校验 Melody Player 多语言资源")
    ap.add_argument("--src", type=Path, default=DEFAULT_SRC)
    ap.add_argument("--assets", type=Path, default=DEFAULT_ASSETS)
    ap.add_argument("--res", type=Path, default=DEFAULT_RES)
    ap.add_argument("--langs", default=",".join(DEFAULT_LANGS))
    ap.add_argument("--strict", action="store_true", help="把警告也当作错误")
    ap.add_argument("--todo", action="store_true", help="生成 tools/i18n/todo.json 缺失清单")
    ap.add_argument("--no-res", action="store_true", help="跳过 res/values-xx 检查")
    ap.add_argument("--extracted", type=Path, default=HERE / "extracted.json")
    args = ap.parse_args()

    langs = [x.strip() for x in args.langs.split(",") if x.strip()]
    errors: list[str] = []
    warnings: list[str] = []

    source_entries = extract(args.src)
    source_keys = list(source_entries.keys())
    key_set = set(source_keys)

    print(f"源码词条：{len(source_keys)} 条（{args.src}）")
    print(f"翻译目录：{args.assets}")
    print()

    todo: dict[str, list[str]] = {}
    summary: list[tuple[str, int, int, int, int, int]] = []  # lang, count, missing, extra, ph, same

    for lang in langs:
        path = args.assets / f"{lang}.json"
        obj, dup = load_json_object(path, errors)
        if obj is None:
            summary.append((lang, 0, len(key_set), 0, 0, 0))
            todo[lang] = source_keys
            continue
        for k in dup:
            errors.append(f"{lang}.json: 重复键 {k!r}")

        missing = [k for k in source_keys if k not in obj]
        extra = [k for k in obj if k not in key_set]
        ph_bad: list[str] = []
        nl_bad: list[str] = []
        frag_bad: list[str] = []
        same: list[str] = []

        for k in source_keys:
            if k not in obj:
                continue
            t = obj[k]
            if not t:
                continue
            a, b = Counter(placeholders(k)), Counter(placeholders(t))
            if a != b:
                ph_bad.append(f"{k!r} -> {t!r}（key={dict(a)} trans={dict(b)}）")
            if k.count("\n") != t.count("\n"):
                nl_bad.append(f"{k!r} -> {t!r}（key={k.count(chr(10))} trans={t.count(chr(10))}）")
            fb = check_fragment_boundary(k, t)
            if fb:
                frag_bad.append(f"{k!r} -> {t!r}（{fb}）")
            if t == k:
                same.append(k)

        if missing:
            errors.append(f"{lang}.json: 缺少 {len(missing)} 条源码词条")
        if extra:
            msg = f"{lang}.json: 多出 {len(extra)} 条源码已不存在的词条（过期键）"
            (errors if args.strict else warnings).append(msg)
        for item in ph_bad:
            errors.append(f"{lang}.json: 占位符不一致：{item}")
        for item in nl_bad:
            errors.append(f"{lang}.json: 换行数量不一致：{item}")
        for item in frag_bad:
            errors.append(f"{lang}.json: 片段边界丢失：{item}")
        if same:
            msg = f"{lang}.json: {len(same)} 条译文与源文完全相同（若为专有名词/语言名可忽略）：{same[:8]}"
            (errors if args.strict else warnings).append(msg)

        # 占位符/依赖字段一致性：模板 key 的译文不能丢占位符（已在 ph_bad 检查）
        todo[lang] = missing + [x.split(" -> ")[0].strip("'") for x in ph_bad]
        summary.append((lang, len(obj), len(missing), len(extra), len(ph_bad) + len(nl_bad) + len(frag_bad), len(same)))

    # extracted.json 是否过期
    stale = []
    if args.extracted.is_file():
        try:
            ext = json.loads(args.extracted.read_text(encoding="utf-8"))
            ext_keys = {e["key"] for e in ext.get("entries", [])}
            only_src = [k for k in source_keys if k not in ext_keys]
            only_ext = [k for k in ext_keys if k not in key_set]
            if only_src or only_ext:
                stale = only_src + only_ext
                msg = (
                    f"extracted.json 与当前源码不一致（新增 {len(only_src)} / 已移除 {len(only_ext)}），"
                    "请重新运行 `python tools/i18n/extract.py`"
                )
                (errors if args.strict else warnings).append(msg)
        except Exception as exc:  # noqa: BLE001
            errors.append(f"extracted.json 解析失败：{exc}")
    else:
        warnings.append("extracted.json 不存在，可运行 `python tools/i18n/extract.py` 生成")

    res_errors: list[str] = []
    res_warnings: list[str] = []
    if not args.no_res:
        res_errors, res_warnings = check_resources(args.res, langs)
        errors.extend(res_errors)
        warnings.extend(res_warnings)

    print("语言     键数   缺失   多余   模板/换行/片段   与源文相同")
    for lang, count, missing, extra, tmpl, same in summary:
        print(f"{lang:<7} {count:>5}  {missing:>4}  {extra:>4}  {tmpl:>14}  {same:>10}")

    if res_errors or res_warnings:
        print(f"\nAndroid 资源：{len(res_errors)} 个错误，{len(res_warnings)} 个警告")
        for e in res_errors:
            print("  [错误]", e)
        for w in res_warnings:
            print("  [警告]", w)

    if warnings:
        print(f"\n警告（{len(warnings)}）：")
        for w in warnings:
            print("  -", w)
    if errors:
        print(f"\n错误（{len(errors)}）：")
        for e in errors:
            print("  -", e)

    if args.todo:
        todo_path = HERE / "todo.json"
        payload = {
            "missing": {lang: keys for lang, keys in todo.items() if keys},
            "keys": [
                {
                    "key": k,
                    "locations": source_entries.get(k, []),
                    "missingIn": [lang for lang, keys in todo.items() if k in keys],
                }
                for k in sorted({k for keys in todo.values() for k in keys}, key=lambda x: (x not in key_set, x))
            ],
        }
        todo_path.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8", newline="\n")
        print(f"\n缺失清单已写入：{todo_path}")

    if errors:
        print(f"\n校验失败：{len(errors)} 个错误，{len(warnings)} 个警告")
        return 1
    print(f"\n校验通过：0 个错误，{len(warnings)} 个警告")
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except SystemExit:
        raise
    except Exception as exc:  # noqa: BLE001
        print(f"[verify] 脚本异常：{exc}", file=sys.stderr)
        sys.exit(2)
