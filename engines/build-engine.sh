#!/usr/bin/env bash
# Serein L5 Engine Cross-Compiler & 16 KB ELF Page Alignment Verifier
#
# Builds Go / Rust / C++ protocol engines as Android-compatible `lib<name>.so` binaries
# across arm64-v8a, armeabi-v7a, and x86_64 with `-Wl,-z,max-page-size=16384` (Google Play
# 16 KB page-size mandate), then verifies ELF LOAD segment alignment via llvm-objdump.
set -euo pipefail

ENGINE_NAME=""
LANG_TYPE="go"
SRC_DIR=""
OUT_DIR=""
VERIFY_ONLY=""
ANDROID_API="${ANDROID_API:-26}"
ABIS=("arm64-v8a" "armeabi-v7a" "x86_64")

usage() {
  cat <<'EOF'
Usage:
  build-engine.sh --name <engine> --lang <go|rust|c> --src <source_dir> --out <jniLibs_dir> [--api 26]
  build-engine.sh --verify-only <so_file_or_dir>

Environment:
  ANDROID_NDK_HOME   Path to Android NDK r28+ (required for building)
  ANDROID_API        Minimum Android API level (default: 26)
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --name) ENGINE_NAME="$2"; shift 2 ;;
    --lang) LANG_TYPE="$2"; shift 2 ;;
    --src) SRC_DIR="$2"; shift 2 ;;
    --out) OUT_DIR="$2"; shift 2 ;;
    --api) ANDROID_API="$2"; shift 2 ;;
    --verify-only) VERIFY_ONLY="$2"; shift 2 ;;
    -h|--help) usage; exit 0 ;;
    *) echo "Unknown argument: $1" >&2; usage; exit 1 ;;
  esac
done

find_llvm_objdump() {
  if command -v llvm-objdump >/dev/null 2>&1; then
    command -v llvm-objdump
    return
  fi
  if [[ -n "${ANDROID_NDK_HOME:-}" ]]; then
    local found
    found="$(find "${ANDROID_NDK_HOME}/toolchains/llvm/prebuilt" -maxdepth 3 -name llvm-objdump 2>/dev/null | head -n 1 || true)"
    if [[ -n "$found" ]]; then
      echo "$found"
      return
    fi
  fi
  echo ""
}

verify_elf_16kb() {
  local so_file="$1"
  local objdump_bin
  objdump_bin="$(find_llvm_objdump)"

  if [[ -z "$objdump_bin" ]]; then
    echo "[WARN] llvm-objdump not found; skipping alignment inspection for ${so_file}" >&2
    return 0
  fi

  local load_lines
  load_lines="$("$objdump_bin" -p "$so_file" | awk '/LOAD/{print $0}')"
  if [[ -z "$load_lines" ]]; then
    echo "[FAIL] No ELF LOAD segments found in ${so_file}" >&2
    return 1
  fi

  local bad=0
  while IFS= read -r line; do
    if [[ "$line" =~ align[[:space:]]+2\*\*([0-9]+) ]]; then
      local power="${BASH_REMATCH[1]}"
      if (( power < 14 )); then
        echo "[FAIL] ${so_file}: LOAD segment alignment 2**${power} (< 2**14 / 16 KB)" >&2
        bad=1
      fi
    elif [[ "$line" =~ align[[:space:]]+0x([0-9a-fA-F]+) ]]; then
      local align_dec=$((16#${BASH_REMATCH[1]}))
      if (( align_dec < 16384 )); then
        echo "[FAIL] ${so_file}: LOAD segment alignment ${align_dec} (< 16384)" >&2
        bad=1
      fi
    fi
  done <<< "$load_lines"

  if (( bad != 0 )); then
    return 1
  fi
  echo "[PASS] 16 KB ELF alignment verified: ${so_file}"
}

if [[ -n "$VERIFY_ONLY" ]]; then
  if [[ -f "$VERIFY_ONLY" ]]; then
    verify_elf_16kb "$VERIFY_ONLY"
  elif [[ -d "$VERIFY_ONLY" ]]; then
    shopt -s globstar nullglob
    files=("$VERIFY_ONLY"/**/*.so)
    if [[ ${#files[@]} -eq 0 ]]; then
      echo "[INFO] No .so binaries found under ${VERIFY_ONLY}"
      exit 0
    fi
    for f in "${files[@]}"; do
      verify_elf_16kb "$f"
    done
  else
    echo "[FAIL] Path not found: ${VERIFY_ONLY}" >&2
    exit 1
  fi
  exit 0
fi

if [[ -z "$ENGINE_NAME" || -z "$SRC_DIR" || -z "$OUT_DIR" ]]; then
  usage
  exit 1
fi

if [[ -z "${ANDROID_NDK_HOME:-}" ]]; then
  echo "[FAIL] ANDROID_NDK_HOME is not set. Install Android NDK r28+ and export ANDROID_NDK_HOME." >&2
  exit 1
fi

HOST_OS="$(uname -s | tr '[:upper:]' '[:lower:]')"
case "$HOST_OS" in
  darwin) HOST_TAG="darwin-x86_64" ;;
  linux)  HOST_TAG="linux-x86_64" ;;
  *) echo "[FAIL] Unsupported host OS: ${HOST_OS}" >&2; exit 1 ;;
esac

TOOLCHAIN_BIN="${ANDROID_NDK_HOME}/toolchains/llvm/prebuilt/${HOST_TAG}/bin"
if [[ ! -d "$TOOLCHAIN_BIN" ]]; then
  echo "[FAIL] NDK LLVM toolchain not found at ${TOOLCHAIN_BIN}" >&2
  exit 1
fi

# Mandatory Google Play 16 KB page alignment linker flags.
PAGE_SIZE_LDFLAGS="-Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384"

for abi in "${ABIS[@]}"; do
  mkdir -p "${OUT_DIR}/${abi}"
  OUT_BIN="${OUT_DIR}/${abi}/lib${ENGINE_NAME}.so"

  case "$abi" in
    arm64-v8a)
      GOARCH="arm64"
      GOARM=""
      CC_BIN="${TOOLCHAIN_BIN}/aarch64-linux-android${ANDROID_API}-clang"
      RUST_TARGET="aarch64-linux-android"
      ;;
    armeabi-v7a)
      GOARCH="arm"
      GOARM="7"
      CC_BIN="${TOOLCHAIN_BIN}/armv7a-linux-androideabi${ANDROID_API}-clang"
      RUST_TARGET="armv7-linux-androideabi"
      ;;
    x86_64)
      GOARCH="amd64"
      GOARM=""
      CC_BIN="${TOOLCHAIN_BIN}/x86_64-linux-android${ANDROID_API}-clang"
      RUST_TARGET="x86_64-linux-android"
      ;;
  esac

  echo "==> Building ${ENGINE_NAME} (${LANG_TYPE}) for ${abi} -> ${OUT_BIN}"

  case "$LANG_TYPE" in
    go)
      (
        cd "$SRC_DIR"
        CGO_ENABLED=1 \
        GOOS=android \
        GOARCH="$GOARCH" \
        GOARM="$GOARM" \
        CC="$CC_BIN" \
        CGO_LDFLAGS="${PAGE_SIZE_LDFLAGS}" \
        go build -trimpath -ldflags="-s -w -extldflags '${PAGE_SIZE_LDFLAGS}'" -o "$OUT_BIN" .
      )
      ;;
    rust)
      (
        cd "$SRC_DIR"
        CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$CC_BIN" \
        CARGO_TARGET_ARMV7_LINUX_ANDROIDEABI_LINKER="$CC_BIN" \
        CARGO_TARGET_X86_64_LINUX_ANDROID_LINKER="$CC_BIN" \
        RUSTFLAGS="-C link-arg=-Wl,-z,max-page-size=16384 -C link-arg=-Wl,-z,common-page-size=16384" \
        cargo build --release --target "$RUST_TARGET"
        cp "target/${RUST_TARGET}/release/${ENGINE_NAME}" "$OUT_BIN"
      )
      ;;
    c)
      "$CC_BIN" -O2 -fPIE -pie ${PAGE_SIZE_LDFLAGS} -o "$OUT_BIN" "${SRC_DIR}"/*.c
      ;;
    *)
      echo "[FAIL] Unsupported --lang value: ${LANG_TYPE} (expected go|rust|c)" >&2
      exit 1
      ;;
  esac

  verify_elf_16kb "$OUT_BIN"
done

echo "==> All ABIs built and verified for 16 KB ELF page alignment."
