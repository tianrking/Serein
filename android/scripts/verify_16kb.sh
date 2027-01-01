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

# Cross-platform pure-Python ELF32/ELF64 PT_LOAD p_align inspector fallback
python_check_elf() {
  python3 - "$1" <<'PY'
import struct, sys

path = sys.argv[1]
with open(path, "rb") as f:
    data = f.read(64)
if len(data) < 52 or data[:4] != b"\x7fELF":
    print(f"NOT_ELF:{path}")
    sys.exit(2)

ei_class = data[4]  # 1 = 32-bit, 2 = 64-bit
endian = "<" if data[5] == 1 else ">"

with open(path, "rb") as f:
    if ei_class == 2:
        hdr = f.read(64)
        e_phoff = struct.unpack_from(endian + "Q", hdr, 32)[0]
        e_phentsize, e_phnum = struct.unpack_from(endian + "HH", hdr, 54)
        load_aligns = []
        for i in range(e_phnum):
            f.seek(e_phoff + i * e_phentsize)
            ph = f.read(e_phentsize)
            p_type = struct.unpack_from(endian + "I", ph, 0)[0]
            if p_type == 1:  # PT_LOAD
                p_align = struct.unpack_from(endian + "Q", ph, 48)[0]
                load_aligns.append(p_align)
    else:
        hdr = f.read(52)
        e_phoff = struct.unpack_from(endian + "I", hdr, 28)[0]
        e_phentsize, e_phnum = struct.unpack_from(endian + "HH", hdr, 42)
        load_aligns = []
        for i in range(e_phnum):
            f.seek(e_phoff + i * e_phentsize)
            ph = f.read(e_phentsize)
            p_type = struct.unpack_from(endian + "I", ph, 0)[0]
            if p_type == 1:  # PT_LOAD
                p_align = struct.unpack_from(endian + "I", ph, 28)[0]
                load_aligns.append(p_align)

if not load_aligns:
    print("NO_LOAD")
    sys.exit(1)

for a in load_aligns:
    print(a)
PY
}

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
if [[ -z "$TOOL" ]] && command -v python3 >/dev/null 2>&1; then
  TOOL="python3-elf"
fi

if [[ -z "$TOOL" ]]; then
  echo "[verify_16kb] ERROR: Could not find llvm-objdump, objdump, readelf, or python3 to inspect ELF LOAD segments." >&2
  exit 2
fi

echo "[verify_16kb] Inspecting ${#SO_FILES[@]} shared object(s) using: $TOOL"

FAILURES=0
for so in "${SO_FILES[@]}"; do
  ALIGNMENTS=""
  if [[ "$TOOL" == "python3-elf" ]]; then
    ALIGNMENTS="$(python_check_elf "$so" || true)"
  elif [[ "$(basename "$TOOL")" == "readelf" ]]; then
    ALIGNMENTS="$("$TOOL" -lW "$so" | awk '$1 == "LOAD" { print $NF }')"
  else
    ALIGNMENTS="$("$TOOL" -p "$so" | awk '$1 == "LOAD" { print $NF }')"
  fi

  if [[ -z "$ALIGNMENTS" || "$ALIGNMENTS" == "NO_LOAD" || "$ALIGNMENTS" == NOT_ELF:* ]]; then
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
