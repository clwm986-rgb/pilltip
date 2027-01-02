package com.example.pillmasterapp;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.text.style.LeadingMarginSpan;
import android.text.style.RelativeSizeSpan;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.json.JSONObject;

import com.google.firebase.auth.FirebaseAuth;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 두 첫 화면이 같이 쓰는 오늘 복용, 곧 떨어지는 약, 병용금기 알림, 약국 찾기 */
class HomeCards {

    static void show(Activity activity) {
        // 찍은 사진이 떠 있으면 카드가 없음
        if (activity.findViewById(R.id.todayCard) == null) return;
        open(activity, R.id.todayAdd, add_pill_user.class);
        open(activity, R.id.calendarButton, intake_calendar.class);
        open(activity, R.id.visitButton, visit_list.class);
        open(activity, R.id.bagButton, bag_scan.class);
        activity.findViewById(R.id.barcodeButton).setOnClickListener(v -> BarcodeFind.start(activity));
        open(activity, R.id.pharmacyButton, find_pharmacy.class);
        open(activity, R.id.conflictBanner, pill_conflicts.class);
        showToday(activity);
        showStock(activity);
        // 자료 파일을 아직 넣지 않은 앱이면 그 기능을 숨김
        if (!hasAsset(activity, "pharmacy.db")) activity.findViewById(R.id.pharmacyButton).setVisibility(View.GONE);
        if (hasAsset(activity, "dur.db")) showConflicts(activity);
    }

    private static boolean hasAsset(Activity activity, String name) {
        try {
            return Arrays.asList(activity.getAssets().list("")).contains(name);
        } catch (IOException e) {
            return false;
        }
    }

    private static void open(Activity activity, int id, Class<?> screen) {
        activity.findViewById(id).setOnClickListener(v -> {
            activity.startActivity(new Intent(activity, screen));
            activity.overridePendingTransition(R.transition.anim_slide_in_left, R.transition.anim_slide_out_right);
        });
    }

    static String dateText(Date date) {
        return new SimpleDateFormat("M월 d일 EEEE", Locale.KOREA).format(date);
    }

    private static void showToday(Activity activity) {
        List<IntakeLog.Dose> doses = IntakeLog.today(activity);
        Calendar now = Calendar.getInstance();
        ((TextView) activity.findViewById(R.id.todayDate)).setText(dateText(now.getTime()));
        activity.findViewById(R.id.todayEmpty).setVisibility(doses.isEmpty() ? View.VISIBLE : View.GONE);
        activity.findViewById(R.id.todayProgressRow).setVisibility(doses.isEmpty() ? View.GONE : View.VISIBLE);
        showProgress(activity, doses);
        showDoses(activity.findViewById(R.id.todayList), IntakeLog.key(now), doses,
                () -> {
                    showProgress(activity, doses);
                    // 시간을 바꾸기 전 줄은 표시를 풀면 기록에서 빠짐
                    boolean removed = IntakeLog.today(activity).size() != doses.size();
                    showStock(activity); // 정리한 기록으로 계산
                    if (removed) {
                        activity.findViewById(R.id.todayList).post(() -> showToday(activity));
                    }
                }, () -> showToday(activity));
    }

    private static void showProgress(Activity activity, List<IntakeLog.Dose> doses) {
        int done = IntakeLog.count(doses);
        ProgressBar bar = activity.findViewById(R.id.todayProgress);
        bar.setMax(Math.max(1, doses.size()));
        bar.setProgress(done);
        TextView count = activity.findViewById(R.id.todayCount);
        count.setText(done + " / " + doses.size());
        count.setContentDescription(doses.size() + "개 중 " + done + "개 복용");
    }

    /** 눌러서 먹었는지 표시하는 줄들. nextDay가 있으면 켜 둔 채 날짜가 바뀌었을 때 저장하지 않고 부름 */
    static void showDoses(ViewGroup list, String date, List<IntakeLog.Dose> doses, Runnable changed, Runnable nextDay) {
        list.removeAllViews();
        Activity activity = (Activity) list.getContext();
        boolean signedIn = FirebaseAuth.getInstance().getCurrentUser() != null;
        for (IntakeLog.Dose dose : doses) {
            CheckBox row = (CheckBox) activity.getLayoutInflater().inflate(R.layout.dose_item, list, false);
            row.setText(doseText(row, dose, signedIn));
            row.setChecked(dose.done);
            row.setOnCheckedChangeListener((button, checked) -> {
                if (nextDay != null && !date.equals(IntakeLog.key(Calendar.getInstance()))) {
                    list.post(nextDay);
                    return;
                }
                dose.done = checked;
                IntakeLog.setDone(activity, date, dose, checked);
                // 같은 약의 다른 시각도 남은 개수가 바뀜
                for (int i = 0; i < doses.size(); i++) {
                    CheckBox other = (CheckBox) list.getChildAt(i);
                    other.setText(doseText(other, doses.get(i), signedIn));
                }
                changed.run();
            });
            list.addView(row);
        }
    }

    private static SpannableString doseText(CheckBox row, IntakeLog.Dose dose, boolean signedIn) {
        String line = dose.time + "   " + dose.name.replace("(", "\u200B("); // 긴 이름은 괄호 앞에서 줄바꿈
        // 로그인 없이 만든 알람은 이 휴대폰을 쓰는 모두에게 보임
        String shared = signedIn && dose.uid.isEmpty() ? "\n이 휴대폰 전용 알림" : "";
        Stock stock = Stock.of(row.getContext(), dose.id);
        String left = stock == null ? "" : "\n" + stock.text(Calendar.getInstance());
        SpannableString text = new SpannableString(line + shared + left);
        text.setSpan(new ForegroundColorSpan(row.getResources().getColor(R.color.text_sub)),
                0, dose.time.length(), 0);
        // 긴 이름의 둘째 줄을 시각이 아니라 이름에 맞춤
        int indent = Math.round(row.getPaint().measureText(dose.time + "   "));
        text.setSpan(new LeadingMarginSpan.Standard(0, indent), 0, line.length(), 0);
        if (text.length() > line.length()) {
            int start = line.length() + 1;
            text.setSpan(new LeadingMarginSpan.Standard(indent), start, text.length(), 0);
            text.setSpan(new RelativeSizeSpan(0.8f), start, text.length(), 0);
            text.setSpan(new ForegroundColorSpan(row.getResources().getColor(R.color.text_sub)),
                    start, text.length(), 0);
        }
        if (stock != null && stock.soon()) {
            text.setSpan(new ForegroundColorSpan(row.getResources().getColor(R.color.low_text)),
                    line.length() + shared.length() + 1, text.length(), 0);
        }
        return text;
    }

    private static void showStock(Activity activity) {
        List<Integer> ids = Stock.soonAlarms(activity);
        TextView banner = activity.findViewById(R.id.stockBanner);
        banner.setVisibility(ids.isEmpty() ? View.GONE : View.VISIBLE);
        banner.setText("곧 소진되는 약 " + ids.size() + "개");
        banner.setOnClickListener(v -> {
            if (ids.size() == 1) {
                openAlarm(activity, ids.get(0));
                return;
            }
            String[] names = new String[ids.size()];
            for (int i = 0; i < names.length; i++) {
                JSONObject alarm = PillAlarm.load(activity, ids.get(i));
                String name = alarm.optString("nickname");
                names[i] = (name.isEmpty() ? alarm.optString("pillName") : name)
                        + "\n" + Stock.of(activity, ids.get(i)).text(Calendar.getInstance());
            }
            new AlertDialog.Builder(activity).setTitle("곧 소진되는 약")
                    .setItems(names, (dialog, which) -> openAlarm(activity, ids.get(which)))
                    .setNegativeButton("닫기", null).show();
        });
    }

    private static void openAlarm(Activity activity, int id) {
        activity.startActivity(new Intent(activity, add_pill_user.class).putExtra(PillAlarm.EXTRA_ID, id));
        activity.overridePendingTransition(R.transition.anim_slide_in_left, R.transition.anim_slide_out_right);
    }

    private static void showConflicts(Activity activity) {
        TextView banner = activity.findViewById(R.id.conflictBanner);
        View note = activity.findViewById(R.id.conflictNote);
        open(activity, R.id.conflictNote, pill_conflicts.class);
        Object turn = new Object();
        banner.setTag(turn);
        PillConflict.check(activity, result -> {
            if (banner.getTag() != turn) return; // 먼저 시작해 늦게 끝난 확인
            if (result == null) Log.e("HomeCards", "병용금기 확인 실패");
            int count = result == null ? 0 : result.conflicts.size();
            banner.setVisibility(result == null || count > 0 ? View.VISIBLE : View.GONE);
            banner.setText(result == null ? "병용금기 확인 실패" : "함께 복용하면 안 되는 약 " + count + "건");
            // 자주 나오는 안내라 진짜 경고가 묻히지 않게 작게 표시
            note.setVisibility(result != null && count == 0 && result.incomplete() ? View.VISIBLE : View.GONE);
        });
    }
}
