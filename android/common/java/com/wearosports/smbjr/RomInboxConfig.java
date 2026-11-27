package com.wearosports.smbjr;

import java.io.File;
import java.util.List;
import java.util.Locale;

/**
 * Game specific rules for the ROM transfer (Wi-Fi, watch network or Bluetooth): the player's own
 * Super Monkey Ball Jr. .gba, dropped as wifi-upload.gba and imported by {@link LauncherActivity}.
 */
final class RomInboxConfig {
    private RomInboxConfig() {}

    static final String GAME = "Super Recomp Ball Jr.";
    static final int ACCENT = 0xFFFAC72E;
    static final String ACCEPT = ".gba,.agb,.bin,application/octet-stream";
    static final long MAX_UPLOAD = 32L << 20;
    static final boolean MULTI = false;

    static String hint(String lang) {
        return "pt".equals(lang)
                ? "Envie a ROM .gba do seu cartucho de Super Monkey Ball Jr. (USA). Arquivos .zip não funcionam: descompacte antes."
                : "Send the .gba ROM dumped from your Super Monkey Ball Jr. (USA) cartridge. .zip files do not work: extract it first.";
    }

    private static boolean archive(String n) {
        return n.endsWith(".zip") || n.endsWith(".7z") || n.endsWith(".rar");
    }

    static boolean wants(String name, long size) {
        String n = name == null ? "" : name.toLowerCase(Locale.ROOT);
        return size >= 0xC0 && size <= MAX_UPLOAD && !archive(n);
    }

    static String refuseKey(String name, long size) { return "notRom"; }

    static long extraSpace(String name, long size) { return 0; }

    static File install(List<File> staged, File targetDir, RomInbox.Progress p) throws RomInbox.Refused {
        if (staged.isEmpty()) throw new RomInbox.Refused("notRom");
        File f = staged.get(0);
        String header = RomStore.readHeader(f);
        if (header == null) throw new RomInbox.Refused("notRom");
        if (!RomStore.isSmbJr(header)) throw new RomInbox.Refused("wrongGame");
        File dest = new File(targetDir, "wifi-upload.gba");
        dest.delete();
        if (!f.renameTo(dest)) throw new RomInbox.Refused("cut");
        return dest;
    }
}
