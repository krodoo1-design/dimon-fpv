package ru.fpv.kb;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** После перезагрузки телефона и обновления приложения снова включает приём уведомлений. */
public class Boot extends BroadcastReceiver {
    static final String OFF = "ru.fpv.kb.LOCK_OFF"; // кнопка «Закрыть» под вопросом на экране блокировки
    @Override public void onReceive(Context c, Intent i) { if (i != null && OFF.equals(i.getAction())) { Push.nm(c).cancel("lock", 3); return; } try { Push.launch(c); } catch (Throwable t) { Push.note(c, t); } }
}
