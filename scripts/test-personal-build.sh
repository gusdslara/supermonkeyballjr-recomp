#!/usr/bin/env bash
# build-with-rom.sh refuses what it must, and no personal file passes the release check.
# --build also makes a real APK (needs a real ROM in SMBJR_TEST_ROM, and minutes).
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT
fail() { echo "FAIL: $*" >&2; exit 1; }
refuses() { # refuses "expected text" command...
    local want="$1"; shift
    if "$@" >"$TMP/out" 2>&1; then fail "accepted: $*"; fi
    grep -qF -- "$want" "$TMP/out" || { cat "$TMP/out" >&2; fail "no '$want' from: $*"; }
}
mkdir -p "$TMP/repo/android"; cp "$ROOT/build-with-rom.sh" "$TMP/repo/"; cp "$ROOT/android/build.gradle" "$TMP/repo/android/"
S="$TMP/repo/build-with-rom.sh"
rom() { head -c 160 /dev/zero >"$1"; printf '%s' "$2" >>"$1"; head -c 400 /dev/zero >>"$1"; }

refuses "no ROM found" bash "$S"
rom "$TMP/repo/a.gba" OTHERGAME000
refuses "is not a Super Monkey Ball Jr. ROM" bash "$S"
rom "$TMP/repo/b.GBA" MONKEYBALLJR
refuses "more than one ROM" bash "$S"
rm "$TMP/repo/a.gba"
refuses "git submodule update" bash "$S"
refuses "JDK 17 or 21" env JAVA_HOME=/nonexistent bash "$S"
refuses "the Android SDK" env ANDROID_HOME=/nonexistent bash "$S"
refuses "--abi must be" bash "$S" --abi mips
refuses "unknown option" bash "$S" --publish

gate="$ROOT/scripts/check-no-game-data.sh"
zip_with() { (cd "$TMP" && rm -rf z z.apk && mkdir -p "z/$(dirname "$1")" && printf '%s' "$2" >"z/$1" && cd z && python3 -m zipfile -c ../z.apk .); }
zip_with lib/arm64-v8a/libmain.so "plain"; bash "$gate" "$TMP/z.apk" >/dev/null || fail "gate refused a clean package"
zip_with lib/arm64-v8a/librcg_game.so "x"; refuses "librcg_game.so" bash "$gate" "$TMP/z.apk"
zip_with lib/arm64-v8a/other.so "..RECOMP_PERSONAL_BUILD.."; refuses "RECOMP_PERSONAL_BUILD" bash "$gate" "$TMP/z.apk"
zip_with assets/rom.gba "x"; refuses "rom.gba" bash "$gate" "$TMP/z.apk"

if [[ "${1:-}" == --build ]]; then
    bash "$ROOT/build-with-rom.sh" --rom "${SMBJR_TEST_ROM:?}" --target watch --abi armeabi-v7a
    refuses "RECOMP_PERSONAL_BUILD" bash "$gate" "$ROOT"/personal/*-watch-armeabi-v7a-personal.apk
fi
echo "ok: personal build checks"
