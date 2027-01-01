package com.example.pillmasterapp;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import java.util.Calendar;
import java.util.List;

/** 날마다 약을 챙겨 먹었는지 보는 달력 */
public class intake_calendar extends AppCompatActivity {

    private static final String[] WEEK = {"일", "월", "화", "수", "목", "금", "토"};

    private Calendar picked = Calendar.getInstance(); // 보고 있는 달이자 고른 날

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.intake_calendar);
        if (savedInstanceState != null) picked.setTimeInMillis(savedInstanceState.getLong("picked"));
        findViewById(R.id.monthBefore).setOnClickListener(v -> move(-1));
        findViewById(R.id.monthNext).setOnClickListener(v -> move(1));
    }

    @Override
    protected void onResume() {
        super.onResume();
        IntakeLog.today(this); // 오늘 먹을 약을 달력에도 표시
        show();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putLong("picked", picked.getTimeInMillis());
    }

    private void move(int months) {
        picked.add(Calendar.MONTH, months);
        Calendar now = Calendar.getInstance();
        if (picked.after(now)) picked = now;
        show();
    }

    private void show() {
        showMonth();
        showDay();
    }

    private void showMonth() {
        Calendar now = Calendar.getInstance();
        String today = IntakeLog.key(now);
        Calendar day = (Calendar) picked.clone();
        day.set(Calendar.DAY_OF_MONTH, 1);
        int month = day.get(Calendar.MONTH);
        ((TextView) findViewById(R.id.monthTitle)).setText(day.get(Calendar.YEAR) + "년 " + (month + 1) + "월");
        boolean last = today.startsWith(IntakeLog.key(day).substring(0, 7));
        findViewById(R.id.monthNext).setVisibility(last ? View.INVISIBLE : View.VISIBLE);

        LinearLayout box = findViewById(R.id.monthDays);
        box.removeAllViews();
        LinearLayout row = addRow(box);
        for (String name : WEEK) row.addView(cell(name, 28), weight());

        int fullDays = 0;
        row = addRow(box);
        for (int i = 1; i < day.get(Calendar.DAY_OF_WEEK); i++) row.addView(new View(this), weight());
        while (day.get(Calendar.MONTH) == month) {
            if (row.getChildCount() == 7) row = addRow(box);
            String key = IntakeLog.key(day);
            int state = IntakeLog.state(IntakeLog.day(this, key));
            if (state == IntakeLog.FULL) fullDays++;
            row.addView(dayCell((Calendar) day.clone(), key, state, key.compareTo(today)), weight());
            day.add(Calendar.DATE, 1);
        }
        while (row.getChildCount() < 7) row.addView(new View(this), weight());
        ((TextView) findViewById(R.id.monthCount)).setText((month + 1) + "월 모두 복용한 날 " + fullDays + "일");
    }

    private View dayCell(Calendar day, String key, int state, int fromToday) {
        TextView text = cell(String.valueOf(day.get(Calendar.DAY_OF_MONTH)), 36);
        if (state == IntakeLog.FULL) {
            text.setBackgroundResource(R.drawable.day_full);
            text.setTextColor(0xFFFFFFFF);
        } else if (state == IntakeLog.PART) {
            text.setBackgroundResource(R.drawable.day_part);
            text.setTextColor(getResources().getColor(R.color.secondary_text));
        } else {
            text.setTextColor(getResources().getColor(fromToday > 0 ? R.color.hint
                    : fromToday == 0 ? R.color.secondary_text : R.color.text));
        }
        FrameLayout box = new FrameLayout(this);
        box.setPadding(0, dp(5), 0, dp(5));
        box.addView(text, new FrameLayout.LayoutParams(dp(36), dp(36), Gravity.CENTER));
        box.setContentDescription(HomeCards.dateText(day.getTime())
                + (state == IntakeLog.FULL ? " 모두 복용" : state == IntakeLog.PART ? " 일부 복용" : ""));
        if (fromToday > 0) return box; // 아직 오지 않은 날
        if (key.equals(IntakeLog.key(picked))) {
            box.setBackgroundResource(R.drawable.day_selected);
            box.setSelected(true);
        }
        box.setOnClickListener(v -> {
            picked = day;
            show();
        });
        return box;
    }

    private void showDay() {
        String key = IntakeLog.key(picked);
        List<IntakeLog.Dose> doses = IntakeLog.day(this, key);
        ((TextView) findViewById(R.id.dayTitle)).setText(HomeCards.dateText(picked.getTime()));
        findViewById(R.id.dayEmpty).setVisibility(doses.isEmpty() ? View.VISIBLE : View.GONE);
        LinearLayout list = findViewById(R.id.dayList);
        HomeCards.showDoses(list, key, doses, () -> {
            showMonth();
            // 위젯이 오늘 기록을 다시 적으며 시간을 바꾸기 전 줄을 뺀 경우
            if (IntakeLog.day(this, key).size() != doses.size()) list.post(this::showDay);
        }, null);
    }

    private LinearLayout addRow(LinearLayout box) {
        LinearLayout row = new LinearLayout(this);
        box.addView(row);
        return row;
    }

    private static LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
    }

    private TextView cell(String label, int height) {
        TextView text = new TextView(this);
        text.setText(label);
        text.setTextSize(height == 28 ? 14 : 16);
        text.setTextColor(getResources().getColor(R.color.text_sub));
        text.setGravity(Gravity.CENTER);
        text.setMinHeight(dp(height));
        return text;
    }

    private int dp(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    public void after_back(View v) {
        finish();
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(R.transition.anim_slide_a, R.transition.anim_slide_b);
    }
}
