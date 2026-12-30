#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""从 android 的 Kotlin 源中抽取含中文的字符串字面量。

用法（在 MelodyPlayer 或任意目录执行均可）：
    python tools/i18n/extract.py                # 默认扫描 app/src/main/java
    python tools/i18n/extract.py --print        # 同时打印全部词条
    python tools/i18n/extract.py --check        # 有新增词条时以非 0 退出（供 CI/脚本使用）

输出文件：
    tools/i18n/extracted.json  — 全部唯一词条 + 出现位置，供校验与后续刷新使用。

说明：
* 词条 key 是「运行时字符串值」（已解码 \\n 等转义，模板变量保留为 $name / ${expr}）。
* 注释、字符字面量、普通标识符中的中文不会被抽取。
* 字符串模板里的占位符（$name、${expr}、%s、%d 等）原样保留在 key 中；
  AppLanguage.translate 会把这类 key 当作模板匹配运行时拼接出的文案。
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from pathlib import Path

CJK_RE = re.compile(r"[\u3400-\u4dbf\u4e00-\u9fff\uf900-\ufaff]")

ROOT = Path(__file__).resolve().parents[2]  # MelodyPlayer/
DEFAULT_SRC = ROOT / "app" / "src" / "main" / "java"
DEFAULT_OUT = Path(__file__).resolve().parent / "extracted.json"


class Scanner:
    def __init__(self, text: str, rel_path: str):
        self.text = text
        self.n = len(text)
        self.rel_path = rel_path
        self.found: list[tuple[str, int]] = []  # (literal, absolute offset of start)

    # ---------- helpers ----------
    def line_of(self, offset: int) -> int:
        return self.text.count("\n", 0, offset) + 1

    def skip_line_comment(self, i: int) -> int:
        j = self.text.find("\n", i)
        return self.n if j < 0 else j + 1

    def skip_block_comment(self, i: int) -> int:
        # 支持 Kotlin 嵌套块注释
        depth = 0
        n = self.n
        t = self.text
        while i < n:
            if t.startswith("/*", i):
                depth += 1
                i += 2
            elif t.startswith("*/", i):
                depth -= 1
                i += 2
                if depth == 0:
                    return i
            else:
                i += 1
        return n

    def skip_char_literal(self, i: int) -> int:
        # i 指向开头的单引号
        i += 1
        while i < self.n:
            c = self.text[i]
            if c == "\\":
                i += 2
            elif c == "'":
                return i + 1
            elif c == "\n":
                return i
            else:
                i += 1
        return i

    def skip_backtick_ident(self, i: int) -> int:
        j = self.text.find("`", i + 1)
        return self.n if j < 0 else j + 1

    def find_template_expr_end(self, i: int) -> int:
        """i 指向 `${` 之后的位置，返回匹配 `}` 之后的位置。"""
        depth = 1
        t = self.text
        n = self.n
        while i < n:
            c = t[i]
            if c == "{":
                depth += 1
                i += 1
            elif c == "}":
                depth -= 1
                i += 1
                if depth == 0:
                    return i
            elif c == '"':
                if t.startswith('"""', i):
                    i = self.scan_raw_string(i + 3)[1]
                else:
                    i = self.scan_normal_string(i + 1)[1]
            elif c == "'":
                i = self.skip_char_literal(i)
            elif c == "`":
                i = self.skip_backtick_ident(i)
            elif t.startswith("//", i):
                i = self.skip_line_comment(i)
            elif t.startswith("/*", i):
                i = self.skip_block_comment(i)
            else:
                i += 1
        return n

    # ---------- strings ----------
    def scan_normal_string(self, i: int) -> tuple[str, int]:
        """i 指向开头的双引号之后，返回 (解码后的值, 结束引号之后的位置)。"""
        buf: list[str] = []
        t = self.text
        n = self.n
        while i < n:
            c = t[i]
            if c == "\\":
                if i + 1 >= n:
                    buf.append("\\")
                    i += 1
                    continue
                nxt = t[i + 1]
                if nxt == "n":
                    buf.append("\n")
                    i += 2
                elif nxt == "t":
                    buf.append("\t")
                    i += 2
                elif nxt == "r":
                    buf.append("\r")
                    i += 2
                elif nxt == "b":
                    buf.append("\b")
                    i += 2
                elif nxt == "u" and i + 5 < n and re.fullmatch(r"[0-9a-fA-F]{4}", t[i + 2 : i + 6]):
                    buf.append(chr(int(t[i + 2 : i + 6], 16)))
                    i += 6
                else:
                    # \\ \" \' \$ 以及未知转义：取被转义字符本身
                    buf.append(nxt)
                    i += 2
            elif c == "$":
                if i + 1 < n and t[i + 1] == "{":
                    end = self.find_template_expr_end(i + 2)
                    buf.append(t[i:end])
                    # 模板表达式内部可能还有字符串字面量，也要抽取
                    self.scan_code(i + 2, end - 1 if end > i + 2 and t[end - 1] == "}" else end)
                    i = end
                elif i + 1 < n and (t[i + 1].isalpha() or t[i + 1] == "_"):
                    j = i + 1
                    while j < n and (t[j].isalnum() or t[j] == "_"):
                        j += 1
                    buf.append(t[i:j])
                    i = j
                else:
                    buf.append("$")
                    i += 1
            elif c == '"':
                return "".join(buf), i + 1
            else:
                buf.append(c)
                i += 1
        return "".join(buf), n

    def scan_raw_string(self, i: int) -> tuple[str, int]:
        """i 指向开头三引号之后，返回 (值, 结束三引号之后的位置)。"""
        buf: list[str] = []
        t = self.text
        n = self.n
        while i < n:
            if t.startswith('"""', i):
                return "".join(buf), i + 3
            c = t[i]
            if c == "$":
                if i + 1 < n and t[i + 1] == "{":
                    end = self.find_template_expr_end(i + 2)
                    buf.append(t[i:end])
                    self.scan_code(i + 2, end - 1 if end > i + 2 and t[end - 1] == "}" else end)
                    i = end
                elif i + 1 < n and (t[i + 1].isalpha() or t[i + 1] == "_"):
                    j = i + 1
                    while j < n and (t[j].isalnum() or t[j] == "_"):
                        j += 1
                    buf.append(t[i:j])
                    i = j
                else:
                    buf.append("$")
                    i += 1
            else:
                buf.append(c)
                i += 1
        return "".join(buf), n

    # ---------- code ----------
    def scan_code(self, i: int = 0, end: int | None = None) -> None:
        t = self.text
        n = self.n if end is None else min(end, self.n)
        while i < n:
            c = t[i]
            if t.startswith("//", i):
                i = self.skip_line_comment(i)
            elif t.startswith("/*", i):
                i = self.skip_block_comment(i)
            elif t.startswith('"""', i):
                start = i
                value, i = self.scan_raw_string(i + 3)
                self.found.append((value, start))
            elif c == '"':
                start = i
                value, i = self.scan_normal_string(i + 1)
                self.found.append((value, start))
            elif c == "'":
                i = self.skip_char_literal(i)
            elif c == "`":
                i = self.skip_backtick_ident(i)
            else:
                i += 1


def extract(src_dir: Path, only_cjk: bool = True) -> dict[str, list[str]]:
    """返回 {词条: ["相对路径:行号", ...]}，保持源码出现顺序（首次出现）。"""
    entries: dict[str, list[str]] = {}
    files = sorted(src_dir.rglob("*.kt"))
    for path in files:
        try:
            text = path.read_text(encoding="utf-8")
        except UnicodeDecodeError:
            text = path.read_text(encoding="utf-8-sig")
        scanner = Scanner(text, str(path))
        scanner.scan_code()
        rel = path.relative_to(src_dir.parents[3]).as_posix() if len(src_dir.parents) >= 4 else path.name
        # 更稳妥的相对路径：app/src/main/java 下的包路径
        try:
            rel = "app/src/main/java/" + path.relative_to(src_dir).as_posix()
        except ValueError:
            rel = path.name
        for value, offset in scanner.found:
            if only_cjk and not CJK_RE.search(value):
                continue
            loc = f"{rel}:{scanner.line_of(offset)}"
            entries.setdefault(value, []).append(loc)
    return entries


def main() -> int:
    # Windows 控制台默认 GBK，直接 print 含 ✓ 等字符的词条会抛 UnicodeEncodeError。
    try:
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")
        sys.stderr.reconfigure(encoding="utf-8", errors="replace")
    except Exception:
        pass
    ap = argparse.ArgumentParser(description="抽取 Kotlin 源中的中文字符串字面量")
    ap.add_argument("--src", type=Path, default=DEFAULT_SRC, help="Kotlin 源码根目录")
    ap.add_argument("--out", type=Path, default=DEFAULT_OUT, help="输出 JSON 路径")
    ap.add_argument("--print", dest="do_print", action="store_true", help="打印全部词条")
    ap.add_argument("--check", action="store_true", help="与已有 extracted.json 比较，有新增词条时退出码 1")
    args = ap.parse_args()

    entries = extract(args.src)
    try:
        generated_from = args.src.resolve().relative_to(ROOT.parent).as_posix()
    except ValueError:
        generated_from = args.src.name
    payload = {
        "generatedFrom": generated_from,
        "total": len(entries),
        "entries": [
            {"key": key, "occurrences": len(locs), "locations": locs}
            for key, locs in entries.items()
        ],
    }
    text = json.dumps(payload, ensure_ascii=False, indent=2) + "\n"

    if args.check:
        if not args.out.is_file():
            print(f"[extract] 基准文件不存在：{args.out}")
            return 1
        old = json.loads(args.out.read_text(encoding="utf-8"))
        old_keys = {e["key"] for e in old.get("entries", [])}
        new_keys = [k for k in entries if k not in old_keys]
        if new_keys:
            print(f"[extract] 发现 {len(new_keys)} 条新增/变更词条（共 {len(entries)} 条）：")
            for k in new_keys:
                print(f"  + {k!r}  @ {', '.join(entries[k][:3])}")
            return 1
        print(f"[extract] 无新增词条（共 {len(entries)} 条，基准 {len(old_keys)} 条）")
        return 0

    args.out.write_text(text, encoding="utf-8", newline="\n")
    print(f"[extract] {len(entries)} 条唯一中文词条 -> {args.out}")
    if args.do_print:
        for idx, (key, locs) in enumerate(entries.items(), 1):
            print(f"{idx:3d}. {key!r}  @ {locs[0]} (x{len(locs)})")
    return 0


if __name__ == "__main__":
    sys.exit(main())
