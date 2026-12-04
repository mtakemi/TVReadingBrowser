"""README と Google Play 用の TV スクリーンショット（1920x1080, docs/screenshots/）を、アプリ内蔵のデモページから作る。

テレビ（1080p, density 2）と同じく CSS 960x540 で表示し、2 倍で撮影する。
アプリが重ねて描くカーソル（CursorView）とトーストは、ここで同じ見た目のものを重ねる。

実行（Docker、日本語の縦書きには Noto CJK フォントが必要）:
  docker run --rm -v "<repo>:/w" -w /w mcr.microsoft.com/playwright/python:v1.49.0-noble sh -c \
    "apt-get update -qq && apt-get install -y -qq fonts-noto-cjk && pip install -q playwright==1.49.0 && python scripts/screenshots.py"
"""
from pathlib import Path

from playwright.sync_api import sync_playwright

ROOT = Path(__file__).resolve().parent.parent
DEMO = ROOT / "app" / "src" / "main" / "assets" / "demo"
OUT = ROOT / "docs" / "screenshots"

# CursorView と同じ形の矢印（先端が (x, y)、s = 1.4）
CURSOR_JS = """
([x, y]) => {
  const s = 1.4;
  const pts = [[0,0],[0,20],[5,15.5],[8.5,23],[11.5,21.5],[8,14.5],[14.5,14.5]]
    .map(([px, py]) => `${x + px * s},${y + py * s}`).join(' ');
  const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
  svg.setAttribute('style', 'position:fixed;left:0;top:0;width:100vw;height:100vh;pointer-events:none;z-index:9999');
  svg.innerHTML = `<polygon points="${pts}" fill="#fff" stroke="#000" stroke-width="1.5" stroke-linejoin="round"/>`;
  document.body.appendChild(svg);
}
"""

# Android のトーストに近い見た目
TOAST_JS = """
(text) => {
  const t = document.createElement('div');
  t.textContent = text;
  t.setAttribute('style', [
    'position:fixed', 'left:50%', 'bottom:64px', 'transform:translateX(-50%)',
    'background:rgba(40,40,40,.92)', 'color:#fff', 'padding:10px 20px', 'border-radius:22px',
    'font:15px sans-serif', 'z-index:9999', 'white-space:nowrap',
  ].join(';'));
  document.body.appendChild(t);
}
"""

SHOTS = {
    "ja": {
        "library": "index.html?lang=ja",
        "book": "book.html?b=1&lang=ja",
        "turn": "ArrowLeft",  # 右開き：← で次ページ
        "toast": "ページ送りモード：←→ でページ送り／↑↓ で 10 ページジャンプ",
    },
    "en": {
        "library": "index.html?lang=en",
        "book": "book.html?b=2&lang=en",
        "turn": "ArrowRight",  # 左開き：→ で次ページ
        "toast": "Page mode: Left/Right turn pages, Up/Down jump 10 pages",
    },
}


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    with sync_playwright() as p:
        browser = p.chromium.launch()
        page = browser.new_page(viewport={"width": 960, "height": 540}, device_scale_factor=2)
        for lang, s in SHOTS.items():
            # 1. ライブラリ（ポインターモード：カーソルを本の上に置いてホバー表示）
            page.goto((DEMO / s["library"].split("?")[0]).as_uri() + "?" + s["library"].split("?")[1])
            cursor = (350, 260)
            page.mouse.move(*cursor)
            page.evaluate(CURSOR_JS, list(cursor))
            page.screenshot(path=str(OUT / f"tv-1-library-{lang}.png"))

            # 2. 本（ページ送りモード：数ページ進めてトーストを表示）
            page.goto((DEMO / s["book"].split("?")[0]).as_uri() + "?" + s["book"].split("?")[1])
            page.mouse.move(0, 0)
            for _ in range(11):
                page.keyboard.press(s["turn"])
            page.evaluate(TOAST_JS, s["toast"])
            page.screenshot(path=str(OUT / f"tv-2-book-{lang}.png"))
        browser.close()


if __name__ == "__main__":
    main()
