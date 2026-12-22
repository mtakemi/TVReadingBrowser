package com.simplewebbrowser.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.WebBackForwardList;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.regex.Pattern;

/**
 * Kindle Cloud Reader を全画面で表示し、Google TV リモコンで操作するだけのブラウザ。
 *
 * ページ送りモード（本を開いているときの既定）
 *   ←/→       : ページ送り（Web 版 Kindle の矢印キー操作をそのまま渡す）
 *   ↑/↓       : 設定ページ数ぶん進む／戻る
 *   OK        : ポインターモードへ
 *   OK 長押し : メニュー
 *   戻る      : ライブラリへ戻る（履歴を戻る）
 *
 * ポインターモード（ライブラリやログイン画面での既定）
 *   十字キー  : カーソル移動（押し続けると加速、上下端でスクロール）
 *   OK        : クリック
 *   OK 2回    : ページ送りモードへ
 *   OK 長押し : メニュー
 *   戻る      : ライブラリ以外ではライブラリへ、ライブラリとログイン画面では 2 回押しで終了
 *
 * 閲覧画面を開くとページ送りモード、ライブラリ等ではポインターモードに自動で切り替わる。
 *
 * メニューの「デモ」で、アプリ内蔵のサンプル（ライブラリと本）を開き、
 * Amazon にログインせずにリモコン操作を試せる（Google Play の審査用にも使う）。
 */
public class MainActivity extends Activity {
    /**
     * Amazon の国（ドメイン, 国コード）。ライブラリは https://read.<ドメイン>/kindle-library。
     * 移動を許可するドメインもこの一覧から決まる。
     */
    private static final String[][] REGIONS = {
            {"amazon.co.jp", "JP"},
            {"amazon.com", "US"},
            {"amazon.co.uk", "GB"},
            {"amazon.de", "DE"},
            {"amazon.fr", "FR"},
            {"amazon.es", "ES"},
            {"amazon.it", "IT"},
            {"amazon.ca", "CA"},
            {"amazon.com.au", "AU"},
            {"amazon.in", "IN"},
            {"amazon.com.br", "BR"},
            {"amazon.com.mx", "MX"},
    };
    /**
     * デモページの配信元。Android がアプリ内コンテンツ配信用に予約しているドメインで、
     * ネットワークには出ず shouldInterceptRequest でアセット（assets/demo/）を返す。
     */
    private static final String DEMO_HOST = "appassets.androidplatform.net";
    private static final String DEMO_PATH = "/demo/";
    private static final Pattern DEMO_FILE = Pattern.compile("[a-z0-9_-]+\\.(html|css|js)");
    private static final String DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    private static final long LONG_PRESS_MS = 600;
    private static final long JUMP_INTERVAL_MS = 150;
    private static final int[] JUMP_CHOICES = {5, 10, 20, 50};
    /** カーソル速度の倍率（1 = v1.3 までの速さ） */
    private static final float[] SPEED_CHOICES = {1f, 1.5f, 2f, 3f, 4f};
    private static final int[] DOUBLE_TAP_CHOICES = {200, 300, 400, 500};

    private static final String PREF_LAST_URL = "last_url";
    private static final String PREF_RTL = "rtl";
    private static final String PREF_JUMP = "jump_pages";
    private static final String PREF_SPEED = "cursor_speed";
    private static final String PREF_DOUBLE_TAP = "double_tap_ms";
    private static final String PREF_LANG = "language";
    private static final String PREF_REGION = "region";
    /** 言語設定の値（"system" = 端末の言語に従う） */
    private static final String[] LANG_CODES = {"system", "ja", "en"};

    private WebView web;
    /** 言語設定を反映した文字列リソース */
    private Resources lr;
    private CursorView cursor;
    private SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private boolean pointerMode;
    private Boolean lastWasReader;
    private long lastBackAt;
    private int pendingJump;
    private int jumpKey;
    private Toast toast;
    private long lastToggleAt;
    private boolean clickPending;
    private boolean signinHintShown;

    private final Runnable pendingClick = () -> {
        clickPending = false;
        clickAtCursor();
    };

    private final Runnable jumpStep = new Runnable() {
        @Override
        public void run() {
            if (pendingJump <= 0) return;
            pendingJump--;
            sendKey(jumpKey);
            if (pendingJump > 0) handler.postDelayed(this, JUMP_INTERVAL_MS);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("settings", MODE_PRIVATE);
        applyLanguage();

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        web = new WebView(this);
        cursor = new CursorView(this);
        root.addView(web, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(cursor, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);

        setupWebView();
        setPointerMode(true, false);

        if (savedInstanceState == null || web.restoreState(savedInstanceState) == null) {
            String start = prefs.getString(PREF_LAST_URL, homeUrl());
            Uri su = Uri.parse(start);
            if (!"https".equals(su.getScheme()) || !isReadAmazon(su) || !isAllowedHost(su.getHost())) {
                start = homeUrl();
            }
            web.loadUrl(start);
        }
        web.requestFocus();
    }

    private void setupWebView() {
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setUserAgentString(DESKTOP_UA);
        ws.setUseWideViewPort(true);
        ws.setLoadWithOverviewMode(true);
        ws.setBuiltInZoomControls(false);
        ws.setSupportMultipleWindows(false);
        ws.setJavaScriptCanOpenWindowsAutomatically(true);
        ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setAllowFileAccess(false);
        ws.setAllowContentAccess(false);
        // 既定では、タッチ操作でない状態（TV）で WebView がフォーカスを得るたびに
        // ページの最初の要素（「コンテンツにスキップ」リンク等）へフォーカスを移してしまい、
        // クリックした入力欄からフォーカスが外れてキーボードが出なくなる
        ws.setNeedInitialFocus(false);

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(web, false);

        web.setFocusable(true);
        web.setFocusableInTouchMode(true);
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (isAllowedNavigation(uri)) return false;
                if (request.isForMainFrame()) {
                    showToast(s(R.string.toast_blocked, uri.getHost()));
                }
                return true;
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                return isDemoUri(uri) ? demoResponse(uri) : null;
            }

            @Override
            public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
                onUrlChanged(url);
                hideFocusRing();
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                hideFocusRing();
            }
        });
    }

    /**
     * 矢印キーを送るとページ側がキーボード操作とみなし、ページめくり領域などに
     * フォーカス枠を表示したままにするので、ページ内のフォーカス枠を CSS で消す。
     */
    private void hideFocusRing() {
        web.evaluateJavascript(
                "(function(){if(document.getElementById('__tv_nofocus'))return;"
                        + "var s=document.createElement('style');s.id='__tv_nofocus';"
                        + "s.textContent='*:focus,*:focus-visible{outline:none!important;"
                        + "box-shadow:none!important;}*:focus-within{outline:none!important;}';"
                        + "(document.head||document.documentElement).appendChild(s);})()",
                null);
    }

    // ---- URL / モード ----

    /** REGIONS 以外に許可する Amazon のドメイン */
    private static final String[] EXTRA_ALLOWED_DOMAINS = {"amazon.jp"};

    /** 移動を許可するホスト（各国の Amazon ドメインとそのサブドメイン） */
    private static boolean isAllowedHost(String host) {
        if (host == null) return false;
        String h = host.toLowerCase(java.util.Locale.ROOT);
        for (String[] r : REGIONS) {
            if (h.equals(r[0]) || h.endsWith("." + r[0])) return true;
        }
        for (String d : EXTRA_ALLOWED_DOMAINS) {
            if (h.equals(d) || h.endsWith("." + d)) return true;
        }
        return false;
    }

    // ---- デモ ----

    private static boolean isDemoUri(Uri u) {
        return "https".equals(u.getScheme()) && DEMO_HOST.equalsIgnoreCase(u.getHost());
    }

    private static boolean isDemoUrl(String url) {
        return url != null && isDemoUri(Uri.parse(url));
    }

    /** デモの本の画面か */
    private static boolean isDemoReaderUrl(String url) {
        return isDemoUrl(url) && lowerPath(Uri.parse(url)).endsWith("/book.html");
    }

    /**
     * デモのライブラリ。アプリの言語設定（既定はシステムの言語）に合わせて日本語／英語で表示する
     * （審査担当者の端末は通常英語なので英語で表示される）。
     */
    private String demoUrl() {
        String lang = lr.getConfiguration().getLocales().get(0).getLanguage();
        return "https://" + DEMO_HOST + DEMO_PATH + "index.html?lang=" + ("ja".equals(lang) ? "ja" : "en");
    }

    /** assets/demo/ のファイルを返す。それ以外（パスの細工を含む）は 404 */
    private WebResourceResponse demoResponse(Uri u) {
        String path = u.getPath();
        String name = path != null && path.startsWith(DEMO_PATH) ? path.substring(DEMO_PATH.length()) : "";
        if (name.isEmpty()) name = "index.html";
        if (DEMO_FILE.matcher(name).matches()) {
            try {
                return new WebResourceResponse(demoMime(name), "utf-8", getAssets().open("demo/" + name));
            } catch (IOException ignored) {
                // 404 へ
            }
        }
        return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found",
                new HashMap<>(), new ByteArrayInputStream(new byte[0]));
    }

    private static String demoMime(String name) {
        if (name.endsWith(".css")) return "text/css";
        if (name.endsWith(".js")) return "text/javascript";
        return "text/html";
    }

    /**
     * read.amazon.* 以外の Amazon ドメインで移動を許すパス（ログイン・2 段階認証・確認画面など）。
     * ストアや商品ページには移動させない（アプリ内でデジタル商品を購入できないようにするため）。
     */
    private static final String[] AUTH_PATH_PREFIXES = {"/ap/", "/ax/", "/errors/validatecaptcha"};

    /**
     * 移動してよいページか。
     * - アドレスバーが無く移動先を確認できないため、フィッシング対策として https の Amazon ドメインのみ
     * - その中でも Kindle Cloud Reader（read.amazon.*）と、ログイン関連のページのみ
     * - アプリ内蔵のデモ
     */
    private static boolean isAllowedNavigation(Uri u) {
        if (!"https".equals(u.getScheme())) return false;
        if (isDemoUri(u)) return true;
        if (!isAllowedHost(u.getHost())) return false;
        if (isReadAmazon(u)) return true;
        String path = lowerPath(u);
        for (String p : AUTH_PATH_PREFIXES) {
            if (path.startsWith(p)) return true;
        }
        return false;
    }

    private String regionDomain() {
        String d = prefs.getString(PREF_REGION, REGIONS[0][0]);
        for (String[] r : REGIONS) if (r[0].equals(d)) return d;
        return REGIONS[0][0];
    }

    private String homeUrl() {
        return homeUrlFor(regionDomain());
    }

    private static String homeUrlFor(String domain) {
        return "https://read." + domain + "/kindle-library";
    }

    private String[] currentRegion() {
        String d = regionDomain();
        for (String[] r : REGIONS) if (r[0].equals(d)) return r;
        return REGIONS[0];
    }

    /** 国名（表示中の言語で）とドメイン */
    private String regionLabel(String[] r) {
        java.util.Locale display = lr.getConfiguration().getLocales().get(0);
        return new java.util.Locale("", r[1]).getDisplayCountry(display) + " — " + r[0];
    }

    private static boolean isReadAmazon(Uri u) {
        String host = u.getHost();
        return host != null && host.toLowerCase(java.util.Locale.ROOT).startsWith("read.amazon.");
    }

    private static String lowerPath(Uri u) {
        return u.getPath() == null ? "" : u.getPath().toLowerCase(java.util.Locale.ROOT);
    }

    /** ライブラリ（本の一覧）画面か */
    private static boolean isLibraryUrl(String url) {
        if (url == null) return false;
        Uri u = Uri.parse(url);
        return isReadAmazon(u) && lowerPath(u).contains("library");
    }

    /**
     * 本の閲覧画面か。read.amazon.* 上で、asin を含むか、
     * ライブラリ等の既知の一覧画面・トップ以外ならリーダーとみなす。
     */
    private static boolean isReaderUrl(String url) {
        if (url == null) return false;
        if (isDemoUrl(url)) return isDemoReaderUrl(url);
        Uri u = Uri.parse(url);
        if (!isReadAmazon(u)) return false;
        if (url.toLowerCase(java.util.Locale.ROOT).contains("asin")) return true;
        String path = lowerPath(u);
        if (path.isEmpty() || path.equals("/")) return false;
        return !(path.contains("library") || path.contains("notebook")
                || path.contains("landing") || path.contains("signin")
                || path.contains("settings") || path.contains("collection"));
    }

    private void onUrlChanged(String url) {
        if (url == null) return;
        if (isReadAmazon(Uri.parse(url))) {
            // 次回起動時に同じ本（またはライブラリ）から再開する
            prefs.edit().putString(PREF_LAST_URL, url).apply();
        }
        boolean reader = isReaderUrl(url);
        if (lastWasReader == null || lastWasReader != reader) {
            lastWasReader = reader;
            // 閲覧画面ならページ送りモード、それ以外（ライブラリ等）ならポインターモードに自動切替
            setPointerMode(!reader, true);
        }
        // ログイン画面では、ログイン不要のデモがあることを一度だけ知らせる
        if (!signinHintShown && isAllowedHost(Uri.parse(url).getHost())
                && lowerPath(Uri.parse(url)).contains("signin")) {
            signinHintShown = true;
            showLongToast(s(R.string.toast_demo_hint));
        }
    }

    private void setPointerMode(boolean on, boolean announce) {
        cancelPendingClick();
        pointerMode = on;
        cursor.setVisibility(on ? View.VISIBLE : View.GONE);
        if (announce) {
            showToast(on
                    ? s(R.string.toast_pointer_mode)
                    : s(R.string.toast_page_mode, jumpPages()));
        }
    }

    private boolean isRtl() { return prefs.getBoolean(PREF_RTL, true); }

    private int jumpPages() { return prefs.getInt(PREF_JUMP, 10); }

    private float cursorSpeed() { return prefs.getFloat(PREF_SPEED, 2f); }

    private long doubleTapMs() { return prefs.getInt(PREF_DOUBLE_TAP, 300); }

    private int nextKey() { return isRtl() ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT; }

    private int prevKey() { return isRtl() ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT; }

    // ---- キー入力 ----

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        // ソフトウェアキーボードからの入力（Enter 等）はそのまま Web ページへ
        if ((e.getFlags() & KeyEvent.FLAG_SOFT_KEYBOARD) != 0) {
            return super.dispatchKeyEvent(e);
        }
        int code = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;

        switch (code) {
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_BUTTON_A:
                if (!down) {
                    if (e.getEventTime() - e.getDownTime() >= LONG_PRESS_MS) {
                        showMenu();
                    } else {
                        onCenterClick();
                    }
                }
                return true;

            case KeyEvent.KEYCODE_MENU:
            case KeyEvent.KEYCODE_SETTINGS:
                if (!down) showMenu();
                return true;

            case KeyEvent.KEYCODE_BACK:
                if (!down) onBack();
                return true;

            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (pointerMode) {
                    if (down) moveCursor(code, e.getRepeatCount());
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    cancelJump();
                    web.dispatchKeyEvent(e);
                    return true;
                }
                if (down && e.getRepeatCount() == 0) {
                    jump(code == KeyEvent.KEYCODE_DPAD_UP ? +1 : -1);
                }
                return true;

            case KeyEvent.KEYCODE_PAGE_DOWN:
            case KeyEvent.KEYCODE_CHANNEL_DOWN:
            case KeyEvent.KEYCODE_MEDIA_NEXT:
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
            case KeyEvent.KEYCODE_BUTTON_R1:
                if (down) sendKey(nextKey());
                return true;

            case KeyEvent.KEYCODE_PAGE_UP:
            case KeyEvent.KEYCODE_CHANNEL_UP:
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
            case KeyEvent.KEYCODE_MEDIA_REWIND:
            case KeyEvent.KEYCODE_BUTTON_L1:
                if (down) sendKey(prevKey());
                return true;
        }
        return super.dispatchKeyEvent(e);
    }

    /**
     * ページ送りモード：OK で即ポインターモードへ（直後の2回目の押下は無視）。
     * ポインターモード：OK 1回でクリック（ダブル判定のため少し遅れて実行）、
     *                   2回連続でページ送りモードへ。
     */
    private void onCenterClick() {
        long now = SystemClock.uptimeMillis();
        if (now - lastToggleAt < doubleTapMs()) return;
        if (pointerMode) {
            if (clickPending) {
                cancelPendingClick();
                lastToggleAt = now;
                setPointerMode(false, true);
            } else {
                clickPending = true;
                handler.postDelayed(pendingClick, doubleTapMs());
            }
        } else {
            lastToggleAt = now;
            setPointerMode(true, true);
        }
    }

    private void cancelPendingClick() {
        clickPending = false;
        handler.removeCallbacks(pendingClick);
    }

    /**
     * ライブラリ：2 回押しで終了。
     * 本の閲覧画面など：常にライブラリを開き直す
     *   （履歴に頼らないので、起動直後に本から始まった場合も同じ動作）。
     * ログイン画面など：直前もログイン関連の画面ならそこへ戻る。それ以外は 2 回押しで終了。
     *   未ログインでライブラリを開くとログイン画面に戻されるため、ライブラリを開き直すと
     *   戻るキーでアプリを終了できなくなる（TV アプリの品質基準 TV-DB）。
     */
    private void onBack() {
        cancelJump();
        String url = web.getUrl();
        if (isDemoUrl(url)) {
            // デモ：本 → デモのライブラリ → Amazon のライブラリ
            web.loadUrl(isDemoReaderUrl(url) ? demoUrl() : homeUrl());
            return;
        }
        if (isSignedOutUrl(url)) {
            if (previousIsAuthPage()) {
                web.goBack();
                return;
            }
        } else if (!isLibraryUrl(url)) {
            web.loadUrl(homeUrl());
            setPointerMode(true, true);
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (now - lastBackAt < 2000) {
            finish();
        } else {
            lastBackAt = now;
            showToast(s(R.string.toast_exit));
        }
    }

    /** ログイン関連の画面や、未ログイン時の案内ページなど（ライブラリを開いても戻されてしまう画面）か */
    private static boolean isSignedOutUrl(String url) {
        if (url == null) return true;
        Uri u = Uri.parse(url);
        if (!isReadAmazon(u)) return true;
        String path = lowerPath(u);
        if (path.contains("landing") || path.contains("signin")) return true;
        // 本の URL は https://read.amazon.co.jp/?asin=... の形のこともあるので除く
        return (path.isEmpty() || path.equals("/")) && !isReaderUrl(url);
    }

    /** 履歴の 1 つ前がログイン関連の画面か（2 段階認証の画面からパスワード入力へ戻る場合など） */
    private boolean previousIsAuthPage() {
        WebBackForwardList history = web.copyBackForwardList();
        int prev = history.getCurrentIndex() - 1;
        if (prev < 0) return false;
        Uri u = Uri.parse(history.getItemAtIndex(prev).getUrl());
        return isAllowedHost(u.getHost()) && !isReadAmazon(u);
    }

    /** dir = +1 で進む、-1 で戻る */
    private void jump(int dir) {
        cancelJump();
        int pages = jumpPages();
        jumpKey = dir > 0 ? nextKey() : prevKey();
        pendingJump = pages;
        handler.post(jumpStep);
        showToast(s(dir > 0 ? R.string.toast_jump_forward : R.string.toast_jump_back, pages));
    }

    private void cancelJump() {
        pendingJump = 0;
        handler.removeCallbacks(jumpStep);
    }

    /** WebView に本物のキーイベントとして矢印キーを送る */
    private void sendKey(int keyCode) {
        long t = SystemClock.uptimeMillis();
        web.dispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, keyCode, 0));
        web.dispatchKeyEvent(new KeyEvent(t, t + 20, KeyEvent.ACTION_UP, keyCode, 0));
    }

    // ---- ポインター ----

    private void moveCursor(int code, int repeat) {
        float density = getResources().getDisplayMetrics().density;
        float step = Math.min(6 + repeat * 3, 40) * density * cursorSpeed();
        float dx = 0, dy = 0;
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP: dy = -step; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: dy = step; break;
            case KeyEvent.KEYCODE_DPAD_LEFT: dx = -step; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: dx = step; break;
        }
        if (!cursor.moveBy(dx, dy)) {
            // 画面端に当たったらその方向へマウスホイールでスクロール（押し続けると加速）
            // 端には固定ツールバー等が重なっていて、そこでホイールを回しても本文が動かない。
            // 縦スクロールは画面の縦中央、横スクロールは横中央でホイールを回す。
            float amount = Math.min(1f + repeat * 0.25f, 4f);
            float wx = dx != 0 ? web.getWidth() / 2f : cursor.getCx();
            float wy = dy != 0 ? web.getHeight() / 2f : cursor.getCy();
            wheelAt(wx, wy, Math.signum(dx) * amount, Math.signum(dy) * amount);
        }
        hoverAtCursor();
    }

    /**
     * 指定位置 (x, y) で本物のマウスホイール操作を送る。
     * ページ側が独自のスクロール領域や仮想リストを使っていても、PC のホイールと同じように効く。
     * dx, dy は右・下方向が正。
     */
    private void wheelAt(float x, float y, float dx, float dy) {
        long t = SystemClock.uptimeMillis();
        MotionEvent.PointerProperties pp = new MotionEvent.PointerProperties();
        pp.id = 0;
        pp.toolType = MotionEvent.TOOL_TYPE_MOUSE;
        MotionEvent.PointerCoords pc = new MotionEvent.PointerCoords();
        pc.x = x;
        pc.y = y;
        // Android の VSCROLL は上方向が正なので符号を反転
        pc.setAxisValue(MotionEvent.AXIS_VSCROLL, -dy);
        pc.setAxisValue(MotionEvent.AXIS_HSCROLL, dx);
        MotionEvent ev = MotionEvent.obtain(t, t, MotionEvent.ACTION_SCROLL, 1,
                new MotionEvent.PointerProperties[]{pp}, new MotionEvent.PointerCoords[]{pc},
                0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_MOUSE, 0);
        web.dispatchGenericMotionEvent(ev);
        ev.recycle();
    }

    private void clickAtCursor() {
        // フォーカスはクリック前に（必要なときだけ）当てる。クリック後に当て直すと入力欄から外れる
        if (!web.hasFocus()) web.requestFocus();
        float x = cursor.getCx(), y = cursor.getCy();
        long t = SystemClock.uptimeMillis();
        MotionEvent downEv = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0);
        downEv.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        web.dispatchTouchEvent(downEv);
        downEv.recycle();
        MotionEvent upEv = MotionEvent.obtain(t, t + 50, MotionEvent.ACTION_UP, x, y, 0);
        upEv.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        web.dispatchTouchEvent(upEv);
        upEv.recycle();
        cursor.pulse();
        handler.postDelayed(this::showKeyboardIfEditing, 300);
    }

    /**
     * クリックで入力欄が選ばれていれば画面キーボードを出す。
     * 仮想カーソルのクリックは合成したタッチなので、ページによってはキーボードが自動で出ないため。
     */
    private void showKeyboardIfEditing() {
        web.evaluateJavascript(
                "(function(){var e=document.activeElement;if(!e)return false;"
                        + "if(e.isContentEditable)return true;var t=(e.tagName||'').toLowerCase();"
                        + "if(t==='textarea')return true;if(t!=='input')return false;"
                        + "var ty=(e.type||'text').toLowerCase();"
                        + "return ['text','search','email','password','tel','url','number'].indexOf(ty)>=0;})()",
                result -> {
                    if (!"true".equals(result)) return;
                    InputMethodManager imm = getSystemService(InputMethodManager.class);
                    if (imm != null) imm.showSoftInput(web, 0);
                });
    }

    /** マウスホバーを送り、ホバーで出るツールバー等を表示させる */
    private void hoverAtCursor() {
        long t = SystemClock.uptimeMillis();
        MotionEvent.PointerProperties pp = new MotionEvent.PointerProperties();
        pp.id = 0;
        pp.toolType = MotionEvent.TOOL_TYPE_MOUSE;
        MotionEvent.PointerCoords pc = new MotionEvent.PointerCoords();
        pc.x = cursor.getCx();
        pc.y = cursor.getCy();
        MotionEvent ev = MotionEvent.obtain(t, t, MotionEvent.ACTION_HOVER_MOVE, 1,
                new MotionEvent.PointerProperties[]{pp}, new MotionEvent.PointerCoords[]{pc},
                0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_MOUSE, 0);
        web.dispatchGenericMotionEvent(ev);
        ev.recycle();
    }

    // ---- メニュー ----

    private void showMenu() {
        String[] items = {
                s(pointerMode ? R.string.menu_to_page_mode : R.string.menu_to_pointer_mode),
                s(R.string.menu_library),
                s(R.string.menu_demo),
                s(R.string.menu_reload),
                s(R.string.menu_settings),
                s(R.string.menu_exit),
        };
        new AlertDialog.Builder(this)
                .setTitle(s(R.string.menu_title))
                .setItems(items, (dialog, which) -> {
                    switch (which) {
                        case 0: setPointerMode(!pointerMode, true); break;
                        case 1: web.loadUrl(homeUrl()); break;
                        case 2: web.loadUrl(demoUrl()); break;
                        case 3: web.reload(); break;
                        case 4: showSettings(); break;
                        case 5: finish(); break;
                    }
                })
                .setOnDismissListener(dialog -> web.requestFocus())
                .show();
    }

    private void showSettings() {
        String[] items = {
                s(R.string.setting_speed, formatSpeed(cursorSpeed())),
                s(R.string.setting_jump, s(R.string.unit_pages, jumpPages())),
                s(R.string.setting_direction, s(isRtl() ? R.string.direction_rtl : R.string.direction_ltr)),
                s(R.string.setting_double_tap, s(R.string.unit_ms, (int) doubleTapMs())),
                s(R.string.setting_language, langLabel(language())),
                s(R.string.setting_region, regionLabel(currentRegion())),
        };
        new AlertDialog.Builder(this)
                .setTitle(s(R.string.settings_title))
                .setItems(items, (dialog, which) -> {
                    switch (which) {
                        case 0: {
                            String[] labels = new String[SPEED_CHOICES.length];
                            int checked = 0;
                            for (int i = 0; i < SPEED_CHOICES.length; i++) {
                                labels[i] = formatSpeed(SPEED_CHOICES[i]);
                                if (SPEED_CHOICES[i] == cursorSpeed()) checked = i;
                            }
                            choose(s(R.string.setting_speed_title), labels, checked,
                                    i -> prefs.edit().putFloat(PREF_SPEED, SPEED_CHOICES[i]).apply());
                            break;
                        }
                        case 1: {
                            String[] labels = new String[JUMP_CHOICES.length];
                            int checked = 0;
                            for (int i = 0; i < JUMP_CHOICES.length; i++) {
                                labels[i] = s(R.string.unit_pages, JUMP_CHOICES[i]);
                                if (JUMP_CHOICES[i] == jumpPages()) checked = i;
                            }
                            choose(s(R.string.setting_jump_title), labels, checked,
                                    i -> prefs.edit().putInt(PREF_JUMP, JUMP_CHOICES[i]).apply());
                            break;
                        }
                        case 2:
                            prefs.edit().putBoolean(PREF_RTL, !isRtl()).apply();
                            showSettings();
                            break;
                        case 3: {
                            String[] labels = new String[DOUBLE_TAP_CHOICES.length];
                            int checked = 0;
                            for (int i = 0; i < DOUBLE_TAP_CHOICES.length; i++) {
                                labels[i] = s(R.string.unit_ms, DOUBLE_TAP_CHOICES[i]);
                                if (DOUBLE_TAP_CHOICES[i] == doubleTapMs()) checked = i;
                            }
                            choose(s(R.string.setting_double_tap_title), labels, checked,
                                    i -> prefs.edit().putInt(PREF_DOUBLE_TAP, DOUBLE_TAP_CHOICES[i]).apply());
                            break;
                        }
                        case 4: {
                            String[] labels = new String[LANG_CODES.length];
                            int checked = 0;
                            for (int i = 0; i < LANG_CODES.length; i++) {
                                labels[i] = langLabel(LANG_CODES[i]);
                                if (LANG_CODES[i].equals(language())) checked = i;
                            }
                            choose(s(R.string.setting_language_title), labels, checked, i -> {
                                prefs.edit().putString(PREF_LANG, LANG_CODES[i]).apply();
                                applyLanguage();
                            });
                            break;
                        }
                        case 5: {
                            String[] labels = new String[REGIONS.length];
                            int checked = 0;
                            for (int i = 0; i < REGIONS.length; i++) {
                                labels[i] = regionLabel(REGIONS[i]);
                                if (REGIONS[i][0].equals(regionDomain())) checked = i;
                            }
                            choose(s(R.string.setting_region_title), labels, checked, i -> {
                                if (REGIONS[i][0].equals(regionDomain())) return;
                                prefs.edit().putString(PREF_REGION, REGIONS[i][0])
                                        .putString(PREF_LAST_URL, homeUrlFor(REGIONS[i][0]))
                                        .apply();
                                // 国が変わったら、その国のライブラリを開く（未ログインならログイン画面）
                                web.loadUrl(homeUrl());
                            });
                            break;
                        }
                    }
                })
                .setNegativeButton(s(R.string.button_close), null)
                .setOnDismissListener(dialog -> web.requestFocus())
                .show();
    }

    private interface IntConsumer { void accept(int value); }

    /** 選択肢ダイアログ。選んだら保存して設定画面に戻る */
    private void choose(String title, String[] labels, int checked, IntConsumer onPick) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    onPick.accept(which);
                    dialog.dismiss();
                    showSettings();
                })
                .setNegativeButton(s(R.string.button_back), (dialog, which) -> showSettings())
                .setOnDismissListener(dialog -> web.requestFocus())
                .show();
    }

    private String formatSpeed(float v) {
        String n = v == (int) v ? String.valueOf((int) v) : String.valueOf(v);
        return s(v == 2f ? R.string.unit_speed_default : R.string.unit_speed, n);
    }

    // ---- 言語 ----

    private String language() { return prefs.getString(PREF_LANG, "system"); }

    /** 言語名は、どの言語表示でも見つけられるようその言語自身の表記にする */
    private String langLabel(String code) {
        switch (code) {
            case "ja": return "日本語";
            case "en": return "English";
            default: return s(R.string.lang_system);
        }
    }

    /** 言語設定に合わせた文字列リソースを用意する（WebView は再読み込みしない） */
    private void applyLanguage() {
        String code = language();
        if ("system".equals(code)) {
            lr = getResources();
        } else {
            Configuration c = new Configuration(getResources().getConfiguration());
            c.setLocale(new java.util.Locale(code));
            lr = createConfigurationContext(c).getResources();
        }
    }

    private String s(int id, Object... args) {
        return args.length == 0 ? lr.getString(id) : lr.getString(id, args);
    }

    private void showToast(String msg) {
        showToast(msg, Toast.LENGTH_SHORT);
    }

    private void showLongToast(String msg) {
        showToast(msg, Toast.LENGTH_LONG);
    }

    private void showToast(String msg, int duration) {
        if (toast != null) toast.cancel();
        toast = Toast.makeText(this, msg, duration);
        toast.show();
    }

    // ---- ライフサイクル ----

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        web.saveState(outState);
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
    }

    @Override
    protected void onPause() {
        cancelJump();
        web.onPause();
        CookieManager.getInstance().flush();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        web.destroy();
        super.onDestroy();
    }
}
