// デモ用ページ（Amazon にログインせずにリモコン操作を試すためのもの）。
// アプリ内のアセットから https://appassets.androidplatform.net/demo/ として配信される。
'use strict';

// 言語はアプリの言語設定（既定はシステムの言語）に合わせて ?lang= で渡される
const params = new URLSearchParams(location.search);
const lang = params.get('lang') === 'ja' ? 'ja' : 'en';
document.documentElement.lang = lang;

const T = {
  ja: {
    libTitle: 'デモ ライブラリ',
    libLead: 'Amazon にログインせずに、このアプリのリモコン操作を試せるデモです。本を選んで開いてください（本の内容はデモ用のサンプルです）。',
    helpTitle: '操作方法',
    help: [
      'ポインターモード：十字キーでカーソル移動、OK でクリック。カーソルを画面の上下端まで動かすとスクロールします。',
      '本を開くと自動でページ送りモードに、ライブラリに戻ると自動でポインターモードに切り替わります。',
      'ページ送りモード：←→ でページ送り、↑↓ で設定したページ数ずつジャンプします。',
      'OK 2回押しでモード切り替え、OK 長押しでメニュー（設定・ライブラリ・終了など）。',
      '戻るキー：本からデモ ライブラリへ、デモ ライブラリから Amazon のライブラリへ戻ります。',
    ],
    bookTitle: (n, dir) => `サンプル本 ${n}（${dir === 'rtl' ? '右開き' : '左開き'}）`,
    nextHint: (k) => `${k} で次のページ`,
    back: '← ライブラリ',
    pageOf: (p, n) => `${p} / ${n} ページ`,
    first: (n) => `デモ用のサンプル本です（全 ${n} ページ）。`,
    body: (p, next, prev) => `これはサンプル本の ${p} ページ目です。ページ送りモードでは ${next} で次のページ、${prev} で前のページへ移動します。↑↓ を押すと、設定したページ数だけまとめて移動します。ポインターモードでは、画面の左右をクリックしてもページをめくれます。`,
    last: '最後のページです。戻るキーでライブラリに戻ります。',
  },
  en: {
    libTitle: 'Demo Library',
    libLead: 'Try this app\'s remote-control features without signing in to Amazon. Pick a book to open it (the books are sample content for this demo).',
    helpTitle: 'How to use',
    help: [
      'Pointer mode: the D-pad moves the cursor and OK clicks. Move the cursor to the top or bottom edge to scroll.',
      'Opening a book switches to page mode automatically; returning to the library switches back to pointer mode.',
      'Page mode: Left/Right turn pages, Up/Down jump by the number of pages set in Settings.',
      'Press OK twice to switch modes. Long-press OK for the menu (settings, library, exit, etc.).',
      'Back: from a book to the demo library, and from the demo library to your Amazon library.',
    ],
    bookTitle: (n, dir) => `Sample Book ${n} (${dir === 'rtl' ? 'right-to-left' : 'left-to-right'})`,
    nextHint: (k) => `${k} for next page`,
    back: '← Library',
    pageOf: (p, n) => `Page ${p} of ${n}`,
    first: (n) => `This is a sample book for the demo (${n} pages).`,
    body: (p, next, prev) => `This is page ${p} of the sample book. In page mode, press ${next} for the next page and ${prev} for the previous page. Up/Down jump several pages at once. In pointer mode, you can also click the left or right side of the screen to turn pages.`,
    last: 'This is the last page. Press Back to return to the library.',
  },
}[lang];

const COLORS = ['#8d3b2f', '#2f5d8d', '#3c7a4a', '#7a5a2f', '#5b3f86', '#2f7a7a'];
const BOOKS = Array.from({ length: 12 }, (_, i) => ({
  id: i + 1,
  dir: i % 2 === 0 ? 'rtl' : 'ltr',
  color: COLORS[i % COLORS.length],
  pages: 120,
}));

function el(tag, cls, text) {
  const e = document.createElement(tag);
  if (cls) e.className = cls;
  if (text != null) e.textContent = text;
  return e;
}

function renderLibrary() {
  document.title = T.libTitle;
  document.getElementById('title').textContent = T.libTitle;
  document.getElementById('lead').textContent = T.libLead;
  document.getElementById('helpTitle').textContent = T.helpTitle;

  const grid = document.getElementById('books');
  for (const b of BOOKS) {
    const a = el('a', 'card');
    a.href = `book.html?b=${b.id}&lang=${lang}`;
    a.style.background = b.color;
    a.appendChild(el('span', 'num', String(b.id)));
    a.appendChild(el('span', 'title', T.bookTitle(b.id, b.dir)));
    a.appendChild(el('span', 'dir', T.nextHint(b.dir === 'rtl' ? '←' : '→')));
    grid.appendChild(a);
  }
  const help = document.getElementById('help');
  for (const line of T.help) help.appendChild(el('li', null, line));
}

function renderBook() {
  const id = Math.min(Math.max(parseInt(params.get('b'), 10) || 1, 1), BOOKS.length);
  const book = BOOKS[id - 1];
  const rtl = book.dir === 'rtl';
  const nextKey = rtl ? '←' : '→';
  const prevKey = rtl ? '→' : '←';
  let page = 1;

  document.title = T.bookTitle(id, book.dir);
  document.getElementById('title').textContent = T.bookTitle(id, book.dir);
  const back = document.getElementById('back');
  back.textContent = T.back;
  back.href = `index.html?lang=${lang}`;
  document.body.classList.toggle('rtl', rtl);
  document.getElementById('hint').textContent = T.nextHint(nextKey);

  const pageEl = document.getElementById('page');
  const textEl = document.getElementById('text');
  const numEl = document.getElementById('pagenum');
  const bar = document.getElementById('bar');

  function show() {
    pageEl.textContent = String(page);
    let text = T.body(page, nextKey, prevKey);
    if (page === 1) text = T.first(book.pages) + ' ' + text;
    if (page === book.pages) text = text + ' ' + T.last;
    textEl.textContent = text;
    numEl.textContent = T.pageOf(page, book.pages);
    const pct = (page / book.pages) * 100;
    bar.style.width = pct + '%';
    // 右開きの本は進捗バーも右から伸ばす
    bar.style.marginLeft = rtl ? (100 - pct) + '%' : '0';
  }

  function turn(delta) {
    const p = Math.min(Math.max(page + delta, 1), book.pages);
    if (p !== page) {
      page = p;
      show();
    }
  }

  document.addEventListener('keydown', (e) => {
    if (e.key === 'ArrowLeft') { turn(rtl ? +1 : -1); e.preventDefault(); }
    if (e.key === 'ArrowRight') { turn(rtl ? -1 : +1); e.preventDefault(); }
  });
  document.getElementById('left').addEventListener('click', () => turn(rtl ? +1 : -1));
  document.getElementById('right').addEventListener('click', () => turn(rtl ? -1 : +1));

  show();
}
