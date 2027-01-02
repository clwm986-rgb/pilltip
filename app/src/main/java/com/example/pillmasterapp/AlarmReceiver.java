package com.example.pillmasterapp;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.widget.Toast;

import androidx.annotation.RequiresApi;
import androidx.core.app.NotificationCompat;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class AlarmReceiver extends BroadcastReceiver {

    static final String CHANNEL = "default";

    /** 이미 있으면 사용자가 바꾼 설정을 그대로 둠 */
    @RequiresApi(26)
    private static void createChannel(Context context) {
        NotificationChannel channel = new NotificationChannel(CHANNEL, "복용 알림",
                NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription("설정한 시간에 복용 안내");
        context.getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    /** 앱 알림은 켜져 있어도 복용 알람 종류만 꺼 두었는지 */
    static boolean channelOff(Context context) {
        if (Build.VERSION.SDK_INT < 26) return false;
        createChannel(context);
        return context.getSystemService(NotificationManager.class).getNotificationChannel(CHANNEL)
                .getImportance() == NotificationManager.IMPORTANCE_NONE;
    }

    @Override
    public void onReceive(Context context, Intent intent) {

        int id = intent.getIntExtra(PillAlarm.EXTRA_ID, 0);
        JSONObject alarm = PillAlarm.load(context, id);
        if (alarm == null || !alarm.optBoolean("on") || !PillAlarm.isMine(alarm)) return;
        long due = intent.getLongExtra(PillAlarm.EXTRA_TIME, 0);
        PillAlarm.markRang(context, id, due);
        IntakeLog.today(context); // 앱을 열지 않은 날도 달력에 남게
        if (IntakeLog.isTaken(context, id, alarm, due)) { // 미리 먹고 표시했으면 또 먹으라고 하지 않음
            PillAlarm.schedule(context, id);
            return;
        }
        String nickname = alarm.optString("nickname");
        if (nickname.isEmpty()) nickname = alarm.optString("pillName");

        String time = nickname.isEmpty() ? "복용 시간" : "복용 시간 · " + nickname;

        NotificationManager notificationManager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);

        Intent notificationIntent = Ui.home(context);
        notificationIntent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP); // 찍은 사진이 떠 있어도 첫 화면을 새로 엶

        PendingIntent pendingI = PendingIntent.getActivity(
                context,
                0,
                notificationIntent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT
        );

        NotificationCompat.Builder builder =
                new NotificationCompat.Builder(context, CHANNEL);

        if (Build.VERSION.SDK_INT >= 26) createChannel(context);

        builder.setSmallIcon(R.drawable.ic_stat_pill)
                .setColor(0xFF1763D6)
                .setAutoCancel(true)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setWhen(System.currentTimeMillis())
                .setTicker("복용 알림")
                .setContentTitle(time)
                .setContentText("복용 후 앱에서 체크")
                .setContentInfo("INFO")
                .setContentIntent(pendingI);

        Stock stock = Stock.of(context, id);
        if (stock != null && stock.soon() && Stock.notice(context)) {
            // 접히거나 묶인 알림에서도 보이게 제목에 적음
            builder.setContentTitle(stock.text(Calendar.getInstance())).setContentText(time);
        }

        if (notificationManager != null) {
            notificationManager.notify(id, builder.build());
        }

        // 다음 알람 시간 계산
        Calendar nextNotifyTime = PillAlarm.schedule(context, id);
        if (nextNotifyTime == null) return;

        Date currentDateTime = nextNotifyTime.getTime();

        String date_text = new SimpleDateFormat(
                "M월 d일 EEEE a h:mm",
                Locale.getDefault()
        ).format(currentDateTime);

        Toast.makeText(
                context.getApplicationContext(),
                "다음 알림: " + date_text,
                Toast.LENGTH_SHORT
        ).show();
    }
}