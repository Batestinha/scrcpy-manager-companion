package com.diogobatista.scrcpymanager.companion;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ActivityInfo;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Build;

final class DockAdbRecovery {
    private static final int JOB_ID = 5555;
    private static final String TOKEN = "shizuku_intent_token";
    private static final String STATUS = "dock_recovery_status";
    private static final String SHIZUKU = "moe.shizuku.privileged.api";
    private static final ComponentName START_RECEIVER = new ComponentName(SHIZUKU,
            "moe.shizuku.manager.receiver.ManualStartReceiver");
    private static final byte[] SHIZUKU_NEXT_CERTIFICATE = decodeSha256(
            "06360bb800d1a117c3a22c91a58e638bcd37281cb4d644fcfac5d7238c654293");

    private DockAdbRecovery() {}

    private static SharedPreferences settings(Context context) {
        return context.getSharedPreferences("dock_adb_recovery", Context.MODE_PRIVATE);
    }

    static String token(Context context) {
        return settings(context).getString(TOKEN, "");
    }

    static void enable(Context context, String token) {
        settings(context).edit().putString(TOKEN, token).apply();
        schedule(context);
    }

    static void disable(Context context) {
        settings(context).edit().clear().apply();
        context.getSystemService(JobScheduler.class).cancel(JOB_ID);
    }

    static int status(Context context) {
        if (token(context).isEmpty()) return R.string.dock_recovery_disabled;
        String result = settings(context).getString(STATUS, "");
        switch (result) {
            case "LISTENING": return R.string.dock_recovery_listening;
            case "PROBE_FAILED": return R.string.dock_recovery_probe_failed;
            case "REQUEST_FAILED": return R.string.dock_recovery_request_failed;
            case "REQUESTED": return R.string.dock_recovery_requested;
            case "SCHEDULE_FAILED": return R.string.dock_recovery_schedule_failed;
            default: return R.string.dock_recovery_waiting;
        }
    }

    static void record(Context context, DockRecoveryCheck.Result status) {
        settings(context).edit().putString(STATUS, status.name()).apply();
    }

    static void schedule(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || token(context).isEmpty()) return;
        NetworkRequest wired = new NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .build();
        JobInfo job = new JobInfo.Builder(JOB_ID, new ComponentName(context, DockRecoveryJob.class))
                .setRequiredNetwork(wired)
                .build();
        int result = context.getSystemService(JobScheduler.class).schedule(job);
        record(context, result == JobScheduler.RESULT_SUCCESS
                ? DockRecoveryCheck.Result.WAITING_FOR_DOCK : DockRecoveryCheck.Result.SCHEDULE_FAILED);
    }

    static boolean hasTrustedStarter(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false;
        PackageManager packages = context.getPackageManager();
        if (!packages.hasSigningCertificate(SHIZUKU, SHIZUKU_NEXT_CERTIFICATE,
                PackageManager.CERT_INPUT_SHA256)) return false;
        try {
            ActivityInfo receiver = packages.getReceiverInfo(START_RECEIVER, 0);
            return receiver.enabled && receiver.exported && receiver.applicationInfo.enabled;
        } catch (PackageManager.NameNotFoundException ignored) {
            return false;
        }
    }

    static boolean requestStart(Context context, String token) {
        if (token.isEmpty() || !token.equals(token(context)) || !hasTrustedStarter(context)) return false;
        Intent start = new Intent(SHIZUKU + ".START").setComponent(START_RECEIVER).putExtra("auth", token);
        context.sendBroadcast(start);
        return true;
    }

    private static byte[] decodeSha256(String hex) {
        byte[] value = new byte[32];
        for (int i = 0; i < value.length; i++)
            value[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        return value;
    }
}
