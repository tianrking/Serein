#!/usr/bin/env bash
# Serein Pure-Go L5 Engine Cross-Compiler (ZERO NDK required!)
#
# Go 1.26's internal linker emits 64 KB (2**16) ELF PT_LOAD alignment on arm64
# Linux/Android binaries, exceeding Google Play's 16 KB (2**14) page-size mandate.
# This lets any contributor build real L5 protocol engines in seconds on macOS/Linux.
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT_BASE="${OUT_BASE:-${REPO_ROOT}/android/app/src/main/jniLibs}"
BUILD_CACHE="${BUILD_CACHE:-${TMPDIR:-/tmp}/serein-engine-build}"
ABIS=("arm64-v8a")

TARGET="${1:-anytls}"

mkdir -p "$BUILD_CACHE"

build_go_static() {
  local name="$1"
  local repo_url="$2"
  local git_ref="$3"
  local cmd_pkg="$4"
  local tags="${5:-}"

  local src_dir="${BUILD_CACHE}/${name}-${git_ref}"
  if [[ ! -d "$src_dir/.git" ]]; then
    echo "==> Cloning ${name} (${git_ref})..."
    rm -rf "$src_dir"
    git clone --depth 1 --branch "$git_ref" "$repo_url" "$src_dir"
  fi

  for abi in "${ABIS[@]}"; do
    local goarch=""
    case "$abi" in
      arm64-v8a)   goarch="arm64" ;;
      armeabi-v7a) goarch="arm" ;;
      x86_64)      goarch="amd64" ;;
      *) echo "Unsupported ABI: $abi" >&2; exit 1 ;;
    esac

    local out_file="${OUT_BASE}/${abi}/libengine_${name}.so"
    mkdir -p "$(dirname "$out_file")"
    echo "==> Building ${name} (${abi}) -> ${out_file}"

    (
      cd "$src_dir"
      if [[ -n "$tags" ]]; then
        CGO_ENABLED=0 GOOS=linux GOARCH="$goarch" \
          go build -trimpath -tags "$tags" -ldflags="-s -w" -o "$out_file" "$cmd_pkg"
      else
        CGO_ENABLED=0 GOOS=linux GOARCH="$goarch" \
          go build -trimpath -ldflags="-s -w" -o "$out_file" "$cmd_pkg"
      fi
    )
    ls -lh "$out_file"
  done
}

case "$TARGET" in
  anytls)
    build_go_static "anytls" "https://github.com/anytls/anytls-go.git" "v0.0.13" "./cmd/client" ""
    ;;
  mieru)
    build_go_static "mieru" "https://github.com/enfein/mieru.git" "v3.41.0" "./cmd/mieru" ""
    ;;
  xray)
    build_go_static "xray_xhttp" "https://github.com/XTLS/Xray-core.git" "v26.3.27" "./main" ""
    ;;
  singbox)
    build_go_static "singbox" "https://github.com/SagerNet/sing-box.git" "v1.14.13" "./cmd/sing-box" "with_gvisor,with_quic,with_utls,with_clash_api,with_dhcp,with_wireguard"
    ;;
  tun2socks)
    for abi in "${ABIS[@]}"; do
      case "$abi" in
        arm64-v8a)   goarch="arm64" ;;
        armeabi-v7a) goarch="arm" ;;
        x86_64)      goarch="amd64" ;;
        *) echo "Unsupported ABI: $abi" >&2; exit 1 ;;
      esac
      out_file="${OUT_BASE}/${abi}/libengine_tun2socks.so"
      mkdir -p "$(dirname "$out_file")"
      echo "==> Building tun2socks (${abi}) -> ${out_file}"
      (
        cd "${REPO_ROOT}/engines/tun2socks"
        CGO_ENABLED=0 GOOS=linux GOARCH="$goarch" \
          go build -mod=mod -trimpath -tags with_gvisor -ldflags="-s -w" -o "$out_file" .
      )
      ls -lh "$out_file"
    done
    ;;
  all)
    build_go_static "anytls" "https://github.com/anytls/anytls-go.git" "v0.0.13" "./cmd/client" ""
    build_go_static "mieru" "https://github.com/enfein/mieru.git" "v3.41.0" "./cmd/mieru" ""
    build_go_static "singbox" "https://github.com/SagerNet/sing-box.git" "v1.14.13" "./cmd/sing-box" "with_gvisor,with_quic,with_utls,with_clash_api,with_dhcp,with_wireguard"
    bash "$0" tun2socks
    ;;
  *)
    echo "Usage: $0 [anytls|mieru|xray|singbox|tun2socks|all]" >&2
    exit 1
    ;;
esac

echo "==> Verifying 16 KB ELF LOAD alignment..."
bash "${REPO_ROOT}/android/scripts/verify_16kb.sh" "$OUT_BASE"
