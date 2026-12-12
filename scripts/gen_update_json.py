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
        --changelog docs/CHANGELOG.md \
        --output update.json

字段含义见 core/update/UpdateManifest.kt，改动必须两边同步。
"""

import argparse
import hashlib
import json
import re
import sys
from datetime import datetime, timezone
from pathlib import Path


def sha256_of(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def extract_changelog(md_path: Path, version: str, limit: int = 8) -> list[str]:
    """从 CHANGELOG.md 里抽出指定版本的条目。

    约定格式：
        ## [0.0.2] - 2026-12-11
        - 修复 xxx
        - 新增 yyy
    找不到就返回空列表（不能让发布流程因为 changelog 不规整而失败）。
    """
    if not md_path.exists():
        return []

    text = md_path.read_text(encoding="utf-8")
    # 匹配 "## [0.0.2]" 或 "## [v0.0.2]" 开头的小节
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


def main() -> int:
    parser = argparse.ArgumentParser(description="生成 App 更新清单 update.json")
    parser.add_argument("--version-code", type=int, required=True, help="整型版本号，必须递增")
    parser.add_argument("--version-name", required=True, help="展示版本名，如 0.0.2")
    parser.add_argument("--apk", help="APK 文件路径，用于计算 sha256 与大小")
    parser.add_argument("--apk-url", required=True, help="APK 下载直链")
    parser.add_argument("--changelog", default="docs/CHANGELOG.md", help="CHANGELOG.md 路径")
    parser.add_argument("--channel", default="beta", choices=["beta", "stable"])
    parser.add_argument(
        "--min-supported-version-code",
        type=int,
        default=0,
        help="低于该 versionCode 的客户端强制更新",
    )
    parser.add_argument("--force", action="store_true", help="强制所有旧版本更新")
    parser.add_argument("--output", default="update.json")
    args = parser.parse_args()

    sha256 = ""
    size_bytes = 0
    if args.apk:
        apk_path = Path(args.apk)
        if not apk_path.exists():
            print(f"[gen_update_json] 找不到 APK: {apk_path}", file=sys.stderr)
            return 1
        sha256 = sha256_of(apk_path)
        size_bytes = apk_path.stat().st_size
    else:
        print("[gen_update_json] 未提供 --apk，sha256 与 sizeBytes 将为空", file=sys.stderr)

    manifest = {
        "versionCode": args.version_code,
        "versionName": args.version_name,
        "minSupportedVersionCode": args.min_supported_version_code,
        "publishedAt": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "channel": args.channel,
        "apkUrl": args.apk_url,
        "sha256": sha256,
        "sizeBytes": size_bytes,
        "changelog": extract_changelog(Path(args.changelog), args.version_name),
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
