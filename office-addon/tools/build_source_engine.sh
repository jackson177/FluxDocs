#!/usr/bin/env bash
# Build unbranded, locally compiled Android engine from immutable upstream source.
# Intended for a clean Linux build runner; no signing credentials are needed.
set -euo pipefail
ABI="${1:-arm64-v8a}"
WORK="$(realpath "${2:?Specify a dedicated build directory}")"
REV=83914ad49fd69f354adfcf0e218f4043d199a7bd
TRANS=9e1674de372f98b545637c1deb9445cc1f1de8a9
SDK="${ANDROID_HOME:?Set ANDROID_HOME}"
NDK="$SDK/ndk/29.0.14206865"
case "$ABI" in
 arm64-v8a) distro=CPAndroidAarch64;;
 x86_64) distro=CPAndroidX86_64;;
 *) echo 'Unsupported ABI'; exit 2;;
esac
test -d "$NDK"
mkdir -p "$WORK"
SRC="$WORK/source"
if [[ ! -d "$SRC/.git" ]]; then
  git init -q "$SRC"
  git -C "$SRC" remote add origin https://github.com/CollaboraOnline/online.mirror.git
  git -C "$SRC" fetch --depth=1 origin "$REV"
  git -C "$SRC" checkout --detach FETCH_HEAD
fi
test "$(git -C "$SRC" rev-parse HEAD)" = "$REV"
# English and Arabic are the application's default supported locales.
if [[ ! -d "$SRC/engine/translations/.git" ]]; then
  git init -q "$SRC/engine/translations"
  git -C "$SRC/engine/translations" remote add origin https://gerrit.collaboraoffice.com/translations
  git -C "$SRC/engine/translations" fetch --depth=1 origin "$TRANS"
  git -C "$SRC/engine/translations" checkout --detach FETCH_HEAD
fi
test "$(git -C "$SRC/engine/translations" rev-parse HEAD)" = "$TRANS"
export CCACHE_DIR="${CCACHE_DIR:-$WORK/ccache}"
export CCACHE_MAXSIZE=5G
export JAVA_HOME="${JAVA_HOME:?Set JAVA_HOME}"
export PATH="$JAVA_HOME/bin:$PATH"
JOBS="${SOURCE_BUILD_JOBS:-4}"
mkdir -p "$WORK/tarballs"
cd "$SRC/engine"
cat > autogen.input <<EOF
--with-android-ndk=$NDK
--with-android-sdk=$SDK
--with-distro=$distro
--with-android-package-name=com.flux.docs.office
--with-vendor=Flux Docs
--with-lang=en-US ar
--with-external-tar=$WORK/tarballs
--with-parallelism=$JOBS
--disable-dbgutil
--disable-debug
EOF
./autogen.sh
# The pinned upstream cross-toolset omits pocheck from its default target
# list, but the localized host build invokes this executable. Build it
# explicitly on the build machine; do not skip translation validation.
make -j"$JOBS" cross-toolset
make -j"$JOBS" -rs gb_Side=build -f Makefile.gbuild Executable_pocheck
test -x "$SRC/engine/workdir_for_build/LinkTarget/Executable/pocheck"
make -j"$JOBS"
cd "$SRC"
./autogen.sh
./configure --enable-androidapp --disable-branding --with-app-name="Flux Docs Office" \
  --with-app-package-name=com.flux.docs.office --with-vendor="Flux Docs" \
  --with-info-url=https://github.com/jackson177/FluxDocs --with-android-abi="$ABI"
make -j"$JOBS"
# Generate the library AAR (avoid official standalone app/launcher resources).
cd "$SRC/android"
# Only the intermediate upstream library needs building. The currently
# available SDK platform is API 36; Flux itself targets API 35. The pinned
# Java source already compiles against API 35 in the Flux integration.
# Record this build-only Android SDK change in provenance.
for module in app lib; do
  sed -i -e 's/release(37)/release(36)/g' -e 's/targetSdk 37/targetSdk 36/g' "$module/build.gradle"
done
./gradlew --no-daemon :lib:assembleRelease
AAR="$(find "$SRC/android" -path '*/outputs/aar/lib-release.aar' -print -quit)"
test -n "$AAR" && test -s "$AAR"
cp "$AAR" "$WORK/engine-$ABI.aar"
cd "$WORK"
# Record the exact source and build inputs, not signing credentials.
{
  echo "$REV"
  echo "$ABI"
  sha256sum "engine-$ABI.aar" | cut -d' ' -f1
  echo "Translations: $TRANS"
  echo "Native source: https://github.com/CollaboraOnline/online.mirror/tree/$REV"
  echo "Translations source: https://gerrit.collaboraoffice.com/translations/+/$TRANS"
  echo "Source distribution recipe: office-addon/tools/build_source_engine.sh"
  echo "Build-only workaround: explicitly build upstream pocheck for the host before compiling localized Android engine; validation remains enabled."
  echo "Intermediate upstream library Gradle compile/target SDK set to 36; Flux compiles upstream Java at 35."
  cat "$SRC/engine/autogen.input"
  echo "Mobile configure: --enable-androidapp --disable-branding --with-app-name='Flux Docs Office' --with-app-package-name=com.flux.docs.office --with-vendor='Flux Docs' --with-info-url=https://github.com/jackson177/FluxDocs --with-android-abi=$ABI"
} > "engine-$ABI.provenance.txt"
cp "$SRC/engine/download.lst" "$WORK/engine-download.lst"
cp "$SRC/COPYING" "$WORK/upstream-COPYING"
# The download cache contains directories (cargo, tmp) as well as files.
# Hash only regular immutable inputs and retain relative, sorted paths.
(cd "$WORK/tarballs" && find . -type f ! -path "./tmp/*" -print0 | sort -z | xargs -0 -r sha256sum) > "$WORK/dependency-sha256.txt"
test -s "$WORK/dependency-sha256.txt"
