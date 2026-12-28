package com.greensteps.mobile.util;
import android.content.*;
public final class TripReminderReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){
        if(intent==null)return;
        if(TripReminders.ACTION.equals(intent.getAction()))TripReminders.fire(context);
        else if(Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())||Intent.ACTION_TIME_CHANGED.equals(intent.getAction()))TripReminders.restore(context);
    }
}
