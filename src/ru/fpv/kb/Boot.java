package ru.fpv.kb;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** После перезагрузки телефона и обновления приложения снова включает приём уведомлений. */
public class Boot extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) { try { Push.launch(c); } catch (Throwable t) { Push.note(c, t); } }
}
