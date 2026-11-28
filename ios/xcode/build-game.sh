#!/bin/bash
# Xcode builds the wrapper, provisions it, and signs it. RoboVM supplies the game.
set -euo pipefail
cd "$SRCROOT/.."
case "$PLATFORM_NAME" in
  iphoneos) arch=arm64 ;;
  iphonesimulator) arch=arm64-simulator ;;
  *) echo "error: Unsupported platform: $PLATFORM_NAME" >&2; exit 1 ;;
esac
JAVA_HOME="${JAVA_HOME:-$(/usr/libexec/java_home -v 21)}"
export JAVA_HOME
export PATH="$JAVA_HOME/bin:$PATH"
# RoboVM resolves its own SDKs (including macOS tools), not Xcode's target SDK.
stage="$TARGET_TEMP_DIR/RoboVM"
mkdir -p "$stage"
# Use a fresh install directory so deleted or renamed game assets don't reappear.
rm -rf "$stage/MaxInjury.app" "$stage/MaxInjury.app.dSYM"
env -u SDKROOT ./gradlew :ios:robovmInstall --console=plain \
  "-PxcodeIosBuildDir=$TARGET_TEMP_DIR/gradle-ios" \
  "-Probovm.arch=$arch" "-Probovm.ipaArchs=$arch" \
  -Probovm.iosSkipSigning=true "-Probovm.installDir=$stage/MaxInjury.app"

app="$stage/MaxInjury.app"
out="$TARGET_BUILD_DIR/$WRAPPER_NAME"
mkdir -p "$out" "$DERIVED_FILE_DIR"
# Keep the Xcode-generated signing profile, Info.plist and PkgInfo intact.
/usr/bin/rsync -a --delete --exclude='/Info.plist' --exclude='/PkgInfo' \
  --exclude='/embedded.mobileprovision' --exclude='/_CodeSignature' "$app/" "$out/"
# Use RoboVM's final Info.plist, including actool's icon entries. Let Xcode
# process this file and apply the target's bundle identifier and version overrides.
plist="$DERIVED_FILE_DIR/RoboVM-Info.plist"
cp "$app/Info.plist" "$plist"
/usr/bin/plutil -remove UIDeviceFamily "$plist"  # Xcode sets TARGETED_DEVICE_FAMILY.
/usr/bin/plutil -replace CFBundleIdentifier -string "$PRODUCT_BUNDLE_IDENTIFIER" "$plist"
if [[ -n ${MARKETING_VERSION:-} ]]; then /usr/bin/plutil -replace CFBundleShortVersionString -string "$MARKETING_VERSION" "$plist"; fi
if [[ -n ${CURRENT_PROJECT_VERSION:-} ]]; then /usr/bin/plutil -replace CFBundleVersion -string "$CURRENT_PROJECT_VERSION" "$plist"; fi

# RoboVM installs raw frameworks. Sign nested code before Xcode signs the app.
if [[ ${CODE_SIGNING_ALLOWED:-NO} == YES && -n ${EXPANDED_CODE_SIGN_IDENTITY:-} ]]; then
  for framework in "$out"/Frameworks/*.framework; do
    [[ -d "$framework" ]] || continue
    /usr/bin/codesign --force --sign "$EXPANDED_CODE_SIGN_IDENTITY" --timestamp=none "$framework"
  done
fi
mkdir -p "$DWARF_DSYM_FOLDER_PATH"
/usr/bin/ditto "$stage/MaxInjury.app.dSYM" "$DWARF_DSYM_FOLDER_PATH/$DWARF_DSYM_FILE_NAME"
