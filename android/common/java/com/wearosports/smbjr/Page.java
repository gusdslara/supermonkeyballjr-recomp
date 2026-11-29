package com.wearosports.smbjr;

import java.util.HashMap;
import java.util.Map;

/**
 * Upload page served by {@link RomInbox} to the phone/PC on the same Wi-Fi as the watch (or on
 * the watch's own network). Game name, accepted files and accent color come from
 * {@link RomInboxConfig}. Several files can go in one batch (e.g. .bin + .cue, or two discs).
 * Also holds the watch-side texts. Shared across every Wear OS port; keep the copies identical
 * except for the package.
 */
final class Page {

    private Page() {}

    private static final Map<String, Map<String, String>> T = new HashMap<>();

    private static void lang(String code, String... kv) {
        Map<String, String> m = new HashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) m.put(kv[i], kv[i + 1]);
        T.put(code, m);
    }

    static {
        lang("pt",
                "title", "Enviar para o relógio",
                "pick", "Escolher arquivo",
                "pickMany", "Escolher arquivos",
                "drop", "ou arraste para cá",
                "privacy", "O arquivo vai direto para o relógio pela rede local. Nada passa pela internet e nada fica guardado fora do relógio.",
                "sending", "Enviando",
                "keep", "Mantenha esta página aberta até terminar.",
                "busy", "O relógio já está recebendo outro arquivo.",
                "notRom", "Esse arquivo não é aceito por este jogo.",
                "wrongGame", "Essa ROM é de outro jogo.",
                "isoNotRaw", "Imagem .iso não tem os setores completos do CD. Envie .bin + .cue ou .chd.",
                "cueAlone", "O .cue sozinho não tem o jogo: envie junto o .bin.",
                "chdFail", "Não foi possível abrir esse .chd. Envie o .bin + .cue.",
                "chdUnsupported", "Este relógio não converte .chd. Envie o .bin + .cue.",
                "needDisc1", "Falta o Disco 1. Envie o Disco 1 (o Disco 2 é opcional).",
                "headered", "ROM com cabeçalho ou de outra versão. Use a ROM original (USA).",
                "installing", "Preparando o jogo",
                "okGame", "Pronto! O jogo está abrindo no relógio.",
                "cut", "O envio foi interrompido. Tente de novo.",
                "resume", "Conexão oscilou. Retomando de onde parou...",
                "noSpace", "Não há espaço livre suficiente no relógio.",
                "noWifi", "Sem Wi-Fi. Toque para usar a rede do relógio.",
                "noPort", "Não foi possível abrir o servidor.",
                "lost", "Conexão com o relógio perdida. Confira se ele continua na tela do QR e na mesma rede.",
                "again", "Enviar outro arquivo",
                "viaWifi", "Recebendo pelo Wi-Fi",
                "viaBt", "Recebendo pelo Bluetooth",
                "hotspotStarting", "Criando a rede do relógio...",
                "hotspotFail", "Sem rede própria aqui. Use o app do celular ou o roteador do celular.",
                "checkWatch", "O relógio encerrou a conexão. Confira a tela dele: se o jogo abriu, deu certo.",
                "files", "arquivos",
                "skipped", "ignorado");
        lang("en",
                "title", "Send to your watch",
                "pick", "Choose file",
                "pickMany", "Choose files",
                "drop", "or drop them here",
                "privacy", "The file goes straight to the watch over the local network. Nothing goes through the internet and nothing is kept outside the watch.",
                "sending", "Sending",
                "keep", "Keep this page open until it finishes.",
                "busy", "The watch is already receiving another file.",
                "notRom", "This game does not accept that file.",
                "wrongGame", "That ROM is from another game.",
                "isoNotRaw", "An .iso image lacks the full CD sectors. Send .bin + .cue or .chd.",
                "cueAlone", "The .cue alone has no game data: send the .bin with it.",
                "chdFail", "Could not open that .chd. Send the .bin + .cue.",
                "chdUnsupported", "This watch cannot convert .chd. Send the .bin + .cue.",
                "needDisc1", "Disc 1 is missing. Send Disc 1 (Disc 2 is optional).",
                "headered", "Headered or different ROM version. Use the original (USA) ROM.",
                "installing", "Preparing the game",
                "okGame", "Done! The game is opening on the watch.",
                "cut", "The upload was interrupted. Try again.",
                "resume", "Connection dropped. Resuming where it stopped...",
                "noSpace", "Not enough free space on the watch.",
                "noWifi", "No Wi-Fi. Tap to use the watch network.",
                "noPort", "Could not start the server.",
                "lost", "Lost the connection to the watch. Check it is still on the QR screen and on the same network.",
                "again", "Send another file",
                "viaWifi", "Receiving over Wi-Fi",
                "viaBt", "Receiving over Bluetooth",
                "hotspotStarting", "Starting the watch network...",
                "hotspotFail", "No own network here. Use the phone app or your phone's hotspot.",
                "checkWatch", "The watch closed the connection. Check its screen: if the game opened, it worked.",
                "files", "files",
                "skipped", "skipped");
    }

    static String t(String lang, String key) {
        Map<String, String> m = T.get(lang);
        String v = m != null ? m.get(key) : null;
        if (v == null) {
            Map<String, String> en = T.get("en");
            v = en != null ? en.get(key) : null;
        }
        return v != null ? v : key;
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String js(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("</", "<\\/") + "\"";
    }

    private static String hex(int argb) {
        return String.format("#%06x", argb & 0xFFFFFF);
    }

    static String html(String lang) {
        String l = T.containsKey(lang) ? lang : "en";
        String accent = hex(RomInboxConfig.ACCENT);
        boolean multi = RomInboxConfig.MULTI;
        return "<!doctype html><html lang=\"" + l + "\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<meta name=\"color-scheme\" content=\"dark light\">"
                + "<title>" + esc(RomInboxConfig.GAME) + "</title><style>"
                + ":root{--bg:#0e0e10;--fg:#f2f2f3;--muted:#a3a3ab;--line:#2a2a30;--card:#18181c;"
                + "--accent:" + accent + ";--ok:#3ccf6e;--err:#ff6b5e;--eyebrow:var(--accent);--r:14px}"
                + "@media (prefers-color-scheme:light){:root{--bg:#f6f6f7;--fg:#141416;--muted:#5c5c66;"
                + "--line:#dcdce0;--card:#fff;--ok:#16853f;--err:#c42b1c;--eyebrow:#5c5c66}}"
                + "*{box-sizing:border-box}"
                + "body{margin:0;min-height:100vh;background:var(--bg);color:var(--fg);"
                + "font:16px/1.5 system-ui,-apple-system,'Segoe UI',Roboto,sans-serif;display:flex;justify-content:center}"
                + "main{width:100%;max-width:460px;padding:32px 16px}"
                + ".eyebrow{margin:0;font-size:13px;font-weight:600;letter-spacing:.08em;text-transform:uppercase;color:var(--eyebrow)}"
                + "h1{margin:4px 0 8px;font-size:26px;line-height:1.2}"
                + "p{margin:0;color:var(--muted)}"
                + ".drop{margin:24px 0 16px;padding:24px 16px;border:2px dashed var(--line);border-radius:var(--r);"
                + "background:var(--card);text-align:center;transition:border-color .15s,background .15s}"
                + ".drop.over{border-color:var(--accent)}"
                + ".btn{display:inline-flex;align-items:center;justify-content:center;gap:8px;min-height:48px;width:100%;"
                + "padding:12px 20px;border:0;border-radius:12px;background:var(--accent);color:#111;font:inherit;"
                + "font-weight:700;cursor:pointer;transition:transform .1s,filter .15s}"
                + ".btn:hover{filter:brightness(1.08)}.btn:active{transform:scale(.98)}"
                + ".btn:focus-visible{outline:3px solid var(--fg);outline-offset:3px}"
                + ".btn[aria-disabled=true]{opacity:.45;cursor:not-allowed}"
                + ".btn svg{width:20px;height:20px}"
                + ".sub{margin-top:10px;font-size:14px}"
                + "input[type=file]{position:absolute;width:1px;height:1px;opacity:0}"
                + "ul{list-style:none;margin:14px 0 0;padding:0;text-align:left;font-size:14px}"
                + "li{display:flex;justify-content:space-between;gap:12px;padding:6px 0;border-top:1px solid var(--line);word-break:break-all}"
                + "li span:last-child{flex:none;color:var(--muted);font-variant-numeric:tabular-nums}"
                + "li.skip{opacity:.5}"
                + ".bar{height:8px;margin-top:14px;border-radius:4px;background:var(--line);overflow:hidden;display:none}"
                + ".bar div{height:100%;width:0;background:var(--accent);transition:width .2s}"
                + ".bar.wait div{width:35%!important;animation:w 1.1s ease-in-out infinite alternate}"
                + "@keyframes w{from{transform:translateX(-10%)}to{transform:translateX(200%)}}"
                + "#msg{min-height:1.5em;margin-top:12px;font-weight:600}"
                + ".ok{color:var(--ok)}.err{color:var(--err)}"
                + ".note{margin-top:28px;padding-top:16px;border-top:1px solid var(--line);font-size:14px}"
                + "@media (prefers-reduced-motion:reduce){*{transition:none!important;animation:none!important}}"
                + "</style></head><body><main>"
                + "<p class=\"eyebrow\">" + esc(RomInboxConfig.GAME) + "</p>"
                + "<h1>" + esc(t(l, "title")) + "</h1>"
                + "<p>" + esc(RomInboxConfig.hint(l)) + "</p>"
                + "<div class=\"drop\" id=\"d\">"
                + "<label class=\"btn\" id=\"pick\" tabindex=\"0\" role=\"button\">"
                + "<svg viewBox=\"0 0 24 24\" fill=\"none\" stroke=\"currentColor\" stroke-width=\"2\" "
                + "stroke-linecap=\"round\" stroke-linejoin=\"round\" aria-hidden=\"true\">"
                + "<path d=\"M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4\"/><polyline points=\"17 8 12 3 7 8\"/>"
                + "<line x1=\"12\" x2=\"12\" y1=\"3\" y2=\"15\"/></svg>"
                + "<span>" + esc(t(l, multi ? "pickMany" : "pick")) + "</span>"
                + "<input id=\"f\" type=\"file\"" + (multi ? " multiple" : "")
                + " accept=\"" + esc(RomInboxConfig.ACCEPT) + "\"></label>"
                + "<p class=\"sub\">" + esc(t(l, "drop")) + "</p>"
                + "<ul id=\"fl\"></ul>"
                + "<div class=\"bar\" id=\"b\" role=\"progressbar\" aria-valuemin=\"0\" aria-valuemax=\"100\"><div id=\"p\"></div></div>"
                + "<div id=\"msg\" role=\"status\" aria-live=\"polite\"></div></div>"
                + "<p class=\"note\">" + esc(t(l, "privacy")) + "</p>"
                + "<script>(function(){"
                + "var S=" + js(t(l, "sending")) + ",K=" + js(t(l, "keep")) + ",C=" + js(t(l, "cut"))
                + ",L=" + js(t(l, "lost")) + ",RT=" + js(t(l, "resume")) + ",A=" + js(t(l, "again")) + ",P=" + js(t(l, multi ? "pickMany" : "pick"))
                + ",W=" + js(t(l, "checkWatch")) + ",I=" + js(t(l, "installing")) + ",N=" + js(t(l, "notRom")) + ",SK=" + js(t(l, "skipped"))
                + ",MULTI=" + multi + ",ACC=" + js(RomInboxConfig.ACCEPT.toLowerCase(java.util.Locale.ROOT)) + ";"
                + "var exts=ACC.split(',').map(function(s){return s.trim()}).filter(function(s){return s.charAt(0)==='.'});"
                + "var f=document.getElementById('f'),d=document.getElementById('d'),pk=document.getElementById('pick'),"
                + "m=document.getElementById('msg'),b=document.getElementById('b'),p=document.getElementById('p'),"
                + "fl=document.getElementById('fl'),lbl=pk.querySelector('span'),busy=false;"
                + "function size(n){return n>=1073741824?(n/1073741824).toFixed(2)+' GB':n>1048576?(n/1048576).toFixed(1)+' MB':Math.max(1,Math.round(n/1024))+' KB';}"
                + "function okExt(n){n=n.toLowerCase();if(!exts.length)return true;for(var i=0;i<exts.length;i++)if(n.slice(-exts[i].length)===exts[i])return true;return false;}"
                + "function set(k){p.style.width=k+'%';b.setAttribute('aria-valuenow',k);}"
                + "function lock(on){busy=on;if(on)pk.setAttribute('aria-disabled','true');else pk.removeAttribute('aria-disabled');}"
                + "function done(ok,t){lock(false);b.classList.remove('wait');m.className=ok?'ok':'err';m.textContent=t;set(ok?100:0);lbl.textContent=ok?A:P;}"
                + "function list(all,use){fl.innerHTML='';all.forEach(function(x){var li=document.createElement('li');"
                + "if(use.indexOf(x)<0)li.className='skip';var a=document.createElement('span');a.textContent=x.name;"
                + "var s=document.createElement('span');s.textContent=use.indexOf(x)<0?SK:size(x.size);li.appendChild(a);li.appendChild(s);fl.appendChild(li);});}"
                + "var fails=0;function poll(){var x=new XMLHttpRequest();x.open('GET','/status?t='+Date.now());x.timeout=8000;"
                + "x.onload=function(){fails=0;var r;try{r=JSON.parse(x.responseText)}catch(e){r={}}"
                + "if(r.state==='done')done(true,r.msg);else if(r.state==='error')done(false,r.msg||N);"
                + "else{if(r.state==='installing'){b.classList.toggle('wait',!r.pct);if(r.pct)set(r.pct);m.className='';m.textContent=r.msg||I;}setTimeout(poll,800);}};"
                + "x.onerror=x.ontimeout=function(){if(++fails>=6){done(false,W);return;}setTimeout(poll,1500);};x.send();}"
                + "function sendAll(all){if(busy||!all.length)return;"
                + "var use=all.filter(function(x){return okExt(x.name)});if(!MULTI)use=use.slice(0,1);"
                + "list(all,use);if(!use.length){done(false,N);return;}"
                + "use.sort(function(a,c){return a.name<c.name?-1:1});"
                + "var total=use.reduce(function(s,x){return s+x.size},0),batch=Date.now().toString(36)+Math.random().toString(36).slice(2,6),off=0,i=0;"
                + "lock(true);m.className='';m.textContent=S+'... '+K;b.style.display='block';set(0);"
                // Resumable: a cut upload asks the watch how much it has (/have) and continues from
                // there, retrying for a while (Wi-Fi blip, watch or phone screen off).
                + "var tries=0,E=encodeURIComponent;"
                + "(function next(pos){var file=use[i],last=i===use.length-1,x=new XMLHttpRequest(),lastP=Date.now(),gone=false;"
                + "x.open('POST','/upload?name='+E(file.name)+'&batch='+batch+'&last='+(last?1:0)+'&offset='+off+'&total='+total+'&size='+file.size+'&pos='+pos);"
                + "var wd=setInterval(function(){if(Date.now()-lastP>20000){x.abort();}},2000);"
                + "function again(){if(gone)return;gone=true;clearInterval(wd);if(++tries>30){done(false,L);return;}m.className='';m.textContent=RT;"
                + "setTimeout(function ask(){var h=new XMLHttpRequest();h.open('GET','/have?batch='+batch+'&name='+E(file.name)+'&t='+Date.now());h.timeout=8000;"
                + "h.onload=function(){var r;try{r=JSON.parse(h.responseText)}catch(e){r={}}next(r.have||0);};"
                + "h.onerror=h.ontimeout=function(){if(++tries>30){done(false,L);return;}setTimeout(ask,Math.min(5000,500*tries));};h.send();},Math.min(5000,500*tries));}"
                + "x.upload.onprogress=function(e){lastP=Date.now();if(e.lengthComputable){var k=Math.min(99,Math.floor((off+pos+e.loaded)*100/total));set(k);m.textContent=S+' '+k+'%. '+K;}};"
                + "x.onload=function(){clearInterval(wd);var r;try{r=JSON.parse(x.responseText)}catch(e){r={ok:false,msg:C}}"
                + "if(!r.ok){if(r.retry){again();return;}done(false,r.msg||C);return;}tries=0;off+=file.size;i++;"
                + "if(!last){next(0);return;}if(r.pending){m.className='';m.textContent=r.msg||I;b.classList.add('wait');poll();}else done(true,r.msg);};"
                + "x.onerror=x.ontimeout=x.onabort=again;x.send(pos?file.slice(pos):file);})(0);}"
                + "f.onchange=function(){sendAll([].slice.call(this.files));this.value='';};"
                + "pk.onkeydown=function(e){if(e.key==='Enter'||e.key===' '){e.preventDefault();if(!busy)f.click();}};"
                + "pk.onclick=function(e){if(busy)e.preventDefault();};"
                + "['dragenter','dragover'].forEach(function(t){d.addEventListener(t,function(e){e.preventDefault();d.classList.add('over');});});"
                + "['dragleave','drop'].forEach(function(t){d.addEventListener(t,function(e){e.preventDefault();d.classList.remove('over');});});"
                + "d.addEventListener('drop',function(e){if(e.dataTransfer.files.length)sendAll([].slice.call(e.dataTransfer.files));});"
                + "})();</script></main></body></html>";
    }
}
