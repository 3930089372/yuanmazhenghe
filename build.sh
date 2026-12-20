#!/usr/bin/env bash
# 源码整合工具构建：原生 Kotlin + Compose（Kyant Backdrop 液态玻璃）Gradle 打包签名
# uni-app 工程为旧版（uniapp/），不再参与打包。签名只用 ../geshi-huan/signing/ 固定证书，
# 缺失直接失败，禁止生成新 keystore。
set -e
cd "$(dirname "$0")"
export JAVA_HOME="${JAVA_HOME:-$HOME/toolchain/jdk21}"
export PATH="$JAVA_HOME/bin:$PATH"
export JAVA_TOOL_OPTIONS="-Djava.net.preferIPv4Stack=true ${JAVA_TOOL_OPTIONS:-}"
export GRADLE_OPTS="-XX:MaxMetaspaceSize=512m -Xms256m -Xmx1536m -Dfile.encoding=UTF-8 -Djava.net.preferIPv4Stack=true"
export GRADLE_USER_HOME="${GRADLE_USER_HOME:-$HOME/workspace/.gradle-home}"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/android-sdk}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"

if [ ! -f ../geshi-huan/signing/signing.properties ] || [ ! -f ../geshi-huan/signing/geshi-signing.keystore ]; then
    echo "ERROR: 固定签名文件缺失，拒绝构建（禁止临时生成签名）" >&2
    exit 1
fi

echo "== Gradle 打包（原生 Kotlin） =="
if [ -x "$HOME/toolchain/gradle-8.14/bin/gradle" ]; then
    GRADLE="$HOME/toolchain/gradle-8.14/bin/gradle"
else
    GRADLE="./android/gradlew"
fi
(cd android && "$GRADLE" :app:assembleRelease --no-daemon --console=plain "$@")
cp android/app/build/outputs/apk/release/app-release.apk YuanMaZhengHe.apk
BT="$ANDROID_HOME/build-tools/36.0.0"
"$BT/apksigner" verify --verbose --print-certs YuanMaZhengHe.apk
"$BT/aapt" dump badging YuanMaZhengHe.apk | head -5
ls -lh YuanMaZhengHe.apk
echo "BUILD OK: $(pwd)/YuanMaZhengHe.apk"
