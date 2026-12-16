#!/usr/bin/env bash
set -euo pipefail

# ==============================================================================
# Automated Deployment Script for Campus Network (Universal APK: arm64 + armv7)
# Targets:
#   distribution : Firebase App Distribution (resumable upload, recommended)
#   release-gh   : GitHub Release + 3s Firebase Hosting landing page redirect
#   hosting      : Firebase Hosting (local campus.bin OR --url <direct_url> redirect)
#   adb          : Install universal APK over USB ADB
#   all          : App Distribution + Hosting
# ==============================================================================

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$PROJECT_DIR"

TARGET="hosting"
TARGET_SET=false
CUSTOM_NOTES=""
SKIP_BUILD=false
VERBOSE=false
EXTERNAL_URL=""
GH_TAG="latest-apk"

print_usage() {
    cat <<EOF
Usage: $0 [hosting|distribution|release|debug|release-gh|adb|all] [options] ["custom release notes"]

Options:
  --skip-build          Reuse already-built app-release.apk without running Gradle
  --url <https://...>   Redirect /campus.apk on Firebase Hosting to an external APK URL (3s deploy)
  --tag <tag>           GitHub Release tag for release-gh target (default: latest-apk)
  --verbose             Pass --debug to Firebase CLI deploy
EOF
}

while [[ $# -gt 0 ]]; do
    case "$1" in
        --skip-build)
            SKIP_BUILD=true
            shift
            ;;
        --verbose)
            VERBOSE=true
            shift
            ;;
        --url)
            if [[ $# -lt 2 ]]; then
                echo "❌ --url requires a direct download URL."
                exit 1
            fi
            EXTERNAL_URL="$2"
            shift 2
            ;;
        --url=*)
            EXTERNAL_URL="${1#*=}"
            shift
            ;;
        --tag)
            if [[ $# -lt 2 ]]; then
                echo "❌ --tag requires a release tag name."
                exit 1
            fi
            GH_TAG="$2"
            shift 2
            ;;
        --tag=*)
            GH_TAG="${1#*=}"
            shift
            ;;
        -h|--help)
            print_usage
            exit 0
            ;;
        *)
            if [[ "$TARGET_SET" == false ]]; then
                TARGET="$1"
                TARGET_SET=true
            elif [[ -z "$CUSTOM_NOTES" ]]; then
                CUSTOM_NOTES="$1"
            else
                echo "❌ Unexpected argument: $1"
                print_usage
                exit 1
            fi
            shift
            ;;
    esac
done

TARGET_LOWER="$(echo "$TARGET" | tr '[:upper:]' '[:lower:]')"

human_mb() {
    local bytes
    bytes=$(stat -c%s "$1")
    awk -v b="$bytes" 'BEGIN { printf "%.1f MB", b / 1048576 }'
}

build_universal_if_needed() {
    local task="${1:-:app:assembleRelease}"
    if [[ "$SKIP_BUILD" == false ]]; then
        echo "📦 Building Universal APK ($task via warm Gradle daemon)..."
        ./gradlew "$task"
    else
        echo "⏭️  Skipping Gradle build (--skip-build)..."
    fi
}

resolve_universal_apk() {
    local variant="${1:-release}" # release | debug
    local dir="$PROJECT_DIR/app/build/outputs/apk/$variant"
    local signed="$dir/app-${variant}.apk"
    local unsigned="$dir/app-${variant}-unsigned.apk"
    if [[ -f "$signed" ]]; then
        echo "$signed"
    elif [[ -f "$unsigned" ]]; then
        echo "$unsigned"
    else
        echo ""
    fi
}

stage_apk() {
    local src="$1"
    local dest="$2"
    if [[ "$src" == *"-unsigned.apk" ]]; then
        local apksigner="/home/lincoln/Android/Sdk/build-tools/35.0.0/apksigner"
        "$apksigner" sign --ks "$PROJECT_DIR/app/release-key.jks" \
            --ks-pass pass:campusnetwork \
            --ks-key-alias campus \
            --key-pass pass:campusnetwork \
            --out "$dest" \
            "$src"
    else
        cp "$src" "$dest"
    fi
}

configure_firebase_json_redirect() {
    local redirect_url="$1"
    REDIRECT_URL="$redirect_url" python3 - <<'PY'
import json, os
path = "firebase.json"
url = os.environ["REDIRECT_URL"]
with open(path, "r", encoding="utf-8") as f:
    cfg = json.load(f)
hosting = cfg.setdefault("hosting", {})
hosting.pop("rewrites", None)
hosting["redirects"] = [
    {"source": "/download", "destination": url, "type": 302}
]
with open(path, "w", encoding="utf-8") as f:
    json.dump(cfg, f, indent=2)
    f.write("\n")
PY
}

configure_firebase_json_local() {
    python3 - <<'PY'
import json
path = "firebase.json"
with open(path, "r", encoding="utf-8") as f:
    cfg = json.load(f)
hosting = cfg.setdefault("hosting", {})
hosting.pop("redirects", None)
hosting["rewrites"] = [
    {"source": "/campus.apk", "destination": "/campus.bin"}
]
with open(path, "w", encoding="utf-8") as f:
    json.dump(cfg, f, indent=2)
    f.write("\n")
PY
}

write_version_manifest() {
    local apk_path="$1"
    local apk_url="$2"
    mkdir -p "$PROJECT_DIR/public"
    local sha=""
    local size_bytes=""
    if [[ -n "$apk_path" && -f "$apk_path" ]]; then
        sha="$(sha256sum "$apk_path" | awk '{print $1}')"
        size_bytes="$(stat -c%s "$apk_path")"
    fi
    APK_URL="$apk_url" APK_SHA="$sha" APK_SIZE="$size_bytes" python3 - <<'PY'
import json, os, re

gradle_path = "app/build.gradle.kts"
with open(gradle_path, "r", encoding="utf-8") as f:
    src = f.read()

vc_match = re.search(r"versionCode\s*=\s*(\d+)", src)
vn_match = re.search(r'versionName\s*=\s*"([^"]+)"', src)
version_code = int(vc_match.group(1)) if vc_match else 1
version_name = vn_match.group(1) if vn_match else "1.0.0"

manifest = {
    "versionCode": version_code,
    "versionName": version_name,
    "minSupportedVersionCode": version_code,
    "forceUpdate": True,
    "apkUrl": os.environ["APK_URL"],
    "sha256": os.environ.get("APK_SHA", ""),
}
size_raw = os.environ.get("APK_SIZE", "").strip()
if size_raw.isdigit() and int(size_raw) > 0:
    manifest["sizeBytes"] = int(size_raw)
with open("public/version.json", "w", encoding="utf-8") as f:
    json.dump(manifest, f, indent=2)
    f.write("\n")
print(f"📝 Updated public/version.json -> versionCode={version_code}, versionName={version_name}")
PY
}

run_firebase_hosting_deploy() {
    if [[ "$VERBOSE" == true ]]; then
        firebase deploy --only hosting --debug
    else
        firebase deploy --only hosting
    fi
    echo ""
    echo "======================================================================"
    echo "🎉 Live Deployment URLs:"
    echo "👉 Landing Page + QR Code : https://modified-silo-476908-b3.web.app"
    echo "👉 Short Download URL      : https://modified-silo-476908-b3.web.app/download"
    echo "======================================================================"
}

echo "======================================================================"
echo "🚀 Campus Network: Deploying target '$TARGET_LOWER' (skip_build=$SKIP_BUILD)..."
echo "======================================================================"

deploy_hosting() {
    mkdir -p "$PROJECT_DIR/public"

    if [[ -n "$EXTERNAL_URL" ]]; then
        echo "🔗 Configuring /download -> 302 redirect to external host:"
        echo "   $EXTERNAL_URL"
        rm -f "$PROJECT_DIR/public"/campus*.bin
        configure_firebase_json_redirect "$EXTERNAL_URL"
        write_version_manifest "" "$EXTERNAL_URL"
        echo "🌐 Deploying landing page & version.json (5.7 KB) to Firebase Hosting..."
        run_firebase_hosting_deploy
        return
    fi

    build_universal_if_needed ":app:assembleRelease"
    local apk_path
    apk_path="$(resolve_universal_apk release)"
    if [[ -z "$apk_path" ]]; then
        echo "❌ Universal release APK not found in app/build/outputs/apk/release/."
        exit 1
    fi

    rm -f "$PROJECT_DIR/public"/campus*.bin
    stage_apk "$apk_path" "$PROJECT_DIR/public/campus.bin"
    configure_firebase_json_local
    write_version_manifest "$PROJECT_DIR/public/campus.bin" "https://modified-silo-476908-b3.web.app/campus.apk"

    echo "🔐 Staged universal APK: public/campus.bin ($(human_mb "$PROJECT_DIR/public/campus.bin")) <- $(basename "$apk_path")"
    echo "ℹ️  Note: Firebase Hosting counts FILES ([0/1] (0%)), not bytes; a large binary stays at 0% until finished."
    echo "ℹ️  For fast resumable uploads instead, run './deploy-apk.sh distribution' or './deploy-apk.sh release-gh'."
    run_firebase_hosting_deploy
}

deploy_github_release() {
    if ! gh auth status >/dev/null 2>&1; then
        echo "❌ GitHub CLI is not authenticated. Run 'gh auth login' first, or use './deploy-apk.sh distribution'."
        exit 1
    fi

    build_universal_if_needed ":app:assembleRelease"
    local apk_path
    apk_path="$(resolve_universal_apk release)"
    if [[ -z "$apk_path" ]]; then
        echo "❌ Universal release APK not found in app/build/outputs/apk/release/."
        exit 1
    fi

    local repo_slug
    repo_slug="$(gh repo view --json nameWithOwner -q .nameWithOwner)"
    local tmp_dir
    tmp_dir="$(mktemp -d)"
    trap 'rm -rf "$tmp_dir"' RETURN
    local staged_asset="$tmp_dir/campus.apk"
    stage_apk "$apk_path" "$staged_asset"

    echo "📤 Uploading universal campus.apk ($(human_mb "$staged_asset")) to GitHub Release '$GH_TAG' ($repo_slug)..."
    if gh release view "$GH_TAG" >/dev/null 2>&1; then
        gh release upload "$GH_TAG" "$staged_asset" --clobber
    else
        local notes="${CUSTOM_NOTES:-Patriarch Campus Network Universal Release APK (arm64-v8a + armeabi-v7a)}"
        gh release create "$GH_TAG" "$staged_asset" --title "Patriarch APK ($GH_TAG)" --notes "$notes"
    fi

    local asset_url="https://github.com/${repo_slug}/releases/download/${GH_TAG}/campus.apk"
    mkdir -p "$PROJECT_DIR/public"
    rm -f "$PROJECT_DIR/public"/campus*.bin
    configure_firebase_json_redirect "$asset_url"
    write_version_manifest "$staged_asset" "$asset_url"

    echo "🌐 Deploying landing page redirect & version.json to Firebase Hosting..."
    run_firebase_hosting_deploy
    echo "👉 Direct GitHub Release APK: $asset_url"
}

deploy_app_distribution() {
    local variant="${1:-release}"
    local build_task upload_task
    case "$variant" in
        release)
            build_task="assembleRelease"
            upload_task="appDistributionUploadRelease"
            ;;
        debug)
            build_task="assembleDebug"
            upload_task="appDistributionUploadDebug"
            ;;
        *)
            echo "❌ Unknown variant: $variant. Use 'release' or 'debug'."
            exit 1
            ;;
    esac

    # Ensure release-notes.txt exists
    local release_notes_file="$PROJECT_DIR/release-notes.txt"
    if [[ -n "$CUSTOM_NOTES" ]]; then
        echo "📝 Updating release-notes.txt with custom notes..."
        echo "$CUSTOM_NOTES" > "$release_notes_file"
    elif [[ ! -f "$release_notes_file" ]]; then
        echo "📝 Generating default release-notes.txt..."
        cat <<EOF > "$release_notes_file"
- Campus Network v1.0.0 ($variant Universal build: arm64-v8a + armeabi-v7a)
- Build timestamp: $(date -u +"%Y-%m-%d %H:%M:%S UTC")
- Automated upload via Firebase App Distribution
EOF
    fi

    if [[ -n "${GOOGLE_APPLICATION_CREDENTIALS:-}" ]]; then
        echo "🔑 Using Service Account: $GOOGLE_APPLICATION_CREDENTIALS"
    elif [[ -n "${FIREBASE_TOKEN:-}" ]]; then
        echo "🔑 Using CI Token: FIREBASE_TOKEN"
    else
        echo "ℹ️  Using Firebase CLI session credentials."
    fi

    if [[ "$SKIP_BUILD" == true ]]; then
        echo "⏭️  Uploading prebuilt Universal $variant APK via $upload_task (--skip-build)..."
        ./gradlew ":app:$upload_task" -x ":app:$build_task"
    else
        echo "📦 Running: ./gradlew :app:$build_task :app:$upload_task"
        ./gradlew ":app:$build_task" ":app:$upload_task"
    fi

    echo "✅ App Distribution upload finished successfully!"
}

deploy_adb() {
    build_universal_if_needed ":app:assembleRelease"
    local apk_path
    apk_path="$(resolve_universal_apk release)"
    if [[ -z "$apk_path" ]]; then
        echo "❌ Universal release APK not found in app/build/outputs/apk/release/."
        exit 1
    fi

    echo "📲 Installing Universal APK $apk_path ($(human_mb "$apk_path")) over ADB..."
    adb install -r "$apk_path"
}

case "$TARGET_LOWER" in
    hosting)
        deploy_hosting
        ;;
    release-gh|github)
        deploy_github_release
        ;;
    distribution|appdist|release)
        deploy_app_distribution "release"
        ;;
    debug)
        deploy_app_distribution "debug"
        ;;
    adb)
        deploy_adb
        ;;
    all)
        deploy_app_distribution "release"
        deploy_hosting
        ;;
    *)
        print_usage
        exit 1
        ;;
esac
