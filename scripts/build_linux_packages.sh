#!/usr/bin/env bash
# Packs the patched release app directory as .deb and .rpm with nfpm.
# Usage: build_linux_packages.sh APP_DIR VERSION OUTPUT_DIR
# APP_DIR is the AppImage's AppDir (desktopApp/build/appimage/PeekMusic.AppDir) after createAppImageLocal.

set -euo pipefail

[[ "$#" == 3 ]] || { echo "Usage: $0 APP_DIR VERSION OUTPUT_DIR" >&2; exit 1; }
root_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
app_dir="$(cd "$1" && pwd)"
version="$2"
output_dir="$3"
test -x "$app_dir/bin/PeekMusic" || { echo "Missing launcher in $app_dir/bin" >&2; exit 1; }
test -d "$app_dir/lib" || { echo "Missing lib directory in $app_dir" >&2; exit 1; }

nfpm_version="2.49.0"
case "$(uname -m)" in
    x86_64|amd64)
        nfpm_asset="nfpm_${nfpm_version}_Linux_x86_64.tar.gz"
        nfpm_sha256="2afaa5ffb5e3493402e31e7c67a5a1fb42133e3f66fc315ca0051934125561c7"
        deb_arch="amd64"
        rpm_arch="x86_64"
        ;;
    aarch64|arm64)
        nfpm_asset="nfpm_${nfpm_version}_Linux_arm64.tar.gz"
        nfpm_sha256="d4eee71839e92c68cbd3b101640bad32d2856fc551acae0635be9118e48c9d9c"
        deb_arch="arm64"
        rpm_arch="aarch64"
        ;;
    *)
        echo "Unsupported Linux architecture: $(uname -m)" >&2
        exit 1
        ;;
esac

tools_dir="$root_dir/tools/nfpm-$nfpm_version"
nfpm="$tools_dir/nfpm"
if [[ ! -x "$nfpm" ]]; then
    mkdir -p "$tools_dir"
    archive="$tools_dir/$nfpm_asset"
    curl --fail --location --silent --show-error \
        "https://github.com/goreleaser/nfpm/releases/download/v$nfpm_version/$nfpm_asset" \
        --output "$archive"
    printf '%s  %s\n' "$nfpm_sha256" "$archive" | sha256sum --check --status
    tar -xzf "$archive" -C "$tools_dir" nfpm
    rm -f "$archive"
fi

mkdir -p "$output_dir"
cd "$root_dir"
# nfpm does not expand variables in content paths, so the app directory is staged at a fixed path.
staging="$root_dir/build/linux-package-app"
rm -rf "$staging"
mkdir -p "$staging"
cp -a --reflink=auto "$app_dir/bin" "$app_dir/lib" "$staging/"
export PEEK_VERSION="$version"
NFPM_ARCH="$deb_arch" "$nfpm" package --config packaging/linux/nfpm.yaml --packager deb \
    --target "$output_dir/peekmusic_${version}_${deb_arch}.deb"
NFPM_ARCH="$rpm_arch" "$nfpm" package --config packaging/linux/nfpm.yaml --packager rpm \
    --target "$output_dir/peekmusic-${version}-1.${rpm_arch}.rpm"
