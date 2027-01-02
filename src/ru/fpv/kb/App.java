package ru.fpv.kb;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.Insets;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.MediaStore;
import android.provider.Settings;
import android.util.Base64;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.DownloadListener;
import android.webkit.JavascriptInterface;
import android.widget.Toast;
import java.io.OutputStream;
import org.json.JSONObject;

/** Окно приложения: добавляет к исходному Main вибрацию, сохранение жетона и мост уведомлений. */
public class App extends Main implements DownloadListener {
    static final int NATIVE = 51;
    private String go = "";

    @Override public void setContentView(View v) {
        super.setContentView(v);
        w.setDownloadListener(this);
        w.addJavascriptInterface(this, "Hap");
        w.addJavascriptInterface(new Bridge(), "Ntf");
        w.getSettings().setUserAgentString("DimON_FPV/6.3 (Android WebView; ru.fpv.kb)");
        try { edge(v); } catch (Throwable t) { Push.note(this, t); }
    }

    /* ---------- экран до самых краёв ---------- */
    private volatile String ins = "0,0"; private boolean full, light;
    /** Страница рисуется и под часами, и под полоской жестов; отступы передаются ей, клавиатура сжимает окно как раньше. */
    private void edge(final View v) {
        Window n = getWindow(); n.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS); n.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        n.setBackgroundDrawable(new ColorDrawable(0xff1b2417)); w.setBackgroundColor(0xff1b2417); w.setVerticalScrollBarEnabled(false); n.setStatusBarColor(0); n.setNavigationBarColor(0);
        if (Build.VERSION.SDK_INT >= 28) { WindowManager.LayoutParams p = n.getAttributes(); p.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30 ? 3 : 1; n.setAttributes(p); }
        if (Build.VERSION.SDK_INT >= 29) { n.setNavigationBarContrastEnforced(false); n.setStatusBarContrastEnforced(false); }
        v.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() { @Override public WindowInsets onApplyWindowInsets(View x, WindowInsets i) {
            int t, b, l, r, kb;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets s = i.getInsets(WindowInsets.Type.systemBars()), c = i.getInsets(WindowInsets.Type.displayCutout()); kb = i.getInsets(WindowInsets.Type.ime()).bottom;
                t = Math.max(s.top, c.top); b = Math.max(s.bottom, c.bottom); l = s.left; r = s.right;
            } else {
                WindowInsets q = x.getRootWindowInsets(); if (q != null) i = q; // до Android 11 часть отступов по дороге съедает само окно
                t = i.getSystemWindowInsetTop(); b = i.getStableInsetBottom(); l = i.getSystemWindowInsetLeft(); r = i.getSystemWindowInsetRight(); int z = i.getSystemWindowInsetBottom(); kb = z > b + 80 * getResources().getDisplayMetrics().density ? z : 0; if (full) b = Math.min(b, z);
            }
            if (kb > 0) b = 0;
            ViewGroup.MarginLayoutParams p = (ViewGroup.MarginLayoutParams) x.getLayoutParams(); if (p.bottomMargin != kb || p.leftMargin != l || p.rightMargin != r) { p.setMargins(l, 0, r, kb); x.setLayoutParams(p); }
            float d = getResources().getDisplayMetrics().density; String s = Math.round(t / d) + "," + Math.round(b / d); if (!s.equals(ins)) { ins = s; w.evaluateJavascript("window.__ins&&__ins(" + s + ")", null); }
            return Build.VERSION.SDK_INT >= 30 ? WindowInsets.CONSUMED : i.consumeSystemWindowInsets();
        } });
        bars(); v.requestApplyInsets();
    }
    private void bars() {
        Window n = getWindow();
        if (Build.VERSION.SDK_INT >= 30) {
            n.setDecorFitsSystemWindows(false); WindowInsetsController c = n.getDecorView().getWindowInsetsController(); if (c == null) return; int m = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            c.setSystemBarsAppearance(light && !full ? m : 0, m); c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE); if (full) c.hide(WindowInsets.Type.systemBars()); else c.show(WindowInsets.Type.systemBars());
        } else {
            int f = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            if (full) f |= View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY; else if (light) f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            n.getDecorView().setSystemUiVisibility(f);
        }
    }
    private void ui(final boolean f, final boolean l) { runOnUiThread(new Runnable() { public void run() { try { full = f; light = l; bars(); } catch (Throwable t) { Push.note(App.this, t); } } }); }
    @Override public void onWindowFocusChanged(boolean h) { super.onWindowFocusChanged(h); if (h && full) try { bars(); } catch (Throwable t) { Push.note(this, t); } }

    @Override protected void onCreate(Bundle b) { take(getIntent()); super.onCreate(b); }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); take(i); }
    private void take(Intent i) { String s = i == null ? null : i.getStringExtra("go"); if (s != null) { go = s; i.removeExtra("go"); } }

    @Override protected void onStart() { super.onStart(); try { Push.screen(this, true); } catch (Throwable t) { /* уведомления не должны мешать приложению */ } }
    @Override protected void onStop() { super.onStop(); try { Push.screen(this, false); } catch (Throwable t) { /* то же */ } }

    @Override public void onBackPressed() { if (w.canGoBack()) w.goBack(); else super.onBackPressed(); }

    @JavascriptInterface public void hap(int ms, int amp) {
        Vibrator v = (Vibrator) getSystemService("vibrator");
        if (v != null) v.vibrate(VibrationEffect.createOneShot(ms, amp));
    }

    @Override public void onDownloadStart(String url, String ua, String cd, String mime, long len) {
        String msg = "Жетон сохранён в галерею";
        try {
            ContentValues c = new ContentValues();
            c.put("_display_name", "FPV_zheton.jpg");
            c.put("mime_type", "image/jpeg");
            Uri u = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, c);
            OutputStream o = getContentResolver().openOutputStream(u);
            o.write(Base64.decode(url.substring(url.indexOf(",") + 1), 0));
            o.close();
        } catch (Exception e) { msg = "Не удалось сохранить жетон"; }
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }

    /** Команды из веб-части. */
    class Bridge {
        @JavascriptInterface public int ver() { return NATIVE; }

        /** Отступы сверху и снизу в точках страницы. */
        @JavascriptInterface public String ins() { return ins; }
        /** Игра: спрятать часы и полоску жестов. */
        @JavascriptInterface public void full(boolean on) { ui(on, light); }
        /** Дневное оформление: тёмные значки в строке с часами. */
        @JavascriptInterface public void bars(boolean day) { ui(full, day); }

        /** Кого и что слушать: см. Push.Conf. */
        @JavascriptInterface public void set(final String json) {
            runOnUiThread(new Runnable() { public void run() { try { Push.configure(App.this, json); } catch (Throwable t) { Push.note(App.this, t); } } });
        }

        @JavascriptInterface public String state() {
            JSONObject o = new JSONObject();
            try {
                NotificationManager n = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
                PowerManager p = (PowerManager) getSystemService(Context.POWER_SERVICE);
                o.put("perm", n.areNotificationsEnabled());
                o.put("batt", p.isIgnoringBatteryOptimizations(getPackageName()));
                o.put("run", Push.running);
                o.put("sdk", Build.VERSION.SDK_INT);
                o.put("log", Push.lastError);
            } catch (Throwable t) { /* отдаём что есть */ }
            return o.toString();
        }

        /** Запрос разрешения на уведомления; если его уже отклонили, открываются настройки. */
        @JavascriptInterface public void ask(final boolean settings) {
            runOnUiThread(new Runnable() { public void run() {
                try {
                    if (Build.VERSION.SDK_INT >= 33 && !settings) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 77);
                    else startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
                } catch (Throwable t) { Push.note(App.this, t); }
            } });
        }

        /** Разрешить работу в фоне без ограничений батареи. */
        @JavascriptInterface public void batt() {
            runOnUiThread(new Runnable() { public void run() {
                try { startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName()))); }
                catch (Throwable t) { try { startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); } catch (Throwable z) { Push.note(App.this, z); } }
            } });
        }

        /** Куда перейти после нажатия на уведомление. Читается один раз. */
        @JavascriptInterface public String go() { String s = go; go = ""; return s; }

        /** Вопрос на экран блокировки. Ответ: ok, perm (нет разрешения) или err. */
        @JavascriptInterface public String lock(int num, String q, String a, int sec) { try { return Push.lock(App.this, num, q, a, sec); } catch (Throwable t) { Push.note(App.this, t); return "err"; } }

        /** Где веб-часть остановилась, чтобы фон не повторял уже показанное. */
        @JavascriptInterface public void mark(String json) { try { Push.mark(App.this, json); } catch (Throwable t) { Push.note(App.this, t); } }

        /** Открыть в браузере только страницу загрузки самого приложения. */
        @JavascriptInterface public void web(final String url) {
            if (url == null || !url.startsWith("https://github.com/krodoo1-design/dimon-fpv/")) return;
            runOnUiThread(new Runnable() { public void run() { try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Throwable t) { Push.note(App.this, t); } } });
        }
    }
}
