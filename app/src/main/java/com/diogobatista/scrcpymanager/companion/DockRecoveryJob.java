package com.diogobatista.scrcpymanager.companion;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.system.ErrnoException;
import android.system.OsConstants;
import android.util.Log;

import androidx.annotation.RequiresApi;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class DockRecoveryJob extends JobService {
    private static final String TAG = "ScrcpyDockRecovery";
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private JobParameters current;
    private Future<?> task;

    @Override public boolean onStartJob(JobParameters params) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false;
        String token = DockAdbRecovery.token(this);
        if (token.isEmpty()) return false;
        current = params;
        task = worker.submit(() -> runCheck(params, token));
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) {
        cancelCurrent();
        return !DockAdbRecovery.token(this).isEmpty();
    }

    @Override public void onDestroy() {
        cancelCurrent();
        worker.shutdownNow();
        super.onDestroy();
    }

    private void cancelCurrent() {
        current = null;
        if (task != null) task.cancel(true);
        task = null;
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private void runCheck(JobParameters params, String token) {
        DockRecoveryCheck.Result result;
        try {
            result = DockRecoveryCheck.recover(() -> hasEthernet(params.getNetwork()), DockRecoveryJob::probe,
                    () -> DockAdbRecovery.requestStart(this, token), () -> Thread.sleep(1000), 25);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            return;
        } catch (RuntimeException error) {
            Log.w(TAG, "Dock ADB recovery request failed", error);
            result = DockRecoveryCheck.Result.REQUEST_FAILED;
        }
        DockRecoveryCheck.Result outcome = result;
        main.post(() -> {
            if (current != params) return;
            current = null;
            task = null;
            boolean stillEnabled = token.equals(DockAdbRecovery.token(this));
            if (stillEnabled) DockAdbRecovery.record(this, outcome);
            jobFinished(params, stillEnabled && outcome == DockRecoveryCheck.Result.WAITING_FOR_DOCK);
        });
    }

    private boolean hasEthernet(Network network) {
        if (network == null) return false;
        NetworkCapabilities networkState = getSystemService(ConnectivityManager.class).getNetworkCapabilities(network);
        return networkState != null && networkState.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                && networkState.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN);
    }

    private static DockRecoveryCheck.Port probe() {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("127.0.0.1", 5555), 500);
            return DockRecoveryCheck.Port.OPEN;
        } catch (IOException error) {
            Throwable cause = error.getCause();
            if (cause instanceof ErrnoException && ((ErrnoException) cause).errno == OsConstants.ECONNREFUSED)
                return DockRecoveryCheck.Port.CLOSED;
            return DockRecoveryCheck.Port.UNKNOWN;
        } catch (SecurityException denied) {
            return DockRecoveryCheck.Port.UNKNOWN;
        }
    }
}
