package ru.fpv.kb;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Icon;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Base64;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.HashMap;
import java.util.LinkedHashSet;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Приём уведомлений, пока приложение не на экране. Держит по одному соединению на канал.
 * Текст личных сообщений зашифрован, поэтому показывается только имя отправителя.
 */
public class Push extends Service {
    static final Object LOCK = new Object();
    static volatile boolean running, visible;
    static volatile int epoch;                 // растёт при каждом изменении: сеть, настройки, экран
    static volatile String lastError = "";
    static final String PREF = "push", KEY = "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEAkDqh44sLShv4AmV5waqujIuAwwPIOkboEBJHS7ewVAEROAk6dkQskK36ME0ME5gTjVzrS5ERTRGnJCW6lTnk82ybkIfCj3ue8zHpouAZFdazO4kskgBdGJb3tJQRimA2pxL/zJlzNWH2oqecyeXU5+VUhFW947+4p/R3rladNg22j5uOvcmzsSlx5qOr1q+Tv2FvOTu39qxCCLtyF5P8cRDLaJRBn5/ilc3pV68LbpitaoMSvCG9jZdZOZaUGf9b6ry0MHsETsal+JS8S71MbpyI6cCJRjRyjTJ4bWgtpiS2eGtSmRJzR5v55bU7ApwginNhncTKJKC3RkiMd7r7OwIDAQAB";
    static final byte[] P256 = {48, 89, 48, 19, 6, 7, 42, (byte) 134, 72, (byte) 206, 61, 2, 1, 6, 8, 42, (byte) 134, 72, (byte) 206, 61, 3, 1, 7, 3, 66, 0};

    private final HttpURLConnection[] live = new HttpURLConnection[3];
    private ConnectivityManager.NetworkCallback net;
    private final LinkedHashSet<String> seen = new LinkedHashSet<>();
    private final HashMap<String, Integer> count = new HashMap<>();
    private static final HashMap<String, Long> quiet = new HashMap<>();
    private static Push self;

    static SharedPreferences pref(Context c) { return c.getSharedPreferences(PREF, 0); }
    static void note(Context c, Throwable t) { lastError = t.toString(); }
    static JSONObject conf(Context c) { try { return new JSONObject(pref(c).getString("conf", "{}")); } catch (Exception e) { return new JSONObject(); } }
    static NotificationManager nm(Context c) { return (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE); }

    static void configure(Context c, String json) throws Exception {
        JSONObject o = new JSONObject(json); boolean same = json.equals(pref(c).getString("conf", ""));
        pref(c).edit().putString("conf", json).apply();
        if (!o.optBoolean("on")) { c.stopService(new Intent(c, Push.class)); return; }
        if (!running) launch(c); else if (!same) kick();
    }
    static void launch(Context c) { if (conf(c).optBoolean("on")) c.startForegroundService(new Intent(c, Push.class)); }
    static void mark(Context c, String json) throws Exception {
        JSONObject o = new JSONObject(json); JSONArray t = o.getJSONArray("t"), s = o.optJSONArray("s"); SharedPreferences.Editor e = pref(c).edit();
        for (int i = 0; i < 3; i++) e.putLong("since" + i, t.optLong(i));
        e.apply(); Push p = self; if (p != null && s != null) for (int i = 0; i < s.length(); i++) p.fresh("#" + s.optString(i));
    }
    static void screen(Context c, boolean on) {
        visible = on; kick();
        if (on) { NotificationManager n = nm(c); for (android.service.notification.StatusBarNotification s : n.getActiveNotifications()) if (s.getId() != 1 && !"lock".equals(s.getTag())) n.cancel(s.getTag(), s.getId()); Push p = self; if (p != null) synchronized (p.count) { p.count.clear(); } }
    }
    static void kick() {
        final Push p = self; synchronized (LOCK) { epoch++; LOCK.notifyAll(); }
        if (p != null) new Thread(new Runnable() { public void run() { for (int i = 0; i < 3; i++) { HttpURLConnection h = p.live[i]; if (h != null) try { h.disconnect(); } catch (Throwable t) { /* уже закрыто */ } } } }).start();
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate(); self = this;
        NotificationManager n = nm(this);
        channel(n, "dm", "Личные сообщения", NotificationManager.IMPORTANCE_HIGH);
        channel(n, "grp", "Беседы", NotificationManager.IMPORTANCE_HIGH);
        channel(n, "news", "Новости", NotificationManager.IMPORTANCE_HIGH);
        channel(n, "upd", "Обновления приложения", NotificationManager.IMPORTANCE_HIGH);
        channel(n, "fb", "Жалобы и предложения", NotificationManager.IMPORTANCE_HIGH);
        channel(n, "conn", "Постоянная связь", NotificationManager.IMPORTANCE_MIN);
        startForeground(1, new Notification.Builder(this, "conn").setSmallIcon(icon()).setColor(0xff6fbf4f).setContentTitle("ДимON FPV на связи").setContentText("Жду сообщения, новости и обновления").setContentIntent(open("", 1)).setOngoing(true).setShowWhen(false).build());
        running = true;
        for (String s : pref(this).getString("seen", "").split("\n")) if (s.length() > 0) seen.add(s);
        for (int i = 0; i < 3; i++) { final int k = i; new Thread(new Runnable() { public void run() { loop(k); } }, "push" + i).start(); }
        try {
            net = new ConnectivityManager.NetworkCallback() { private Network was; @Override public void onAvailable(Network x) { if (was == null || !was.equals(x)) { was = x; kick(); } } };
            ((ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE)).registerDefaultNetworkCallback(net);
        } catch (Throwable t) { net = null; note(this, t); }
    }
    @Override public int onStartCommand(Intent i, int f, int id) { return START_STICKY; }
    @Override public void onDestroy() {
        running = false; if (self == this) self = null;
        synchronized (LOCK) { epoch++; LOCK.notifyAll(); }
        for (HttpURLConnection h : live) if (h != null) { final HttpURLConnection z = h; new Thread(new Runnable() { public void run() { try { z.disconnect(); } catch (Throwable t) { /* уже закрыто */ } } }).start(); }
        if (net != null) try { ((ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE)).unregisterNetworkCallback(net); } catch (Throwable t) { /* не страшно */ }
        super.onDestroy();
    }
    private static void channel(NotificationManager n, String id, String name, int imp) { NotificationChannel c = new NotificationChannel(id, name, imp); if (imp < 3) c.setShowBadge(false); else if (id.equals("lock")) { c.setSound(null, null); c.enableVibration(false); c.setShowBadge(false); c.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC); } else c.enableVibration(true); n.createNotificationChannel(c); }

    /* ---------- соединение ---------- */
    private void loop(int i) {
        long wait = 3000;
        while (self == this) {
            int my = epoch;
            try {
                if (visible) { pause(my, 0); pause(epoch, 1500); wait = 3000; continue; } // на экране сообщения принимает сама страница
                JSONObject c = conf(this); JSONArray r = c.optJSONArray("relays"); String t = topics(c);
                if (r == null || i >= r.length() || t.length() == 0) { pause(my, 0); continue; }
                long since = pref(this).getLong("since" + i, 0), start = System.currentTimeMillis();
                int code = stream(i, r.getString(i) + "/" + t + "/json?since=" + (since > 0 ? String.valueOf(since) : "30s"), my, c);
                if (System.currentTimeMillis() - start > 30000) wait = 3000;
                if (code == 429) wait = Math.max(wait, 120000);
            } catch (Throwable t) { note(this, t); }
            if (my == epoch) { pause(my, wait); wait = Math.min(wait * 2, 300000); } else wait = 3000;
        }
    }
    private void pause(int my, long ms) { synchronized (LOCK) { if (epoch == my && self == this) try { LOCK.wait(ms); } catch (InterruptedException e) { /* проверим состояние */ } } }
    private static String topics(JSONObject c) { StringBuilder b = new StringBuilder(); JSONObject t = c.optJSONObject("topics"); if (t != null) for (java.util.Iterator<String> k = t.keys(); k.hasNext(); ) { if (b.length() > 0) b.append(','); b.append(k.next()); } return b.toString(); }
    private int stream(int i, String url, int my, JSONObject c) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection(); h.setConnectTimeout(15000); h.setReadTimeout(100000); h.setRequestProperty("Accept-Encoding", "identity"); h.setUseCaches(false); live[i] = h;
        try {
            int code = h.getResponseCode(); if (code != 200) return code;
            BufferedReader b = new BufferedReader(new InputStreamReader(h.getInputStream(), "UTF-8")); String s;
            while (my == epoch && (s = b.readLine()) != null) if (s.length() > 0 && my == epoch) try { event(i, new JSONObject(s), c); } catch (Throwable t) { note(this, t); }
            return code;
        } finally { live[i] = null; h.disconnect(); }
    }

    /* ---------- разбор ---------- */
    /** true, если такого ещё не было */
    boolean fresh(String id) { synchronized (seen) { if (!seen.add(id)) return false; while (seen.size() > 400) seen.remove(seen.iterator().next()); StringBuilder b = new StringBuilder(); for (String x : seen) b.append(x).append('\n'); pref(this).edit().putString("seen", b.toString()).apply(); return true; } }

    private void event(int i, JSONObject d, JSONObject c) throws Exception {
        if (!"message".equals(d.optString("event"))) return;
        PowerManager.WakeLock wl = ((PowerManager) getSystemService(Context.POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dimon:push"); wl.acquire(10000);
        try {
            long time = d.optLong("time"); if (time > pref(this).getLong("since" + i, 0)) pref(this).edit().putLong("since" + i, time).apply();
            if (!fresh("#" + d.optString("id"))) return;
            String topic = d.optString("topic"), kind = c.getJSONObject("topics").optString(topic); JSONObject e = new JSONObject(d.optString("message")), off = c.optJSONObject("off"); if (off == null) off = new JSONObject();
            int v = e.optInt("v"); String f = e.optString("f"), me = c.optString("me"); if (f.equals(me)) return;
            if (v == 2 && kind.equals("dm")) {
                if (off.optBoolean("dm")) return;
                if (e.optString("t").equals("req") && e.optString("d").equals(me) && fresh("req" + f)) { show("dm", "req:" + f, "Заявка в друзья", clean(e.optString("n"), 40), "chat:"); return; }
                String h = e.optString("h"), name = c.getJSONObject("names").optString(f); if (h.length() == 0 || name.length() == 0 || !fresh(f + h)) return;
                int n = add(f); show("dm", "dm:" + f, name, n > 1 ? "Новых сообщений: " + n : "Новое сообщение", "chat:" + f);
            } else if (v == 2 && kind.startsWith("g:")) {
                String h = e.optString("h"), gid = "g:" + e.optString("g"); if (off.optBoolean("grp") || h.length() == 0 || !gid.equals(kind) || !fresh(f + h)) return; JSONObject g = c.getJSONObject("groups").optJSONObject(gid); if (g == null) return;
                String who = g.getJSONObject("m").optString(f); if (who.length() == 0) return; int n = add(gid); show("grp", gid, g.optString("n"), who + (n > 1 ? " и другие. Новых сообщений: " + n : " написал в беседу"), "chat:" + gid);
            } else if (v == 3 && kind.equals("adm")) {
                String k = e.optString("k"); boolean nw = k.startsWith("n:"), let = k.equals("l:" + c.optString("oh")); if (!nw && !let || Math.abs(time * 1000 - e.optLong("t")) > 600000 || !signed(e, c)) return;
                JSONObject x = new JSONObject(e.getString("d")); if (let) { if (fresh(k + e.optLong("t"))) show("dm", "let", "Сообщение от старшего", "Откройте приложение, чтобы прочитать", "home"); return; }
                if (off.optBoolean("news") || x.has("del") || Math.abs(e.optLong("t") - x.optLong("at")) > 600000 || !fresh(k)) return; show("news", k, "Новость: " + clean(x.optString("h"), 90), clean(x.optString("x"), 220), "news");
            } else if (v == 4 && kind.equals("adm") && e.optString("t").equals("upd")) {
                int b = e.optInt("b"); String n = clean(e.optString("n"), 12); if (off.optBoolean("upd") || b <= c.optInt("build") || !rsa("upd|" + b + "|" + n, e.optString("s")) || !fresh("upd" + b)) return; show("upd", "upd", "Вышло обновление " + n, "Откройте приложение, оно скачается само", "upd");
            } else if (v == 3 && kind.equals("fb")) { // сами тексты зашифрованы; чтобы не засыпали, не чаще раза в минуту
                if (off.optBoolean("fb") || !e.optString("t").equals("fb") || !fresh("fb" + e.optString("p") + e.optString("n"))) return; Long was = quiet.get("fb"); if (was != null && time - was < 60) return; quiet.put("fb", time); boolean bug = e.optString("q").equals("bug"); show("fb", "fb", bug ? "Новая жалоба" : "Новое предложение", "Откройте панель старшего, чтобы прочитать", "fb:" + (bug ? "bug" : "idea"));
            }
        } finally { if (wl.isHeld()) wl.release(); }
    }
    private int add(String k) { synchronized (count) { Integer n = count.get(k); int z = n == null ? 1 : n + 1; count.put(k, z); return z; } }
    private static String clean(String s, int n) { s = s.replaceAll("\\s+", " ").trim(); return s.length() > n ? s.substring(0, n) + "…" : s; }

    /* ---------- подписи ---------- */
    private static byte[] un64(String s) { return Base64.decode(s, Base64.URL_SAFE | Base64.NO_WRAP); }
    static boolean signed(JSONObject e, JSONObject c) throws Exception {
        String p = e.optString("p"); JSONArray a = c.optJSONArray("sign"); boolean ok = false; for (int i = 0; a != null && i < a.length(); i++) if (p.equals(a.optString(i))) ok = true; if (!ok) return false;
        byte[] raw = un64(p), s = un64(e.optString("s")); if (raw.length != 65 || s.length != 64) return false; ByteArrayOutputStream k = new ByteArrayOutputStream(); k.write(P256); k.write(raw);
        PublicKey key = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(k.toByteArray())); Signature z = Signature.getInstance("SHA256withECDSA"); z.initVerify(key); z.update(("adm1|" + e.getString("k") + "|" + e.getLong("t") + "|" + e.getString("d")).getBytes("UTF-8")); return z.verify(der(s));
    }
    static byte[] der(byte[] s) { byte[] r = num(s, 0), t = num(s, 32), o = new byte[2 + r.length + t.length]; o[0] = 48; o[1] = (byte) (r.length + t.length); System.arraycopy(r, 0, o, 2, r.length); System.arraycopy(t, 0, o, 2 + r.length, t.length); return o; }
    private static byte[] num(byte[] s, int from) { int a = from; while (a < from + 31 && s[a] == 0) a++; boolean z = s[a] < 0; int n = from + 32 - a + (z ? 1 : 0); byte[] o = new byte[n + 2]; o[0] = 2; o[1] = (byte) n; System.arraycopy(s, a, o, z ? 3 : 2, from + 32 - a); return o; }
    static boolean rsa(String t, String sig) { try { Signature z = Signature.getInstance("SHA256withRSA"); z.initVerify(KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(Base64.decode(KEY, 0)))); z.update(t.getBytes("UTF-8")); return z.verify(Base64.decode(sig, 0)); } catch (Exception e) { return false; } }

    /* ---------- показ ---------- */
    private static Bitmap pic; private Icon icon() { return icon(this); }
    private static Icon icon(Context c) { try { if (pic == null) { InputStream s = c.getAssets().open("ntf.png"); pic = BitmapFactory.decodeStream(s); s.close(); } if (pic != null) return Icon.createWithBitmap(pic); } catch (Exception e) { note(c, e); } return Icon.createWithResource("android", android.R.drawable.stat_notify_chat); }
    private PendingIntent open(String go, int id) { return open(this, go, id); }
    private static PendingIntent open(Context c, String go, int id) { Intent i = new Intent(c, App.class).setAction("go" + id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP); if (go.length() > 0) i.putExtra("go", go); return PendingIntent.getActivity(c, id, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE); }
    private void show(String ch, String tag, String title, String text, String go) {
        if (visible) return; int id = 2 + (tag.hashCode() & 0xffffff);
        nm(this).notify(tag, id, new Notification.Builder(this, ch).setSmallIcon(icon()).setColor(0xff6fbf4f).setContentTitle(title).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text)).setContentIntent(open(go, id)).setGroup(tag).setAutoCancel(true).setShowWhen(true).setCategory(ch.equals("dm") || ch.equals("grp") ? Notification.CATEGORY_MESSAGE : Notification.CATEGORY_STATUS).build());
    }

    /* ---------- вопрос на экране блокировки: сам исчезает через sec секунд ---------- */
    static String lock(Context c, int num, String q, String a, int sec) {
        NotificationManager n = nm(c); channel(n, "lock", "Вопрос на экране блокировки", NotificationManager.IMPORTANCE_DEFAULT);
        if (!n.areNotificationsEnabled() || n.getNotificationChannel("lock").getImportance() == NotificationManager.IMPORTANCE_NONE) return "perm";
        long ms = Math.max(5, Math.min(sec, 600)) * 1000L; String t = q + "\n\n" + a; if (t.length() > 1000) t = t.substring(0, 999) + "…";
        n.notify("lock", 3, new Notification.Builder(c, "lock").setSmallIcon(icon(c)).setColor(0xff6fbf4f).setContentTitle("Вопрос " + num).setContentText(q).setStyle(new Notification.BigTextStyle().setBigContentTitle("Вопрос " + num).bigText(t))
            .setVisibility(Notification.VISIBILITY_PUBLIC).setTimeoutAfter(ms).setShowWhen(true).setWhen(System.currentTimeMillis() + ms).setUsesChronometer(true).setChronometerCountDown(true).setOnlyAlertOnce(true).setCategory(Notification.CATEGORY_REMINDER).setContentIntent(open(c, "q:" + num, 3))
            .addAction(new Notification.Action.Builder(icon(c), "Закрыть", PendingIntent.getBroadcast(c, 3, new Intent(c, Boot.class).setAction(Boot.OFF), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build()).build());
        return "ok";
    }
}
