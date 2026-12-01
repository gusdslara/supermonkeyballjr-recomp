package pro.gustavolara.apps;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;
import android.util.Log;

/** Resultado do PackageInstaller, aviso pós-atualização e reagendamento após boot. */
public final class UpdateReceiver extends BroadcastReceiver {
    static final String ACTION_STATUS = "pro.gustavolara.apps.INSTALL_STATUS";

    @SuppressWarnings("deprecation")
    @Override public void onReceive(Context c, Intent i) {
        String action = i.getAction();
        if (action == null) return;
        switch (action) {
            case ACTION_STATUS: {
                int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
                String version = i.getStringExtra("version");
                if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                    Intent confirm = Build.VERSION.SDK_INT >= 33
                            ? i.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class)
                            : (Intent) i.getParcelableExtra(Intent.EXTRA_INTENT);
                    AppUpdater.onPendingUserAction(c, confirm, version == null ? "" : version);
                } else if (status != PackageInstaller.STATUS_SUCCESS) {
                    Log.w(AppUpdater.TAG, "instalação falhou: " + status + " " + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
                }
                break;
            }
            case Intent.ACTION_MY_PACKAGE_REPLACED: {
                AppUpdater.cleanup(c);
                if (!AppUpdater.isEnabled(c)) break;
                AppUpdater.schedule(c);
                String name = AppUpdater.prefs(c).getString("pending_name", null);
                if (name != null) {
                    String notes = AppUpdater.prefs(c).getString("pending_notes", "");
                    AppUpdater.prefs(c).edit().remove("pending_name").remove("pending_notes").apply();
                    Intent open = c.getPackageManager().getLaunchIntentForPackage(c.getPackageName());
                    if (open == null) open = new Intent();
                    open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    AppUpdater.notify(c, AppUpdater.NOTIF_UPDATE, AppUpdater.CH_UPDATES, true,
                            AppUpdater.appLabel(c) + " atualizado para " + name,
                            notes == null || notes.isEmpty() ? "Toque para abrir." : notes,
                            PendingIntent.getActivity(c, 4, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
                }
                break;
            }
            case Intent.ACTION_BOOT_COMPLETED:
                if (AppUpdater.isEnabled(c)) AppUpdater.schedule(c);
                break;
            default:
                break;
        }
    }
}
