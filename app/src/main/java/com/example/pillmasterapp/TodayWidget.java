package com.example.pillmasterapp;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.view.View;
import android.widget.RemoteViews;

import java.util.Calendar;
import java.util.List;

/** 홈 화면 위젯: 오늘 먹을 약을 보고 체크 */
public class TodayWidget extends AppWidgetProvider {

    private static final String CHECK = "check", REFRESH = "refresh";
    static final String DATE = "date", ID = "id", TIME = "time", DONE = "done";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (CHECK.equals(intent.getAction())) {
            String date = intent.getStringExtra(DATE);
            int id = intent.getIntExtra(ID, 0);
            if (!IntakeLog.key(Calendar.getInstance()).equals(date)) { // 자정이 지났는데 아직 어제 것이 보이던 경우
                refresh(context);
                return;
            }
            // 로그아웃하기 전에 그려진 줄이 눌려도 남의 기록은 고치지 않음
            for (IntakeLog.Dose dose : IntakeLog.day(context, date)) {
                if (dose.id == id && dose.time.equals(intent.getStringExtra(TIME))) {
                    IntakeLog.setDone(context, date, dose, intent.getBooleanExtra(DONE, true));
                }
            }
            refresh(context);
        } else if (REFRESH.equals(intent.getAction())) {
            refresh(context);
        } else {
            super.onReceive(context, intent);
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        refresh(context);
    }

    /** 알람, 복용 기록, 로그인이 바뀔 때마다 다시 그림 */
    static void refresh(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        if (manager == null) return; // 위젯이 없는 기기
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, TodayWidget.class));
        if (ids.length == 0) return;

        List<IntakeLog.Dose> doses = IntakeLog.today(context);
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.today_widget);
        int done = IntakeLog.count(doses);
        views.setTextViewText(R.id.widgetCount, done + " / " + doses.size());
        views.setContentDescription(R.id.widgetCount, doses.size() + "개 중 " + done + "개 복용");
        views.setViewVisibility(R.id.widgetCount, doses.isEmpty() ? View.GONE : View.VISIBLE);
        views.setRemoteAdapter(R.id.widgetList, new Intent(context, TodayWidgetRows.class));
        views.setEmptyView(R.id.widgetList, R.id.widgetEmpty);
        views.setOnClickPendingIntent(R.id.widgetRoot, PendingIntent.getActivity(context, 0,
                new Intent(context, SplashActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE));
        // 줄마다 다른 약 번호를 채워 넣어야 해서 바꿀 수 있는 것으로 만듦
        views.setPendingIntentTemplate(R.id.widgetList, PendingIntent.getBroadcast(context, 0,
                new Intent(context, TodayWidget.class).setAction(CHECK),
                PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0)));
        manager.updateAppWidget(ids, views);
        manager.notifyAppWidgetViewDataChanged(ids, R.id.widgetList);
        refreshAtMidnight(context);
    }

    private static void refreshAtMidnight(Context context) {
        Calendar midnight = Calendar.getInstance();
        midnight.add(Calendar.DATE, 1);
        midnight.set(Calendar.HOUR_OF_DAY, 0);
        midnight.set(Calendar.MINUTE, 0);
        midnight.set(Calendar.SECOND, 1);
        ((AlarmManager) context.getSystemService(Context.ALARM_SERVICE)).set(AlarmManager.RTC,
                midnight.getTimeInMillis(), PendingIntent.getBroadcast(context, 0,
                        new Intent(context, TodayWidget.class).setAction(REFRESH), PendingIntent.FLAG_IMMUTABLE));
    }
}
