#!/bin/sh
# リリース署名鍵を signing/ に作成する（コンテナ内で実行）
#   docker compose run --rm android sh scripts/create-release-key.sh
# パスワードはランダム生成して signing/keystore.properties に保存する。表示はしない。
set -eu
mkdir -p signing
if [ -f signing/release.jks ]; then
  echo "signing/release.jks は既にあります。上書きしません。"
  exit 1
fi
PASS=$(head -c 32 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' | head -c 32)
keytool -genkeypair -noprompt \
  -keystore signing/release.jks -storetype PKCS12 \
  -alias release -keyalg RSA -keysize 4096 -validity 10000 \
  -storepass "$PASS" -keypass "$PASS" \
  -dname "CN=TV Reading Browser" > /dev/null 2>&1
cat > signing/keystore.properties <<EOF
storeFile=signing/release.jks
storePassword=$PASS
keyAlias=release
keyPassword=$PASS
EOF
echo "作成しました: signing/release.jks, signing/keystore.properties"
