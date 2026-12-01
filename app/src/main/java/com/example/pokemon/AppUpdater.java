package com.example.pokemon;

import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

final class AppUpdater {
    private static final String TAG = "PokemonUpdate";
    private static final long CHECK_INTERVAL_MS = 5 * 60 * 1000L;
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static long lastAutomaticCheck = -CHECK_INTERVAL_MS;
    private static int lastOfferedVersion;

    private final MainActivity activity;
    private final ActivityResultLauncher<Intent> installPermission;
    private boolean visible;
    private boolean closed;
    private boolean busy;
    private boolean waitingForPermission;
    private boolean returningFromPermission;
    private ReleaseSource.Release available;
    private AtomicBoolean cancellation;
    private AlertDialog dialog;
    private File pendingApk;

    AppUpdater(MainActivity activity) {
        this.activity = activity;
        installPermission = activity.registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), result -> {
                    returningFromPermission = true;
                    continueAfterPermission();
                });
    }

    void onResume() {
        visible = true;
        continueAfterPermission();
        if (pendingApk != null) {
            if (!waitingForPermission && dialog == null) requestPermission();
            return;
        }
        if (available != null) offer(false);
        check(false);
    }

    void onPause() {
        visible = false;
    }

    void onDestroy() {
        closed = true;
        if (cancellation != null) cancellation.set(true);
        if (dialog != null) dialog.dismiss();
        discardPending();
    }

    void check(boolean manual) {
        if (busy || dialog != null || pendingApk != null) return;
        long now = SystemClock.elapsedRealtime();
        if (!manual && now - lastAutomaticCheck < CHECK_INTERVAL_MS) return;
        lastAutomaticCheck = now;
        busy = true;
        WORKER.execute(() -> {
            try {
                ReleaseSource.Release latest = ReleaseSource.latest();
                long installed = ReleaseSource.installed(activity).getLongVersionCode();
                activity.runOnUiThread(() -> {
                    if (closed) return;
                    busy = false;
                    available = latest.code > installed ? latest : null;
                    if (available != null) {
                        offer(manual);
                    } else if (manual && visible) {
                        toast(R.string.update_up_to_date);
                    }
                });
            } catch (Exception error) {
                Log.w(TAG, "Could not check for an update", error);
                activity.runOnUiThread(() -> {
                    if (closed) return;
                    busy = false;
                    if (manual && visible) showFailure(R.string.update_check_failed);
                });
            }
        });
    }

    private void offer(boolean manual) {
        ReleaseSource.Release release = available;
        if (!visible || busy || dialog != null || release == null
                || (!manual && release.code == lastOfferedVersion)) return;
        lastOfferedVersion = release.code;
        show(new AlertDialog.Builder(activity)
                .setTitle(R.string.update_available)
                .setMessage(activity.getString(R.string.update_details, release.name,
                        release.size / 1_000_000d, release.message))
                .setPositiveButton(R.string.update_download, (ignored, which) -> download(release))
                .setNegativeButton(R.string.update_later, null));
    }

    private void download(ReleaseSource.Release release) {
        busy = true;
        AtomicBoolean cancelled = new AtomicBoolean();
        cancellation = cancelled;
        AlertDialog progress = new AlertDialog.Builder(activity)
                .setTitle(R.string.update_downloading)
                .setMessage(R.string.update_verifying)
                .setNegativeButton(android.R.string.cancel, (ignored, which) -> cancelled.set(true))
                .setCancelable(false)
                .show();
        dialog = progress;
        progress.setOnDismissListener(ignored -> {
            if (dialog == progress) dialog = null;
        });
        WORKER.execute(() -> {
            try {
                File apk = ReleaseSource.download(activity, release, cancelled);
                activity.runOnUiThread(() -> {
                    if (closed || cancelled.get()) {
                        apk.delete();
                        if (!closed) finishDownload(progress);
                        return;
                    }
                    finishDownload(progress);
                    pendingApk = apk;
                    if (visible) requestPermission();
                });
            } catch (Exception error) {
                if (!cancelled.get()) Log.w(TAG, "Could not obtain a verified APK", error);
                activity.runOnUiThread(() -> {
                    if (closed) return;
                    finishDownload(progress);
                    if (!cancelled.get() && visible) showFailure(R.string.update_download_failed);
                });
            }
        });
    }

    private void finishDownload(AlertDialog progress) {
        busy = false;
        cancellation = null;
        progress.dismiss();
        if (dialog == progress) dialog = null;
    }

    private void requestPermission() {
        if (activity.getPackageManager().canRequestPackageInstalls()) {
            launchInstaller();
            return;
        }
        show(new AlertDialog.Builder(activity)
                .setTitle(R.string.update_permission_title)
                .setMessage(R.string.update_permission_message)
                .setPositiveButton(R.string.update_open_settings, (ignored, which) -> {
                    try {
                        waitingForPermission = true;
                        installPermission.launch(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:" + activity.getPackageName())));
                    } catch (RuntimeException error) {
                        waitingForPermission = false;
                        discardPending();
                        showFailure(R.string.update_settings_failed);
                    }
                })
                .setNegativeButton(R.string.update_later, (ignored, which) -> discardPending())
                .setOnCancelListener(ignored -> discardPending()));
    }

    private void continueAfterPermission() {
        if (!visible || !returningFromPermission) return;
        returningFromPermission = false;
        waitingForPermission = false;
        if (pendingApk == null) return;
        if (activity.getPackageManager().canRequestPackageInstalls()) {
            launchInstaller();
        } else {
            discardPending();
        }
    }

    private void launchInstaller() {
        File apk = pendingApk;
        if (apk == null) return;
        try {
            Uri uri = FileProvider.getUriForFile(activity, activity.getPackageName() + ".updates", apk);
            Intent intent = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.setClipData(ClipData.newRawUri("Pokémon APK", uri));
            activity.startActivity(intent);
            pendingApk = null;
        } catch (RuntimeException error) {
            discardPending();
            showFailure(R.string.update_install_failed);
        }
    }

    private void discardPending() {
        if (pendingApk != null) pendingApk.delete();
        pendingApk = null;
    }

    private void showFailure(int message) {
        show(new AlertDialog.Builder(activity)
                .setTitle(R.string.update_failed)
                .setMessage(message)
                .setNegativeButton(android.R.string.ok, null)
                .setPositiveButton(R.string.update_open_releases, (ignored, which) -> {
                    try {
                        activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(ReleaseSource.DOWNLOAD_PAGE)));
                    } catch (RuntimeException error) {
                        Log.w(TAG, "Could not open GitHub Releases", error);
                    }
                }));
    }

    private void show(AlertDialog.Builder builder) {
        AlertDialog shown = builder.create();
        dialog = shown;
        shown.setOnDismissListener(ignored -> {
            if (dialog == shown) dialog = null;
        });
        shown.show();
    }

    private void toast(int message) {
        Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
    }
}
