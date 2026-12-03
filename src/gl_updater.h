/* gl_updater.h — atualização automática de apps desktop (C/C++) a partir de apps.gustavolara.pro.
 * GERADO por apps-hub/desktop/gen-header.py; não edite à mão (edite gl-update.sh / gl-update.ps1).
 *
 * Uso (em UM arquivo .c/.cpp):
 *     #define GL_UPDATER_IMPLEMENTATION
 *     #include "gl_updater.h"
 *     ...
 *     gl_updater_start("meu-app", "1.2.3");   // logo ao abrir; não bloqueia
 *
 * Consulta https://apps.gustavolara.pro/v1/<app>/desktop.json num processo separado (PowerShell no
 * Windows, sh no Linux). Havendo versão maior para este alvo (windows-x86_64, linux-x86_64,
 * linux-aarch64), baixa, confere o SHA-256 e aplica quando o app fecha: AppImage é trocado na hora
 * ($APPIMAGE, alvo "<os>-<arch>-appimage"), .zip/.tar.gz é extraído por cima da pasta do executável,
 * .exe/.msi roda silencioso.
 * GL_UPDATER=0 no ambiente desliga; GL_APPS_BASE_URL troca o servidor (testes).
 * macOS, Android (use o gl-updater Java), iOS e Emscripten: não faz nada.
 */
#ifndef GL_UPDATER_H
#define GL_UPDATER_H
#ifdef __cplusplus
extern "C" {
#endif
void gl_updater_start(const char *app_id, const char *current_version);
/* Igual, mas a raiz do pacote fica `levels_up` pastas acima do executável (ex.: 1 para pacote/bin/app). */
void gl_updater_start_up(const char *app_id, const char *current_version, int levels_up);
#ifdef __cplusplus
}
#endif
#endif

#ifdef GL_UPDATER_IMPLEMENTATION
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#if defined(_WIN32)
#include <windows.h>
#elif defined(__linux__) && !defined(__ANDROID__)
#include <unistd.h>
#include <signal.h>
#include <sys/types.h>
#include <sys/wait.h>
#endif

#ifdef __cplusplus
extern "C" {
#endif

#if defined(__linux__) && !defined(__ANDROID__)
static const char *gl_updater_sh =
    "#!/bin/sh\n"
    "# gl-update.sh — atualizador desktop (Linux) dos apps em apps.gustavolara.pro.\n"
    "# Disparado em segundo plano pelo app ao abrir (gl_updater.h). Havendo versão nova, PERGUNTA se quer\n"
    "# atualizar (kdialog, zenity ou notify-send com botões; \"Agora não\" adia 24 h). Aceitando, baixa, confere o\n"
    "# SHA-256 e aplica: troca o AppImage (vale na próxima abertura) ou extrai o .tar.gz/.zip por cima da pasta\n"
    "# quando o app fecha. Os dados do usuário (fora da pasta do app) não são tocados.\n"
    "# Uso: gl-update.sh <base-url> <app-id> <versão-atual> <target> <caminho-instalado> <pid>\n"
    "set -u\n"
    "BASE=$1 APP=$2 CUR=$3 TARGET=$4 ROOT=$5 PID=$6\n"
    "[ \"${GL_UPDATER:-1}\" = 0 ] && exit 0\n"
    "command -v curl >/dev/null 2>&1 || exit 0\n"
    "STATE=\"${XDG_CACHE_HOME:-$HOME/.cache}/gl-updater/$APP\"\n"
    "mkdir -p \"$STATE\" || exit 0\n"
    "exec 9>\"$STATE/lock\"\n"
    "flock -n 9 2>/dev/null || { command -v flock >/dev/null 2>&1 && exit 0; }\n"
    "\n"
    "JSON=$(curl -fsSL --max-time 20 -H 'Cache-Control: no-cache' \"$BASE/v1/$APP/desktop.json\") || exit 0\n"
    "VER=$(printf '%s\\n' \"$JSON\" | sed -n 's/^  \"version\": *\"\\([^\"]*\\)\".*/\\1/p' | head -n1)\n"
    "[ -n \"$VER\" ] || exit 0\n"
    "# só segue se VER > CUR: X.Y.Z numérico, versão final > pré-release (1.0.0 > 1.0.0-beta.7), depois os números do sufixo\n"
    "vkey() {\n"
    "  printf '%s\\n' \"$1\" | awk '{ v = $0; sub(/^v/, \"\", v); i = index(v, \"-\"); pre = \"\"; if (i) { pre = substr(v, i + 1); v = substr(v, 1, i - 1) }\n"
    "    n = split(v, b, \".\"); out = \"k\"; for (j = 1; j <= 3; j++) out = out sprintf(\"%06d\", (j <= n ? b[j] : 0))\n"
    "    if (pre == \"\") out = out \"1\"; else { out = out \"0\"; m = split(pre, c, /[^0-9]+/); for (j = 1; j <= m; j++) if (c[j] != \"\") out = out sprintf(\"%06d\", c[j]) }\n"
    "    print out }'\n"
    "}\n"
    "awk -v a=\"$(vkey \"$VER\")\" -v b=\"$(vkey \"$CUR\")\" 'BEGIN { exit !(a > b) }' || exit 0\n"
    "\n"
    "BLOCK=$(printf '%s\\n' \"$JSON\" | awk -v t=\"\\\"$TARGET\\\": {\" 'index($0,t){f=1;next} f&&/^    }/{exit} f{print}')\n"
    "URL=$(printf '%s\\n' \"$BLOCK\" | sed -n 's/.*\"url\": *\"\\([^\"]*\\)\".*/\\1/p' | head -n1)\n"
    "SHA=$(printf '%s\\n' \"$BLOCK\" | sed -n 's/.*\"sha256\": *\"\\([^\"]*\\)\".*/\\1/p' | head -n1)\n"
    "NAME=$(printf '%s\\n' \"$BLOCK\" | sed -n 's/.*\"name\": *\"\\([^\"]*\\)\".*/\\1/p' | head -n1)\n"
    "[ -n \"$URL\" ] && [ -n \"$SHA\" ] || exit 0\n"
    "[ -n \"$NAME\" ] || NAME=$(basename \"$URL\")\n"
    "\n"
    "notify() { command -v notify-send >/dev/null 2>&1 && notify-send -a \"$APP\" \"$1\" \"$2\" 2>/dev/null; :; }\n"
    "\n"
    "# \"Agora não\" adia esta versão por 24 h.\n"
    "NOW=$(date +%s)\n"
    "if [ -f \"$STATE/snooze\" ]; then\n"
    "  read -r SV ST < \"$STATE/snooze\" 2>/dev/null || SV=\n"
    "  [ \"$SV\" = \"$VER\" ] && [ \"$NOW\" -lt \"${ST:-0}\" ] 2>/dev/null && exit 0\n"
    "fi\n"
    "case \"${LANG:-}\" in\n"
    "  pt*) T=\"Atualização disponível\"; Q=\"$APP $VER está disponível (você tem $CUR). Atualizar agora? Seus dados são mantidos.\"; Y=\"Atualizar\"; N=\"Agora não\" ;;\n"
    "  es*) T=\"Actualización disponible\"; Q=\"$APP $VER está disponible (tienes $CUR). ¿Actualizar ahora? Tus datos se mantienen.\"; Y=\"Actualizar\"; N=\"Ahora no\" ;;\n"
    "  *) T=\"Update available\"; Q=\"$APP $VER is available (you have $CUR). Update now? Your data is kept.\"; Y=\"Update\"; N=\"Not now\" ;;\n"
    "esac\n"
    "# 0 = sim, 1 = não, 2 = sem como perguntar\n"
    "ask() {\n"
    "  [ -n \"${DISPLAY:-}${WAYLAND_DISPLAY:-}\" ] || return 2\n"
    "  if command -v kdialog >/dev/null 2>&1; then\n"
    "    kdialog --title \"$T\" --yes-label \"$Y\" --no-label \"$N\" --yesno \"$Q\" 2>/dev/null; [ $? = 0 ] && return 0 || return 1\n"
    "  fi\n"
    "  if command -v zenity >/dev/null 2>&1; then\n"
    "    zenity --question --title=\"$T\" --text=\"$Q\" --ok-label=\"$Y\" --cancel-label=\"$N\" 2>/dev/null; [ $? = 0 ] && return 0 || return 1\n"
    "  fi\n"
    "  if command -v notify-send >/dev/null 2>&1 && notify-send --help 2>&1 | grep -q -- '--action'; then\n"
    "    R=$(timeout 600 notify-send -a \"$APP\" -A yes=\"$Y\" -A no=\"$N\" --wait \"$T\" \"$Q\" 2>/dev/null)\n"
    "    [ \"$R\" = yes ] && return 0 || return 1\n"
    "  fi\n"
    "  return 2\n"
    "}\n"
    "ask; A=$?\n"
    "if [ \"$A\" = 1 ]; then echo \"$VER $((NOW + 86400))\" > \"$STATE/snooze\"; exit 0; fi\n"
    "# Sem diálogo gráfico disponível: segue como antes (baixa e aplica ao fechar) e só avisa.\n"
    "rm -f \"$STATE/snooze\"\n"
    "\n"
    "FILE=\"$STATE/$VER-$NAME\"\n"
    "if [ ! -f \"$FILE\" ] || [ \"$(sha256sum \"$FILE\" | cut -d' ' -f1)\" != \"$SHA\" ]; then\n"
    "  curl -fsSL --retry 3 -C - -o \"$FILE.part\" \"$URL\" || exit 0\n"
    "  [ \"$(sha256sum \"$FILE.part\" | cut -d' ' -f1)\" = \"$SHA\" ] || { rm -f \"$FILE.part\"; exit 0; }\n"
    "  mv -f \"$FILE.part\" \"$FILE\"\n"
    "fi\n"
    "\n"
    "case \"$NAME\" in\n"
    "  *.AppImage)\n"
    "    # O AppImage pode ser trocado com o app aberto: o processo atual segue com o arquivo antigo.\n"
    "    [ -f \"$ROOT\" ] || exit 0\n"
    "    cp -f \"$FILE\" \"$ROOT.gl-new\" && chmod +x \"$ROOT.gl-new\" && mv -f \"$ROOT.gl-new\" \"$ROOT\" || exit 0\n"
    "    rm -f \"$FILE\"\n"
    "    notify \"Atualizado para $VER\" \"A nova versão abre na próxima vez.\"\n"
    "    exit 0 ;;\n"
    "  *.deb|*.rpm|*.flatpak)\n"
    "    notify \"Versão $VER baixada\" \"Instale $FILE para atualizar.\"\n"
    "    exit 0 ;;\n"
    "esac\n"
    "\n"
    "# Arquivo compactado: extrai, espera o app fechar e copia por cima da pasta instalada.\n"
    "[ -d \"$ROOT\" ] || exit 0\n"
    "STAGE=\"$STATE/stage-$VER\"\n"
    "rm -rf \"$STAGE\" && mkdir -p \"$STAGE\" || exit 0\n"
    "case \"$NAME\" in\n"
    "  *.tar.gz|*.tgz) tar -xzf \"$FILE\" -C \"$STAGE\" || exit 0 ;;\n"
    "  *.tar.xz) tar -xJf \"$FILE\" -C \"$STAGE\" || exit 0 ;;\n"
    "  *.zip) command -v unzip >/dev/null 2>&1 && unzip -qo \"$FILE\" -d \"$STAGE\" || exit 0 ;;\n"
    "  *) exit 0 ;;\n"
    "esac\n"
    "SRC=\"$STAGE\"\n"
    "# Pacote com uma pasta única na raiz: usa o conteúdo dela.\n"
    "if [ \"$(ls -A \"$STAGE\" | wc -l)\" = 1 ] && [ -d \"$STAGE/$(ls -A \"$STAGE\")\" ]; then SRC=\"$STAGE/$(ls -A \"$STAGE\")\"; fi\n"
    "notify \"Versão $VER pronta\" \"Ela é instalada quando você fechar o app.\"\n"
    "while kill -0 \"$PID\" 2>/dev/null; do sleep 2; done\n"
    "cp -a \"$SRC/.\" \"$ROOT/\" && rm -rf \"$STAGE\" \"$FILE\"\n";
#endif

#if defined(_WIN32)
static const char *gl_updater_ps1 =
    "# gl-update.ps1 — atualizador desktop (Windows) dos apps em apps.gustavolara.pro.\n"
    "# Disparado em segundo plano pelo app ao abrir (gl_updater.h). Havendo versão nova, PERGUNTA se quer\n"
    "# atualizar (\"Agora não\" adia 24 h). Aceitando, baixa, confere o SHA-256 e aplica quando o app fecha:\n"
    "# extrai o .zip por cima da pasta ou roda o instalador em modo silencioso. Dados do usuário ficam.\n"
    "# Uso: gl-update.ps1 <base-url> <app-id> <versão-atual> <target> <pasta-instalada> <pid>\n"
    "param($Base, $App, $Cur, $Target, $Root, $ProcId)\n"
    "$ErrorActionPreference = 'Stop'\n"
    "if ($env:GL_UPDATER -eq '0') { exit 0 }\n"
    "try {\n"
    "  [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12\n"
    "  $state = Join-Path $env:LOCALAPPDATA \"gl-updater\\$App\"\n"
    "  New-Item -ItemType Directory -Force -Path $state | Out-Null\n"
    "  $mutex = New-Object Threading.Mutex($false, \"Local\\gl-updater-$App\")\n"
    "  if (-not $mutex.WaitOne(0)) { exit 0 }\n"
    "\n"
    "  $m = Invoke-RestMethod -UseBasicParsing -TimeoutSec 20 -Headers @{ 'Cache-Control' = 'no-cache' } \"$Base/v1/$App/desktop.json\"\n"
    "  $ver = [string]$m.version\n"
    "  # X.Y.Z numérico, versão final > pré-release (1.0.0 > 1.0.0-beta.7), depois os números do sufixo\n"
    "  function VKey($v) {\n"
    "    $v = $v -replace '^v', ''; $i = $v.IndexOf('-'); $pre = ''\n"
    "    if ($i -ge 0) { $pre = $v.Substring($i + 1); $v = $v.Substring(0, $i) }\n"
    "    $b = $v.Split('.'); $k = 'k'\n"
    "    for ($j = 0; $j -lt 3; $j++) { $n = 0; if ($j -lt $b.Count) { [void][int]::TryParse($b[$j], [ref]$n) }; $k += '{0:D6}' -f $n }\n"
    "    if ($pre -eq '') { $k += '1' } else { $k += '0'; foreach ($d in [regex]::Matches($pre, '\\d+')) { $k += '{0:D6}' -f [int]$d.Value } }\n"
    "    return $k\n"
    "  }\n"
    "  if (-not $ver -or [string]::CompareOrdinal((VKey $ver), (VKey $Cur)) -le 0) { exit 0 }\n"
    "  $f = $m.files.$Target\n"
    "  if (-not $f -or -not $f.url -or -not $f.sha256) { exit 0 }\n"
    "  $name = if ($f.name) { $f.name } else { Split-Path $f.url -Leaf }\n"
    "\n"
    "  # \"Agora não\" adia esta versão por 24 h.\n"
    "  $snooze = Join-Path $state 'snooze'\n"
    "  $now = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()\n"
    "  if (Test-Path $snooze) {\n"
    "    $sv = (Get-Content $snooze -Raw).Trim().Split(' ')\n"
    "    if ($sv[0] -eq $ver -and $now -lt [long]$sv[1]) { exit 0 }\n"
    "  }\n"
    "  $lang = (Get-UICulture).TwoLetterISOLanguageName\n"
    "  switch ($lang) {\n"
    "    'pt' { $t = 'Atualização disponível'; $q = \"$App $ver está disponível (você tem $Cur).`n`nAtualizar agora? Seus dados são mantidos.\" }\n"
    "    'es' { $t = 'Actualización disponible'; $q = \"$App $ver está disponible (tienes $Cur).`n`n¿Actualizar ahora? Tus datos se mantienen.\" }\n"
    "    default { $t = 'Update available'; $q = \"$App $ver is available (you have $Cur).`n`nUpdate now? Your data is kept.\" }\n"
    "  }\n"
    "  Add-Type -AssemblyName System.Windows.Forms\n"
    "  $owner = New-Object System.Windows.Forms.Form -Property @{ TopMost = $true; ShowInTaskbar = $false }\n"
    "  $r = [System.Windows.Forms.MessageBox]::Show($owner, $q, $t, 'YesNo', 'Information')\n"
    "  $owner.Dispose()\n"
    "  if ($r -ne 'Yes') { Set-Content -Path $snooze -Value \"$ver $($now + 86400)\"; exit 0 }\n"
    "  if (Test-Path $snooze) { Remove-Item -Force $snooze }\n"
    "  $file = Join-Path $state \"$ver-$name\"\n"
    "  if (-not (Test-Path $file) -or (Get-FileHash $file -Algorithm SHA256).Hash.ToLower() -ne $f.sha256) {\n"
    "    Invoke-WebRequest -UseBasicParsing -OutFile \"$file.part\" $f.url\n"
    "    if ((Get-FileHash \"$file.part\" -Algorithm SHA256).Hash.ToLower() -ne $f.sha256) { Remove-Item \"$file.part\"; exit 0 }\n"
    "    Move-Item -Force \"$file.part\" $file\n"
    "  }\n"
    "\n"
    "  function WaitApp {\n"
    "    if ([int]$ProcId -gt 0) { try { Wait-Process -Id $ProcId -ErrorAction SilentlyContinue } catch {}; return }\n"
    "    # Sem PID (ex.: Lua/LÖVE): espera fechar todo processo que roda de dentro da pasta do app\n"
    "    $full = (Resolve-Path $Root).Path\n"
    "    while (@(Get-Process | Where-Object { $_.Path -and $_.Path.StartsWith($full, [StringComparison]::OrdinalIgnoreCase) }).Count -gt 0) { Start-Sleep -Seconds 2 }\n"
    "  }\n"
    "  if ($name -match '\\.(exe|msi)$') {\n"
    "    WaitApp\n"
    "    if ($name -match '\\.msi$') { Start-Process msiexec -ArgumentList \"/i `\"$file`\" /qn\" -Wait }\n"
    "    else { Start-Process $file -ArgumentList '/S' -Wait }\n"
    "    Remove-Item -Force $file\n"
    "    exit 0\n"
    "  }\n"
    "  if ($name -notmatch '\\.zip$' -or -not (Test-Path $Root)) { exit 0 }\n"
    "  $stage = Join-Path $state \"stage-$ver\"\n"
    "  if (Test-Path $stage) { Remove-Item -Recurse -Force $stage }\n"
    "  Expand-Archive -Force $file $stage\n"
    "  $src = $stage\n"
    "  $top = @(Get-ChildItem $stage)\n"
    "  if ($top.Count -eq 1 -and $top[0].PSIsContainer) { $src = $top[0].FullName }\n"
    "  WaitApp\n"
    "  Start-Sleep -Seconds 1\n"
    "  Copy-Item -Recurse -Force (Join-Path $src '*') $Root\n"
    "  Remove-Item -Recurse -Force $stage, $file\n"
    "} catch { exit 0 }\n";
#endif

#if defined(_WIN32) || (defined(__linux__) && !defined(__ANDROID__))
static const char *gl_updater_base(void) {
    const char *b = getenv("GL_APPS_BASE_URL");
    return (b && *b) ? b : "https://apps.gustavolara.pro";
}
#endif

#if defined(_WIN32)
#if defined(_WIN64)
#define GL_UPDATER_WIN_TARGET "windows-x86_64"
#elif defined(_M_ARM64)
#define GL_UPDATER_WIN_TARGET "windows-aarch64"
#else
#define GL_UPDATER_WIN_TARGET "windows-x86"
#endif
void gl_updater_start_up(const char *app_id, const char *current_version, int levels_up) {
    const char *off = getenv("GL_UPDATER");
    char tmp[MAX_PATH], script[2 * MAX_PATH], exe[MAX_PATH], dir[MAX_PATH], cmd[8 * MAX_PATH];
    FILE *f;
    char *slash;
    STARTUPINFOA si;
    PROCESS_INFORMATION pi;
    if (off && strcmp(off, "0") == 0) return;
    if (!GetTempPathA(sizeof tmp, tmp)) return;
    snprintf(script, sizeof script, "%sgl-update-%s.ps1", tmp, app_id);
    f = fopen(script, "wb");
    if (!f) return;
    fputs(gl_updater_ps1, f);
    fclose(f);
    if (!GetModuleFileNameA(NULL, exe, sizeof exe)) return;
    strcpy(dir, exe);
    slash = strrchr(dir, '\\');
    if (slash) *slash = 0;
    while (levels_up-- > 0 && (slash = strrchr(dir, '\\')) != NULL) *slash = 0;
    snprintf(cmd, sizeof cmd,
             "powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass -WindowStyle Hidden -File \"%s\" "
             "\"%s\" \"%s\" \"%s\" \"%s\" \"%s\" %lu",
             script, gl_updater_base(), app_id, current_version, GL_UPDATER_WIN_TARGET, dir, (unsigned long)GetCurrentProcessId());
    memset(&si, 0, sizeof si);
    si.cb = sizeof si;
    si.dwFlags = STARTF_USESHOWWINDOW;
    si.wShowWindow = SW_HIDE;
    if (CreateProcessA(NULL, cmd, NULL, NULL, FALSE, CREATE_NO_WINDOW | DETACHED_PROCESS, NULL, NULL, &si, &pi)) {
        CloseHandle(pi.hThread);
        CloseHandle(pi.hProcess);
    }
}
void gl_updater_start(const char *app_id, const char *current_version) {
    gl_updater_start_up(app_id, current_version, 0);
}
#elif defined(__linux__) && !defined(__ANDROID__)
void gl_updater_start_up(const char *app_id, const char *current_version, int levels_up) {
    const char *off = getenv("GL_UPDATER");
    const char *appimage = getenv("APPIMAGE");
    const char *rt = getenv("XDG_RUNTIME_DIR");
    char script[1024], root[4096], pid[32], target_buf[64];
    const char *target;
    FILE *f;
    pid_t child;
    if (off && strcmp(off, "0") == 0) return;
    if (getenv("FLATPAK_ID")) return; /* Flatpak se atualiza pelo próprio flatpak */
#if defined(__aarch64__)
    target = "linux-aarch64";
#elif defined(__i386__)
    target = "linux-x86";
#else
    target = "linux-x86_64";
#endif
    if (appimage && *appimage) {
        /* AppImage tem alvo próprio no desktop.json (ex.: linux-x86_64-appimage) */
        snprintf(target_buf, sizeof target_buf, "%s-appimage", target);
        target = target_buf;
        snprintf(root, sizeof root, "%s", appimage);
    } else {
        ssize_t n = readlink("/proc/self/exe", root, sizeof root - 1);
        char *slash;
        if (n <= 0) return;
        root[n] = 0;
        slash = strrchr(root, '/');
        if (slash) *slash = 0;
        while (levels_up-- > 0 && (slash = strrchr(root, '/')) != NULL && slash != root) *slash = 0;
        if (access(root, W_OK) != 0) return; /* instalado pelo sistema (/usr): quem atualiza é o pacote */
    }
    snprintf(script, sizeof script, "%s/gl-update-%s.sh", (rt && *rt) ? rt : "/tmp", app_id);
    f = fopen(script, "wb");
    if (!f) return;
    fputs(gl_updater_sh, f);
    fclose(f);
    snprintf(pid, sizeof pid, "%ld", (long)getpid());
    child = fork();
    if (child == 0) {
        /* neto desacoplado: o app não espera nem herda zumbi */
        if (fork() == 0) {
            setsid();
            execl("/bin/sh", "sh", script, gl_updater_base(), app_id, current_version, target, root, pid, (char *)NULL);
            _exit(0);
        }
        _exit(0);
    } else if (child > 0) {
        waitpid(child, NULL, 0);
    }
}
void gl_updater_start(const char *app_id, const char *current_version) {
    gl_updater_start_up(app_id, current_version, 0);
}
#else
void gl_updater_start_up(const char *app_id, const char *current_version, int levels_up) {
    (void)app_id;
    (void)current_version;
    (void)levels_up;
}
void gl_updater_start(const char *app_id, const char *current_version) {
    (void)app_id;
    (void)current_version;
}
#endif

#ifdef __cplusplus
}
#endif
#endif /* GL_UPDATER_IMPLEMENTATION */
