package com.lexiang.probe;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.lang.reflect.Method;
import java.nio.charset.Charset;
import java.util.List;

/**
 * TV-side metadata probe, run through `app_process` from the phone app:
 *
 *   CLASSPATH=/data/local/tmp/lxprobe.dex app_process /system/bin com.lexiang.probe.Probe
 *
 * `pm dump` only exposes labelRes/icon resource IDs, so the only reliable way to get the
 * real application label and launcher icon is to ask PackageManager itself. Shell uid is
 * allowed to read package metadata, so no permissions or root are required.
 *
 * Output, one line per package:
 *   LXVER|1|<count>
 *   LX1|<pkg>|<label-base64>|<icon-png-base64>
 *   LXEND
 *
 * Any failure prints LXERR|<message> and the phone app falls back to package names.
 */
public final class Probe {

    private static final int ICON_SIZE = 64;

    public static void main(String[] args) {
        try {
            run();
        } catch (Throwable t) {
            System.out.println("LXERR|" + b64(t.getClass().getName() + ": " + String.valueOf(t.getMessage())));
            t.printStackTrace(System.err);
        }
    }

    private static void run() throws Exception {
        // ActivityThread's constructor builds a Handler, so the main thread needs a Looper.
        Class<?> looper = Class.forName("android.os.Looper");
        looper.getMethod("prepareMainLooper").invoke(null);
        Class<?> at = Class.forName("android.app.ActivityThread");
        Object thread = at.getMethod("systemMain").invoke(null);
        Object ctxObj = at.getMethod("getSystemContext").invoke(thread);
        Context ctx = (Context) ctxObj;
        PackageManager pm = ctx.getPackageManager();

        List<PackageInfo> packages = pm.getInstalledPackages(0);
        StringBuilder sb = new StringBuilder(1 << 16);
        sb.append("LXVER|1|").append(packages.size()).append('\n');
        for (PackageInfo pi : packages) {
            String pkg = pi.packageName;
            String label = pkg;
            String icon = "";
            try {
                ApplicationInfo ai = pi.applicationInfo;
                CharSequence l = pm.getApplicationLabel(ai);
                if (l != null && l.length() > 0) label = l.toString();
            } catch (Throwable ignored) {
            }
            try {
                Drawable d = pm.getApplicationIcon(pkg);
                if (d != null) {
                    Bitmap b = Bitmap.createBitmap(ICON_SIZE, ICON_SIZE, Bitmap.Config.ARGB_8888);
                    Canvas c = new Canvas(b);
                    d.setBounds(0, 0, ICON_SIZE, ICON_SIZE);
                    d.draw(c);
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    b.compress(Bitmap.CompressFormat.PNG, 90, bos);
                    icon = Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP);
                    b.recycle();
                }
            } catch (Throwable ignored) {
            }
            sb.append("LX1|").append(pkg).append('|')
              .append(b64(label)).append('|').append(icon).append('\n');
        }
        System.out.print(sb);
        System.out.flush();
        System.out.println("LXEND");
    }

    private static String b64(String s) {
        return Base64.encodeToString(s.getBytes(Charset.forName("UTF-8")), Base64.NO_WRAP);
    }
}
