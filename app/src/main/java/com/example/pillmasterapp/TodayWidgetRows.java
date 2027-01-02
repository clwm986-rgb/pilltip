package com.example.pillmasterapp;

import android.content.Intent;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** 위젯에 보이는 약 한 줄씩 */
public class TodayWidgetRows extends RemoteViewsService {

    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) {
        return new RemoteViewsFactory() {
            private List<IntakeLog.Dose> doses = new ArrayList<>();
            private String date = "";

            @Override
            public void onCreate() {
            }

            @Override
            public void onDataSetChanged() {
                date = IntakeLog.key(Calendar.getInstance());
                doses = IntakeLog.today(TodayWidgetRows.this);
            }

            @Override
            public void onDestroy() {
            }

            @Override
            public int getCount() {
                return doses.size();
            }

            @Override
            public RemoteViews getViewAt(int position) {
                RemoteViews row = new RemoteViews(getPackageName(), R.layout.today_widget_row);
                if (position >= doses.size()) return row; // 그리는 사이 줄어든 경우
                IntakeLog.Dose dose = doses.get(position);
                row.setTextViewText(R.id.rowTime, dose.time);
                row.setTextViewText(R.id.rowName, dose.name);
                row.setTextColor(R.id.rowName, getColor(dose.done ? R.color.text_sub : R.color.text));
                row.setImageViewResource(R.id.rowCheck, dose.done ? R.drawable.dose_on : R.drawable.dose_off);
                row.setContentDescription(R.id.rowCheck, dose.done ? "복용 완료" : "복용 전");
                row.setOnClickFillInIntent(R.id.widgetRow, new Intent().putExtra(TodayWidget.DATE, date)
                        .putExtra(TodayWidget.ID, dose.id).putExtra(TodayWidget.TIME, dose.time)
                        .putExtra(TodayWidget.DONE, !dose.done));
                return row;
            }

            @Override
            public RemoteViews getLoadingView() {
                return null;
            }

            @Override
            public int getViewTypeCount() {
                return 1;
            }

            @Override
            public long getItemId(int position) {
                return position;
            }

            @Override
            public boolean hasStableIds() {
                return false;
            }
        };
    }
}
