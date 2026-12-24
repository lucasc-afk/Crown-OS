#!/usr/bin/env python3
"""
CROWN OS Pure-IPv4 IPTV Playlist Merger
Fetches regional M3U/M3U8 sources, strips all IPv6 stream URLs, tags each entry
with its regional group-title, deduplicates exact stream URLs, writes
playlists/crown_ipv4.m3u8, and updates per-region channel counts in README.md.
"""

from __future__ import annotations

import concurrent.futures
import ipaddress
import os
import re
import sys
import urllib.error
import urllib.parse
import urllib.request
from datetime import datetime, timezone
from pathlib import Path
from typing import Dict, List, Optional, Tuple

ROOT_DIR = Path(__file__).resolve().parent.parent
OUTPUT_PATH = ROOT_DIR / "playlists" / "crown_ipv4.m3u8"
README_PATH = ROOT_DIR / "README.md"

USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) CrownOS-IPTV-Merger/1.1"
FETCH_TIMEOUT = 25

REGIONAL_SOURCES: List[Tuple[str, List[str]]] = [
    ("中國大陸", [
        "https://live.zhoujie218.top/tv/iptv4.m3u",
        "https://tv.iill.top/m3u/Gather",
        "https://raw.githubusercontent.com/joevess/IPTV/main/m3u/iptv.m3u",
        "https://raw.githubusercontent.com/Kimentanm/aptv/master/m3u/iptv.m3u",
    ]),
    ("台灣", [
        "https://iptv-org.github.io/iptv/countries/tw.m3u",
        "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlists/playlist_taiwan.m3u8",
    ]),
    ("澳洲", [
        "https://iptv-org.github.io/iptv/countries/au.m3u",
        "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlists/playlist_australia.m3u8",
    ]),
    ("紐西蘭", [
        "https://i.mjh.nz/nz/raw-tv.m3u8",
        "https://iptv-org.github.io/iptv/countries/nz.m3u",
    ]),
    ("美國", [
        "https://iptv-org.github.io/iptv/countries/us.m3u",
        "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlists/playlist_usa.m3u8",
        "https://i.mjh.nz/PlutoTV/us.m3u8",
        "https://i.mjh.nz/SamsungTVPlus/us.m3u8",
        "https://i.mjh.nz/Plex/us.m3u8",
    ]),
    ("英國", [
        "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlists/playlist_uk.m3u8",
        "https://iptv-org.github.io/iptv/countries/uk.m3u",
    ]),
    ("加拿大", [
        "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlists/playlist_canada.m3u8",
        "https://iptv-org.github.io/iptv/countries/ca.m3u",
    ]),
    ("日本", [
        "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlists/playlist_japan.m3u8",
        "https://iptv-org.github.io/iptv/countries/jp.m3u",
        "https://iptv-org.github.io/iptv/languages/jpn.m3u",
    ]),
    ("韓國", [
        "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlists/playlist_korea.m3u8",
        "https://iptv-org.github.io/iptv/countries/kr.m3u",
        "https://iptv-org.github.io/iptv/languages/kor.m3u",
    ]),
    ("以色列", [
        "https://iptv-org.github.io/iptv/countries/il.m3u",
        "https://iptv-org.github.io/iptv/languages/heb.m3u",
        "https://raw.githubusercontent.com/RokuIL/Live-From-Israel/master/Channels.m3u8",
        "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlists/playlist_israel.m3u8",
        "https://gist.githubusercontent.com/meatyite/464ab8948b4476757163e37a8d6aee7b/raw/israeltv.m3u",
    ]),
    ("體育／網球", [
        "https://iptv-org.github.io/iptv/categories/sports.m3u",
        "https://live.hacks.tools/iptv/categories/sports.m3u",
    ]),
]

DIRECT_CHANNELS: List[Tuple[str, str, str]] = [
    (
        "體育／網球",
        "Tennis Channel International",
        "https://cdn-uw2-prod.tsv2.amagi.tv/linear/amg01444-tennischannelth-tennischnlintl-lggb/playlist.m3u8",
    ),
]

ATTR_RE = re.compile(r'([a-zA-Z0-9_-]+)\s*=\s*"([^"]*)"')
IPV6_INLINE_RE = re.compile(r"(?:://\[|\[[0-9a-fA-F:]{2,}\])")


def is_ipv6_url(url: str) -> bool:
    """Return True if the stream URL uses an IPv6 literal or bracketed IPv6 host."""
    if not url:
        return True
    if IPV6_INLINE_RE.search(url):
        return True
    try:
        parsed = urllib.parse.urlsplit(url)
    except ValueError:
        return True
    netloc = parsed.netloc
    if "[" in netloc or "]" in netloc:
        return True
    host = parsed.hostname
    if not host:
        return True
    if ":" in host:
        return True
    try:
        ip = ipaddress.ip_address(host)
        if ip.version == 6:
            return True
    except ValueError:
        pass
    return False


def is_valid_stream_url(line: str) -> bool:
    low = line.lower()
    return (
        low.startswith("http://")
        or low.startswith("https://")
        or low.startswith("rtsp://")
        or low.startswith("rtmp://")
        or low.startswith("mms://")
    )


def fetch_url(url: str) -> Tuple[str, Optional[str], Optional[str]]:
    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    try:
        with urllib.request.urlopen(req, timeout=FETCH_TIMEOUT) as resp:
            raw = resp.read()
            text = raw.decode("utf-8", errors="replace")
            return url, text, None
    except Exception as exc:
        return url, None, str(exc)


def build_extinf_line(raw_extinf: Optional[str], region: str, fallback_name: str) -> str:
    attrs: Dict[str, str] = {}
    name = fallback_name
    if raw_extinf:
        for m in ATTR_RE.finditer(raw_extinf):
            attrs[m.group(1).lower()] = m.group(2).strip()
        comma = raw_extinf.rfind(",")
        if comma >= 0:
            parsed_name = raw_extinf[comma + 1:].strip()
            if parsed_name:
                name = parsed_name
    if not name:
        name = attrs.get("tvg-name") or fallback_name

    # Force regional group-title cleanly
    attrs["group-title"] = region
    ordered_keys = ["tvg-id", "tvg-name", "tvg-logo", "group-title"]
    parts: List[str] = []
    for k in ordered_keys:
        v = attrs.get(k)
        if v:
            safe_v = v.replace('"', "'")
            parts.append(f'{k}="{safe_v}"')
    attr_str = (" " + " ".join(parts)) if parts else ""
    clean_name = name.replace("\r", " ").replace("\n", " ").strip()
    return f"#EXTINF:-1{attr_str},{clean_name}"


def parse_m3u_entries(text: str, region: str) -> Tuple[List[Tuple[str, List[str], str]], int]:
    """
    Returns (entries, ipv6_filtered_count) where each entry is:
    (extinf_line, extra_vlc_opts, stream_url)
    """
    entries: List[Tuple[str, List[str], str]] = []
    ipv6_skipped = 0
    pending_extinf: Optional[str] = None
    pending_opts: List[str] = []
    idx = 0

    for raw_line in text.splitlines():
        line = raw_line.strip()
        if not line:
            continue
        if line.startswith("#EXTINF:"):
            pending_extinf = line
            pending_opts = []
        elif line.startswith("#EXTVLCOPT:"):
            pending_opts.append(line)
        elif line.startswith("#"):
            continue
        elif is_valid_stream_url(line):
            if is_ipv6_url(line):
                ipv6_skipped += 1
                pending_extinf = None
                pending_opts = []
                continue
            idx += 1
            extinf = build_extinf_line(pending_extinf, region, f"{region} 頻道 {idx}")
            entries.append((extinf, pending_opts, line))
            pending_extinf = None
            pending_opts = []
    return entries, ipv6_skipped


def update_readme_stats(region_counts: List[Tuple[str, int]], total: int, ipv6_skipped: int, dup_skipped: int) -> None:
    if not README_PATH.exists():
        return
    content = README_PATH.read_text(encoding="utf-8")
    start_marker = "<!-- IPTV_STATS_START -->"
    end_marker = "<!-- IPTV_STATS_END -->"
    if start_marker not in content or end_marker not in content:
        return

    now_utc = datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M UTC")
    lines = [
        start_marker,
        f"_Last auto-updated: **{now_utc}** · Pure IPv4 only (`{ipv6_skipped}` IPv6 filtered, `{dup_skipped}` duplicate URLs removed)_",
        "",
        "| Region (`group-title`) | Channels |",
        "| :--- | ---: |",
    ]
    for region, cnt in region_counts:
        lines.append(f"| {region} | {cnt:,} |")
    lines.append(f"| **Total** | **{total:,}** |")
    lines.append(end_marker)

    block = "\n".join(lines)
    pattern = re.compile(
        re.escape(start_marker) + r".*?" + re.escape(end_marker),
        flags=re.DOTALL,
    )
    updated = pattern.sub(block, content)
    README_PATH.write_text(updated, encoding="utf-8")


def main() -> int:
    all_urls: List[str] = []
    for _, urls in REGIONAL_SOURCES:
        all_urls.extend(urls)

    print(f"Fetching {len(all_urls)} IPTV sources concurrently...")
    fetched: Dict[str, Optional[str]] = {}
    errors: Dict[str, str] = {}

    with concurrent.futures.ThreadPoolExecutor(max_workers=10) as pool:
        future_map = {pool.submit(fetch_url, u): u for u in all_urls}
        for fut in concurrent.futures.as_completed(future_map):
            url, text, err = fut.result()
            if err:
                errors[url] = err
                print(f"  [WARN] Failed {url}: {err}")
            else:
                fetched[url] = text
                print(f"  [OK]   Fetched {url} ({len(text or ''):,} chars)")

    seen_urls = set()
    output_lines: List[str] = ["#EXTM3U"]
    region_counts: List[Tuple[str, int]] = []
    total_channels = 0
    total_ipv6_skipped = 0
    total_dup_skipped = 0

    for region, urls in REGIONAL_SOURCES:
        region_count = 0

        # Add direct single-channel entries belonging to this region first
        for d_region, d_name, d_url in DIRECT_CHANNELS:
            if d_region == region and not is_ipv6_url(d_url) and d_url not in seen_urls:
                seen_urls.add(d_url)
                output_lines.append(f'#EXTINF:-1 group-title="{region}",{d_name}')
                output_lines.append(d_url)
                region_count += 1
                total_channels += 1

        for url in urls:
            text = fetched.get(url)
            if not text:
                continue
            entries, ipv6_cnt = parse_m3u_entries(text, region)
            total_ipv6_skipped += ipv6_cnt
            for extinf, opts, stream_url in entries:
                if stream_url in seen_urls:
                    total_dup_skipped += 1
                    continue
                seen_urls.add(stream_url)
                output_lines.append(extinf)
                output_lines.extend(opts)
                output_lines.append(stream_url)
                region_count += 1
                total_channels += 1

        region_counts.append((region, region_count))

    OUTPUT_PATH.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT_PATH.write_text("\n".join(output_lines) + "\n", encoding="utf-8")

    update_readme_stats(region_counts, total_channels, total_ipv6_skipped, total_dup_skipped)

    print("\n================ CROWN OS IPv4 IPTV SUMMARY ================")
    for region, cnt in region_counts:
        print(f"  {region:<12} : {cnt:>6,} channels")
    print("------------------------------------------------------------")
    print(f"  TOTAL        : {total_channels:>6,} channels")
    print(f"  IPv6 Skipped : {total_ipv6_skipped:>6,}")
    print(f"  Exact Dups   : {total_dup_skipped:>6,}")
    print(f"  Failed URLs  : {len(errors):>6,}")
    print(f"  Output File  : {OUTPUT_PATH}")
    print("============================================================")
    return 0 if total_channels > 0 else 1


if __name__ == "__main__":
    sys.exit(main())
