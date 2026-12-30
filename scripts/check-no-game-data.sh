#!/usr/bin/env bash
# Falha se algum pacote distribuível contiver dados do jogo ou código recompilado a partir dele
# ("bring your own ROM": nenhum pacote público traz a ROM nem código traduzido dela: o app pede a ROM ao jogador).
#
# Uso: scripts/check-no-game-data.sh <pacote-ou-pasta-ou-binario>...
#   Aceita .apk/.aab/.ipa/.zip, .tar/.tar.gz/.tgz, .AppImage (squashfs embutido), pastas e
#   binários soltos (ex.: build/linux/smbjr, libmain.so, smbjr.wasm).
#
# Falha quando, em qualquer arquivo do pacote:
#   - o nome é ROM/save/estado: .gba .agb .sav .ss0-.ss9 .state;
#   - há a biblioteca do jogo do build pessoal (librcg_game.so, build-with-rom.sh) ou o marcador dela;
#   - o conteúdo traz o marcador que só builds de desktop com SMBJR_ROM têm
#     (recomp_build_marker em src/recomp/recomp.c) ou nomes dos fontes gerados
#     (rc_table.c, rc_NN.c em informação de debug).
#
# Usado no CI (build.yml) e, à mão, nos APKs assinados localmente (RELEASING.md).
# AppImage: precisa de `unsquashfs` (squashfs-tools) ou `7z`.
set -euo pipefail

if [ "$#" -eq 0 ]; then
  echo "uso: $0 <pacote-ou-pasta-ou-binario>..." >&2
  exit 2
fi

exec python3 -I - "$@" <<'PY'
import io, os, re, shutil, struct, subprocess, sys, tarfile, tempfile, zipfile

BAD_NAME = re.compile(r"(?i)(\.(gba|agb|sav|state|ss[0-9])|librcg_game\.so)$")
# Strings que só existem num binário com o jogo recompilado embutido.
BAD_CONTENT = [b"SMBJR_RECOMP_BUILD", b"rc_table.c", b"RECOMP_PERSONAL_BUILD"]
BAD_RC = re.compile(rb"rc_[0-9]{2}\.c\x00")

def content_hits(data):
    hits = [m.decode() for m in BAD_CONTENT if m in data]
    if BAD_RC.search(data):
        hits.append("rc_NN.c")
    return hits

def appimage_offset(path):
    # O squashfs começa logo após a tabela de seções do runtime ELF.
    with open(path, "rb") as f:
        h = f.read(64)
    if h[:4] != b"\x7fELF":
        raise SystemExit(f"{path}: AppImage sem cabeçalho ELF")
    if h[4] == 2:  # ELF64
        shoff, = struct.unpack_from("<Q", h, 0x28)
        shentsize, shnum = struct.unpack_from("<HH", h, 0x3A)
    else:
        shoff, = struct.unpack_from("<I", h, 0x20)
        shentsize, shnum = struct.unpack_from("<HH", h, 0x2E)
    return shoff + shentsize * shnum

def extract_appimage(path, dest):
    off = appimage_offset(path)
    if shutil.which("unsquashfs"):
        subprocess.run(["unsquashfs", "-q", "-n", "-no-xattrs", "-o", str(off), "-d", dest, path],
                       check=True, stdout=subprocess.DEVNULL)
        return
    if shutil.which("7z"):
        sq = dest + ".squashfs"
        with open(path, "rb") as src, open(sq, "wb") as out:
            src.seek(off)
            shutil.copyfileobj(src, out)
        subprocess.run(["7z", "x", "-y", "-o" + dest, sq], check=True, stdout=subprocess.DEVNULL)
        os.remove(sq)
        return
    raise SystemExit(f"{path}: instale squashfs-tools (unsquashfs) ou 7z para checar o AppImage")

def walk_dir(root):
    for base, _, files in os.walk(root):
        for name in files:
            full = os.path.join(base, name)
            if os.path.islink(full) or not os.path.isfile(full):
                continue
            with open(full, "rb") as f:
                yield os.path.relpath(full, root).replace(os.sep, "/"), f.read()

def members(path):
    if os.path.isdir(path):
        yield from walk_dir(path)
        return
    if path.lower().endswith(".appimage"):
        with tempfile.TemporaryDirectory() as tmp:
            dest = os.path.join(tmp, "root")
            extract_appimage(path, dest)
            yield from walk_dir(dest)
        return
    if zipfile.is_zipfile(path):
        with zipfile.ZipFile(path) as z:
            for info in z.infolist():
                if not info.is_dir():
                    yield info.filename, z.read(info)
        return
    if tarfile.is_tarfile(path):
        with tarfile.open(path) as t:
            for m in t.getmembers():
                if m.isfile():
                    yield m.name, t.extractfile(m).read()
        return
    with open(path, "rb") as f:  # binário solto
        yield os.path.basename(path), f.read()

failed = False
for path in sys.argv[1:]:
    if not os.path.exists(path):
        raise SystemExit(f"{path}: não existe")
    count, bad = 0, []
    for name, data in members(path):
        count += 1
        reasons = (["nome de ROM/save"] if BAD_NAME.search(name) else []) + content_hits(data)
        if reasons:
            bad.append(f"{name}: {', '.join(reasons)}")
    if count == 0:
        failed = True
        print(f"FALHA {path}: nenhum arquivo encontrado", file=sys.stderr)
    elif bad:
        failed = True
        print(f"FALHA {path}: dados do jogo ou build recompilado (SMBJR_ROM):", file=sys.stderr)
        for line in bad:
            print(f"  {line}", file=sys.stderr)
    else:
        print(f"ok    {path} ({count} arquivos)")
sys.exit(1 if failed else 0)
PY
