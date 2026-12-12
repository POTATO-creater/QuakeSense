#!/usr/bin/env python3
"""
生成 update.json —— App 应用内更新的数据源。

由 GitHub Actions 在打 tag 时调用（见 .github/workflows/release.yml），
也可以在本地手动跑：

    python3 scripts/gen_update_json.py \
        --version-code 2 \
        --version-name 0.0.2 \
        --apk app/build/outputs/apk/release/app-release.apk \
        --apk-url https://github.com/owner/repo/releases/download/v0.0.2/QuakeSense-0.0.2.apk \
        --prev-tag v0.0.1 \
        --output docs/update.json

设计要点（重构后）：
  1. 版本号以 APK 为准：用 aapt2 从 APK 读出 versionCode/versionName，
     与 --version-code/--version-name 交叉校验，防止打了错误的包。
  2. 更新说明以 git 提交为准：取 --prev-tag..HEAD 之间的提交标题，
     读不到再回退到 CHANGELOG.md。
  3. apkUrl 保持 GitHub 官方直链；gh-proxy 加速前缀由 App 设置页在下载时拼接，
     这样用户换代理不需要重新生成清单。--proxy-prefix 仅作本地一次性生成用。
  4. sha256 与 sizeBytes 从真实 APK 计算，供客户端做双重校验。

字段含义见 core/update/UpdateManifest.kt 与 docs/RELEASE.md，改动必须同步。
"""

import argparse
import glob
import hashlib
import json
import os
import re
import subprocess
import sys
from datetime import datetime, timezone
from pathlib import Path


def sha256_of(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def find_aapt2(explicit: str | None) -> str | None:
    """优先用显式路径，否则在 ANDROID_HOME/build-tools 下找最新版本。"""
    if explicit:
        return explicit if Path(explicit).exists() else None
    android_home = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if not android_home:
        return None
    candidates = glob.glob(os.path.join(android_home, "build-tools", "*", "aapt2"))
    if not candidates:
        return None
    # 版本号字符串排序即可（如 35.0.0 > 34.0.0）
    return sorted(candidates)[-1]


def read_apk_version(aapt2: str | None, apk: Path) -> tuple[str, str] | None:
    """用 aapt2 dump badging 从 APK 读取 (versionCode, versionName)。"""
    if not aapt2:
        return None
    try:
        out = subprocess.run(
            [aapt2, "dump", "badging", str(apk)],
            capture_output=True, text=True, check=True, timeout=60,
        ).stdout
    except (subprocess.SubprocessError, OSError) as exc:
        print(f"[gen_update_json] aapt2 读取失败: {exc}", file=sys.stderr)
        return None
    # 形如: package: name='...' versionCode='2' versionName='0.0.2' ...
    m = re.search(r"versionCode='(\d+)'", out)
    n = re.search(r"versionName='([^']*)'", out)
    if not m or not n:
        return None
    return m.group(1), n.group(1)


def changelog_from_git(prev_tag: str | None, limit: int = 12) -> list[str]:
    """取 prev_tag..HEAD 之间的提交标题作为更新说明。"""
    if not prev_tag:
        return []
    try:
        rev_range = f"{prev_tag}..HEAD"
        out = subprocess.run(
            ["git", "log", "--pretty=format:%s", rev_range],
            capture_output=True, text=True, check=True, timeout=60,
        ).stdout
    except (subprocess.SubprocessError, OSError) as exc:
        print(f"[gen_update_json] git log 读取失败: {exc}", file=sys.stderr)
        return []

    items = []
    for line in out.splitlines():
        line = line.strip()
        if not line or line.startswith("Merge "):
            continue
        items.append(line)
        if len(items) >= limit:
            break
    return items


def extract_changelog(md_path: Path, version: str, limit: int = 12) -> list[str]:
    """回退方案：从 CHANGELOG.md 抽出指定版本的条目。"""
    if not md_path.exists():
        return []
    text = md_path.read_text(encoding="utf-8")
    pattern = re.compile(
        r"^##\s*\[v?" + re.escape(version) + r"\][^\n]*\n(.*?)(?=^##\s|\Z)",
        re.MULTILINE | re.DOTALL,
    )
    match = pattern.search(text)
    if not match:
        return []
    items = []
    for line in match.group(1).splitlines():
        line = line.strip()
        if line.startswith(("- ", "* ")):
            items.append(line[2:].strip())
        if len(items) >= limit:
            break
    return items


def apply_proxy_prefix(apk_url: str, prefix: str) -> str:
    """可选：把加速前缀拼进 apkUrl（CI 默认不用，交给客户端设置页）。"""
    prefix = prefix.strip()
    if not prefix:
        return apk_url
    if prefix.endswith("="):
        return prefix + apk_url
    return prefix.rstrip("/") + "/" + apk_url


def main() -> int:
    parser = argparse.ArgumentParser(description="生成 App 更新清单 update.json")
    parser.add_argument("--version-code", type=int, required=True, help="整型版本号，必须递增")
    parser.add_argument("--version-name", required=True, help="展示版本名，如 0.0.2")
    parser.add_argument("--apk", help="APK 文件路径，用于读版本、算 sha256 与大小")
    parser.add_argument("--apk-url", required=True, help="APK 下载直链（GitHub 官方直链）")
    parser.add_argument("--changelog", default="docs/CHANGELOG.md", help="CHANGELOG.md 回退路径")
    parser.add_argument("--prev-tag", help="上一个发布的 tag，用于从 git 提交生成更新说明")
    parser.add_argument("--aapt2", help="aapt2 可执行文件路径（默认自动在 ANDROID_HOME 下查找）")
    parser.add_argument("--proxy-prefix", default="", help="可选：写入清单的下载加速前缀（一般留空）")
    parser.add_argument("--channel", default="beta", choices=["beta", "stable"])
    parser.add_argument("--min-supported-version-code", type=int, default=0)
    parser.add_argument("--force", action="store_true")
    parser.add_argument("--output", default="update.json")
    args = parser.parse_args()

    # ---- 1. 从 APK 读版本并交叉校验 ----
    apk_path = Path(args.apk) if args.apk else None
    if apk_path and not apk_path.exists():
        print(f"[gen_update_json] 找不到 APK: {apk_path}", file=sys.stderr)
        return 1

    aapt2 = find_aapt2(args.aapt2)
    apk_version = read_apk_version(aapt2, apk_path) if apk_path else None
    if apk_version:
        apk_code, apk_name = apk_version
        print(f"[gen_update_json] aapt2 读出 APK 版本: {apk_name} (code {apk_code})")
        if int(apk_code) != args.version_code:
            print(
                f"[gen_update_json] 错误：APK versionCode={apk_code} 与传入的 "
                f"--version-code={args.version_code} 不一致，请检查是否打了错误的包",
                file=sys.stderr,
            )
            return 1
        if apk_name and apk_name != args.version_name:
            print(
                f"[gen_update_json] 警告：APK versionName={apk_name} 与 --version-name={args.version_name} 不一致",
                file=sys.stderr,
            )
    elif apk_path:
        print("[gen_update_json] 警告：未找到 aapt2，跳过 APK 版本交叉校验", file=sys.stderr)

    # ---- 2. sha256 与大小 ----
    sha256 = ""
    size_bytes = 0
    if apk_path:
        sha256 = sha256_of(apk_path)
        size_bytes = apk_path.stat().st_size
    else:
        print("[gen_update_json] 未提供 --apk，sha256 与 sizeBytes 将为空", file=sys.stderr)

    # ---- 3. 更新说明：git 提交优先，CHANGELOG.md 回退 ----
    changelog = changelog_from_git(args.prev_tag)
    source = f"git {args.prev_tag}..HEAD"
    if not changelog:
        changelog = extract_changelog(Path(args.changelog), args.version_name)
        source = args.changelog
    print(f"[gen_update_json] 更新说明来源: {source}（{len(changelog)} 条）")

    # ---- 4. 组装清单 ----
    manifest = {
        "versionCode": args.version_code,
        "versionName": args.version_name,
        "minSupportedVersionCode": args.min_supported_version_code,
        "publishedAt": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "channel": args.channel,
        "apkUrl": apply_proxy_prefix(args.apk_url, args.proxy_prefix),
        "sha256": sha256,
        "sizeBytes": size_bytes,
        "changelog": changelog,
        "forceUpdate": bool(args.force),
        "releaseNotesUrl": "",
    }

    output = Path(args.output)
    output.write_text(
        json.dumps(manifest, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    print(f"[gen_update_json] 已写入 {output}")
    print(json.dumps(manifest, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main())
