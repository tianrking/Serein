#!/usr/bin/env bash
set -euo pipefail

TARGET_DIR="${1:-android/app/src/main/jniLibs}"

if [[ ! -d "$TARGET_DIR" ]]; then
  echo "[verify_16kb] Directory '$TARGET_DIR' does not exist; no .so binaries to verify."
  exit 0
fi

SO_FILES=()
while IFS= read -r -d '' file; do
  SO_FILES+=("$file")
done < <(find "$TARGET_DIR" -type f -name "*.so" -print0)

if [[ ${#SO_FILES[@]} -eq 0 ]]; then
  echo "[verify_16kb] No .so files found under '$TARGET_DIR'. Skipping alignment check cleanly (0 binaries)."
  exit 0
fi

TOOL=""
if command -v llvm-objdump >/dev/null 2>&1; then
  TOOL="llvm-objdump"
elif command -v objdump >/dev/null 2>&1; then
  TOOL="objdump"
elif command -v readelf >/dev/null 2>&1; then
  TOOL="readelf"
elif [[ -n "${ANDROID_HOME:-}" ]]; then
  NDK_OBJDUMP="$(find "$ANDROID_HOME/ndk" -name "llvm-objdump" -type f 2>/dev/null | head -n 1 || true)"
  if [[ -n "$NDK_OBJDUMP" ]]; then
    TOOL="$NDK_OBJDUMP"
  fi
fi

if [[ -z "$TOOL" ]]; then
  echo "[verify_16kb] ERROR: Could not find llvm-objdump, objdump, or readelf to inspect ELF LOAD segments." >&2
  exit 2
fi

echo "[verify_16kb] Inspecting ${#SO_FILES[@]} shared object(s) using: $TOOL"

FAILURES=0
for so in "${SO_FILES[@]}"; do
  ALIGNMENTS=""
  if [[ "$(basename "$TOOL")" == "readelf" ]]; then
    ALIGNMENTS="$("$TOOL" -lW "$so" | awk '$1 == "LOAD" { print $NF }')"
  else
    ALIGNMENTS="$("$TOOL" -p "$so" | awk '$1 == "LOAD" { print $NF }')"
  fi

  if [[ -z "$ALIGNMENTS" ]]; then
    echo "[verify_16kb] FAIL: $so (could not parse any ELF LOAD segments)" >&2
    FAILURES=$((FAILURES + 1))
    continue
  fi

  SO_OK=1
  while IFS= read -r align; do
    [[ -z "$align" ]] && continue
    case "$align" in
      2**14|2**15|2**16|0x4000|0x8000|0x10000|16384|32768|65536)
        ;;
      *)
        echo "[verify_16kb] FAIL: $so has non-16KB LOAD alignment: $align (expected 2**14 / 0x4000 / 16384)" >&2
        SO_OK=0
        ;;
    esac
  done <<< "$ALIGNMENTS"

  if [[ $SO_OK -eq 1 ]]; then
    echo "[verify_16kb] OK:   $so (16 KB aligned)"
  else
    FAILURES=$((FAILURES + 1))
  fi
done

if [[ $FAILURES -gt 0 ]]; then
  echo "[verify_16kb] FAILED: $FAILURES binary/binaries did not meet Android 15+ 16 KB page alignment." >&2
  exit 1
fi

echo "[verify_16kb] PASSED: All ${#SO_FILES[@]} binary/binaries are 16 KB aligned."
exit 0
