package com.example.pillmasterapp;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

public class DeviceBootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {

        String action = intent.getAction();
        boolean boot = Intent.ACTION_BOOT_COMPLETED.equals(action);
        if (!boot && !Intent.ACTION_TIME_CHANGED.equals(action)
                && !Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
            return;
        }

        // 재부팅하면 예약이 사라지고, 시각이나 시간대를 바꾸면 예약이 어긋나므로 모두 다시 예약
        boolean restored = PillAlarm.scheduleAll(context) && boot;

        if (restored) {
            Toast.makeText(
                    context,
                    "복용 알림 재설정 완료",
                    Toast.LENGTH_SHORT
            ).show();
        }
    }
}
