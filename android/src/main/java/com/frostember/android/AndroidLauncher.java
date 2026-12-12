package com.frostember.android;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.widget.ScrollView;
import android.widget.TextView;
import com.badlogic.gdx.backends.android.AndroidApplication;
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration;
import com.frostember.game.FrostEmberGame;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

/**
 * Native Android launcher wrapping libGDX OpenGL ES hardware surface,
 * with defensive on-screen fatal error reporting so crashes never vanish silently.
 */
public class AndroidLauncher extends AndroidApplication implements FrostEmberGame.PlatformBridge {
    private Vibrator vibrator;
    private volatile boolean showingError = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            showFatalError(formatStack(thread.getName(), throwable));
        });

        super.onCreate(savedInstanceState);
        vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);

        try {
            AndroidApplicationConfiguration config = new AndroidApplicationConfiguration();
            config.useAccelerometer = false;
            config.useCompass = false;
            config.useGyroscope = false;
            config.useWakelock = true;
            config.useImmersiveMode = true;
            config.r = 8;
            config.g = 8;
            config.b = 8;
            config.a = 8;
            config.depth = 16;
            config.numSamples = 2;

            initialize(new FrostEmberGame(this), config);
        } catch (Throwable t) {
            showFatalError(formatStack("onCreate", t));
        }
    }

    @Override
    public void vibrate(int millis) {
        if (vibrator == null || !vibrator.hasVibrator()) return;
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                vibrator.vibrate(VibrationEffect.createOneShot(millis, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                vibrator.vibrate(millis);
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public String getLocalIpHint() {
        try {
            for (NetworkInterface nif : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!nif.isUp() || nif.isLoopback()) continue;
                for (InetAddress addr : Collections.list(nif.getInetAddresses())) {
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                        return addr.getHostAddress();
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return "127.0.0.1";
    }

    @Override
    public void showFatalError(final String trace) {
        try {
            File out = new File(getFilesDir(), "last_crash.txt");
            try (FileOutputStream fos = new FileOutputStream(out)) {
                fos.write(trace.getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {
        }

        if (showingError) return;
        showingError = true;

        new Handler(Looper.getMainLooper()).post(() -> {
            try {
                TextView tv = new TextView(AndroidLauncher.this);
                tv.setText(trace);
                tv.setTextSize(11f);
                tv.setTextColor(Color.WHITE);
                tv.setBackgroundColor(Color.rgb(18, 22, 34));
                tv.setPadding(24, 24, 24, 24);
                tv.setTextIsSelectable(true);

                ScrollView sv = new ScrollView(AndroidLauncher.this);
                sv.addView(tv);

                new AlertDialog.Builder(AndroidLauncher.this)
                    .setTitle("Frost & Ember Error Report")
                    .setView(sv)
                    .setCancelable(false)
                    .setPositiveButton("Copy Log", (d, w) -> {
                        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) {
                            cm.setPrimaryClip(ClipData.newPlainText("FrostAndEmberCrash", trace));
                        }
                    })
                    .setNegativeButton("Close", (d, w) -> finish())
                    .show();
            } catch (Exception ignored) {
            }
        });
    }

    private static String formatStack(String where, Throwable t) {
        StringWriter sw = new StringWriter();
        sw.append("Thread/Stage: ").append(where).append('\n');
        t.printStackTrace(new PrintWriter(sw));
        return sw.toString();
    }
}
