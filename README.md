# TV Reading Browser

Chromecast with Google TV 向けの読書専用ブラウザ。Kindle Cloud Reader をリモコンで全画面表示・ページ送りできます。

Chromecast with Google TV / Google TV Streamer で、Amazon の Web 版電子書籍リーダー
（Kindle Cloud Reader, https://read.amazon.co.jp ）を全画面表示し、付属リモコンで読むための最小ブラウザアプリです。

## スクリーンショット

アプリ内蔵のデモ（ログイン不要）の画面です。

| ライブラリ（ポインターモード） | 本（ページ送りモード） |
|---|---|
| ![ライブラリ](docs/screenshots/tv-1-library-ja.png) | ![本](docs/screenshots/tv-2-book-ja.png) |

画像は `scripts/screenshots.py` でデモから生成しています（Google Play の掲載用と共通）。

## Kindle への感謝

Kindle は、読書のあり方を変えた素晴らしいサービスです。
何千冊もの本をいつでも手元に持ち歩け、スマートフォン・タブレット・専用端末・ブラウザのどこで開いても、
読みかけのページからすぐに続きを読めます。ハイライトやメモも端末をまたいで同期され、
読みたいと思った瞬間にその場で一冊を手に入れられる手軽さは、紙の本にはない大きな魅力です。

特に Kindle Cloud Reader は、アプリのインストールなしにブラウザだけで蔵書を読める、とても懐の深い仕組みです。
このアプリは、その Kindle Cloud Reader の完成度の高さがあってこそ成り立っています。
本アプリはただ「リビングの大画面とリモコンでも Kindle を楽しみたい」という一ファンの思いから生まれました。
Kindle という素晴らしい読書体験を届けてくれている Amazon に、心から敬意と感謝を表します。

> **免責事項**
> 本アプリは Amazon.com, Inc. およびその関連会社とは一切関係のない非公式アプリです。
> Amazon、Kindle は Amazon.com, Inc. またはその関連会社の商標です。
> 本アプリは Amazon の Web サービスを WebView で表示するだけで、DRM の回避等は行いません。
> Amazon の利用規約を確認のうえ、自己責任で利用してください。

## リモコン操作

| ボタン | ページ送りモード | ポインターモード |
|---|---|---|
| ← / → | ページ送り | カーソル移動 |
| ↑ / ↓ | 指定ページ数ジャンプ（↑ 進む / ↓ 戻る） | カーソル移動（画面端でスクロール） |
| OK | ポインターモードへ | クリック（2回押し判定のため少し遅れて実行） |
| OK 2回 | （ポインターモードへ） | ページ送りモードへ |
| OK 長押し | メニュー | メニュー |
| 戻る | ライブラリへ | ライブラリ以外ではライブラリへ、ライブラリでは2回で終了 |

- 本を開くと自動でページ送りモード、ライブラリ等では自動でポインターモードになります。
  OK（2回押し）やメニューで手動でも切り替えられます。
- ←→ は Web リーダーの矢印キー操作をそのまま送るので、画面上の方向どおりにめくれます。
- ↑↓ ジャンプの「進む」の向きは設定の「本の向き」で切り替えます（既定は右開き＝日本語の縦書き・マンガ）。
- 目次や「ページへ移動」、下部スライダーでの大きなジャンプは、ポインターモードでリーダー側のメニューを操作します。
- メニュー：モード切替 / ライブラリ / デモ / 再読み込み / 設定 / 終了
- デモ：アプリ内蔵のサンプル（ライブラリと本）で、Amazon にログインせずにリモコン操作を試せます。
  戻るキーで本 → デモのライブラリ → Amazon のライブラリの順に戻ります。
- 設定：カーソル移動速度（1〜4 倍、標準 2 倍） / ジャンプ量（5・10・20・50） / 本の向き / OK 2回押しの判定時間 / 言語（システム・日本語・English） /
  Amazon の国（日本・米国・英国・ドイツ・フランス・スペイン・イタリア・カナダ・オーストラリア・インド・ブラジル・メキシコ。既定は日本）
- 最後に開いていた本は次回起動時にそのまま開きます。画面はスリープしません。

## セキュリティ上の仕様

- アドレスバーが無いため、フィッシング対策として https の Amazon ドメイン（設定で選べる各国の amazon.* と amazon.jp）以外には移動しません。
- 移動できるのは Kindle Cloud Reader（`read.amazon.*`）とログイン関連のページ（`/ap/`・`/ax/` など）だけです。
  ストアや商品ページには移動しないため、アプリ内で本などを購入することはできません。
  デモのページはアプリ内のファイルを `https://appassets.androidplatform.net/demo/` として表示するもので、ネットワークには接続しません。
- ログイン Cookie を含むアプリデータは、Android のバックアップ・端末間移行の対象外です。
- 配布用 APK はリリース署名・デバッグ不可でビルドします。

## ビルド（Docker）

```powershell
docker compose build
```

初回のみ、リリース署名鍵を作成します（`signing/` に保存。git には含めません）。

```powershell
docker compose run --rm android sh scripts/create-release-key.sh
```

```powershell
docker compose run --rm android
```

成果物:

- `app/build/outputs/apk/release/app.apk`（直接インストール用）
- `app/build/outputs/bundle/release/app-release.aab`（Google Play へのアップロード用）

（署名鍵が無い場合は未署名になり、そのままではインストール・アップロードできません）

- Docker イメージのビルド時に Android SDK のライセンスに同意します。ビルド済みイメージは Android SDK を含むため再配布しないでください。
- 署名鍵（`signing/`）を紛失すると、同じアプリとして上書き更新できなくなります。バックアップしておいてください。

## リリース（GitHub Actions）

配布する APK は、GitHub Actions がこのリポジトリのコードからビルドしたものだけを使います
（[.github/workflows/release.yml](.github/workflows/release.yml)）。
`v*` 形式のタグを push すると、ローカルと同じ Dockerfile の環境でビルド・署名し、
ビルド来歴の証明（artifact attestation）を付けて GitHub Release に公開します。

- `app.apk`：テレビへ直接インストールする用
- `app.aab`：Google Play Console にアップロードする用（Release からダウンロードして手動でアップロード）
- `SHA256SUMS`：上記のハッシュ値

### APK・AAB の検証（利用者向け）

ダウンロードしたファイルが、このリポジトリのワークフローでどのコミットからビルドされたかを確認できます。

```powershell
gh attestation verify app.apk --repo mtakemi/TVReadingBrowser
```

```powershell
gh attestation verify app.aab --repo mtakemi/TVReadingBrowser
```

Google Play から配信されるアプリは Google が署名し直し、端末ごとに分割して配信するため、
`app.apk` とはファイル単位で一致しません。


## テレビへのインストール

### A. Downloader アプリ経由（有線 LAN の機種など ADB が使えない場合）

1. テレビの Play ストアで「Downloader」をインストールし、設定 → アプリ → セキュリティと制限 → 提供元不明のアプリ で許可する
2. PC で APK を LAN に一時公開する

   ```powershell
   docker run -d --name apk-server -p 0.0.0.0:8000:8000 -v "${PWD}\app\build\outputs\apk\release:/srv:ro" -w /srv python:3.12-alpine python -m http.server 8000
   ```

3. Downloader で `http://<PC の IP>:8000/app.apk` を開いてインストール
4. 終わったらサーバーを止め、Downloader の「提供元不明のアプリ」許可も取り消す

   ```powershell
   docker rm -f apk-server
   ```

### B. ADB 経由

1. 設定 → システム → デバイス情報 → 「Android TV OS ビルド」を 7 回押して開発者向けオプションを有効化
2. 開発者向けオプション → 「USB デバッグ」（または Wi-Fi 接続時の「ワイヤレス デバッグ」）を ON
3. PC から接続してインストール（`192.168.x.x` はテレビの IP）

   ```powershell
   docker compose run --rm android sh -c "adb connect 192.168.x.x:5555 && adb install -r app/build/outputs/apk/release/app.apk"
   ```

4. インストール後は「USB デバッグ」を OFF に戻すことを推奨します

## 初回ログイン

起動すると Amazon のログイン画面が出ます。ポインターモードで入力欄をクリックすると画面キーボードが出ます。
スマホの Google TV アプリのリモコン機能を使うと、スマホのキーボードやパスワードマネージャーから入力できます。
ログイン状態はアプリ内に保存されます。

## 動作確認済みの環境

- 端末：Chromecast with Google TV（付属リモコン）
- サービス：日本の Amazon（amazon.co.jp）の Kindle Cloud Reader（https://read.amazon.co.jp）のみ

設定で選べるその他の国（米国・英国など）の Amazon は、ライブラリの URL が日本と同じ形式
（`https://read.<国のドメイン>/kindle-library`）であるという想定で対応しており、動作は未確認です。

## パスキーでのログインについて

このアプリではパスキーでのログインはできません。パスワード（必要に応じて 2 段階認証のコード）でログインしてください。

本アプリは Android の WebView でページを表示しています。WebView でパスキーを使うには、次のいずれかが必要です。

- **アプリ用の方式**：アプリとログイン先のドメインを Digital Asset Links で関連付けること。
  ログイン先（Amazon）のドメイン側に設定ファイルを置く必要があり、非公式アプリでは満たせません。
- **ブラウザ用の方式**：アプリが信頼できるブラウザとして Android の認証情報管理（Credential Manager）に認められていること。
  主要ブラウザ向けの仕組みで、個人のアプリが認められることは現実的ではありません。

また、Google TV 端末には指紋認証や画面ロックがないことが多く、端末にパスキーを保存して使う前提も弱いです。
外部ブラウザでログインしたセッションを受け取る方法も、Android ではアプリ間で Cookie を共有できないため使えません。

そのため、将来的にAmazon がパスワードでのログインを廃止した場合や、パスワードを無効にしたアカウントでは、本アプリでログインできなくなります。

## 注意

- Amazon 側の仕様変更（URL やキー操作）で動かなくなる可能性があります。
- Web リーダーで読めない本（一部の雑誌・PDF 等）はこのアプリでも読めません。

## 更新履歴

### 0.0.6（2026-12-09）

- 入力欄をクリックしても画面キーボードが出ない問題を修正
  （ライブラリの検索欄などで、フォーカスがページ先頭の「コンテンツにスキップ」リンクに移ってしまっていた）

### 0.0.5（2026-12-04）

- ログイン不要のデモを追加（OK 長押しのメニュー →「デモ」）。サンプルのライブラリと本でリモコン操作を試せます
- Amazon のログイン画面で、デモがあることを一度だけ案内
- 移動できるページを Kindle Cloud Reader とログイン関連のページに限定（ストアや商品ページには移動しません）
- 0.0.2〜0.0.4 は Google Play のテスト用ビルドで、変更内容はこの版に含まれます

### 0.0.1（2026-12-03）

- 最初のリリース
- Kindle Cloud Reader の全画面表示、ページ送りモード／ポインターモード、本とライブラリでのモード自動切り替え
- ↑↓ でのジャンプ、OK 2回押しでのモード切り替え、OK 長押しのメニュー
- 設定：カーソル速度、ジャンプ量、本の向き、OK 2回押しの判定時間、言語、Amazon の国

## プライバシーポリシー

[PRIVACY.md](PRIVACY.md)

## ライセンス

[MIT License](LICENSE)
