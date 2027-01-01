package ru.fpv.kb;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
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
import android.webkit.DownloadListener;
import android.webkit.JavascriptInterface;
import android.widget.Toast;
import java.io.OutputStream;
import org.json.JSONObject;

/** Окно приложения: добавляет к исходному Main вибрацию, сохранение жетона и мост уведомлений. */
public class App extends Main implements DownloadListener {
    static final int NATIVE = 50;
    private String go = "";

    @Override public void setContentView(View v) {
        super.setContentView(v);
        w.setDownloadListener(this);
        w.addJavascriptInterface(this, "Hap");
        w.addJavascriptInterface(new Bridge(), "Ntf");
        w.getSettings().setUserAgentString("DimON_FPV/5.5 (Android WebView; ru.fpv.kb)");
    }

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
