package com.example.pillmasterapp;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.NotificationManagerCompat;
import androidx.credentials.ClearCredentialStateRequest;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.exceptions.ClearCredentialException;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;

/** 내 정보: 로그인한 계정, 내 기록, 알림, 앱 정보 */
public class my_info extends AppCompatActivity {

    private TextView pillCount, alarmState, stockState, consentState;

    static boolean isKakao(FirebaseUser user) {
        return user.getUid().startsWith("kakao:"); // 로그인 서버가 붙이는 앞 글자
    }

    /** 카카오는 이메일을 받지 않음 */
    static String accountName(FirebaseUser user) {
        return isKakao(user) ? "카카오" : user.getEmail();
    }

    /** 다음 로그인에서 구글 계정을 다시 고르게 함 */
    static void forgetGoogle(Context context) {
        CredentialManager.create(context).clearCredentialStateAsync(new ClearCredentialStateRequest(),
                new CancellationSignal(), Runnable::run,
                new CredentialManagerCallback<Void, ClearCredentialException>() {
                    @Override
                    public void onResult(Void result) {
                    }

                    @Override
                    public void onError(@NonNull ClearCredentialException e) {
                        Log.w("my_info", "구글 로그인 상태 지우기 실패", e);
                    }
                });
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            finish();
            return;
        }
        setContentView(R.layout.my_info);
        ImageView icon = findViewById(R.id.accountIcon);
        icon.setImageResource(isKakao(user) ? R.drawable.kakao_symbol : R.drawable.google_g);
        icon.setBackgroundResource(isKakao(user) ? R.drawable.account_kakao : R.drawable.account_google);
        ((TextView) findViewById(R.id.accountName)).setText(accountName(user));

        row(R.id.recordRows, "복용 달력", () -> open(intake_calendar.class));
        row(R.id.recordRows, "진료용 약 목록", () -> open(visit_list.class));
        pillCount = row(R.id.recordRows, "복용중인 알약", () -> open(show_pill.class));
        alarmState = row(R.id.noticeRows, "복용 알람", () -> Ui.openNotificationSettings(this, appOff()));
        stockState = row(R.id.noticeRows, "약 떨어짐 알림", () -> {
            if (alarmOff()) {
                Ui.openNotificationSettings(this, appOff());
                return;
            }
            Stock.setNotice(this, !Stock.notice(this));
            showNotices();
        });
        row(R.id.appRows, "개인정보 처리방침", () -> open(privacy_policy.class));
        consentState = row(R.id.appRows, "개인정보 동의", () -> open(privacy_consent.class));
        row(R.id.appRows, "자료 출처와 오픈소스", () -> open(credits.class));
        row(R.id.appRows, "버전", null).setText(version());
    }

    @Override
    protected void onStart() {
        super.onStart();
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            finish();
            return;
        }
        showNotices();
        consentState.setText(privacy_consent.stateText(this));
        FirebaseFirestore.getInstance().collection("Users").document(user.getUid()).collection("Pills").get()
                .addOnSuccessListener(pills -> pillCount.setText(pills.size() + "개"))
                .addOnFailureListener(e -> Log.w("my_info", "알약 수 불러오기 실패", e));
    }

    private void showNotices() {
        alarmState.setText(alarmOff() ? "꺼짐" : "켜짐");
        // 복용 알림에 한 줄로 붙으므로 복용 알림이 꺼져 있으면 같이 꺼짐
        stockState.setText(alarmOff() || !Stock.notice(this) ? "꺼짐" : "켜짐");
    }

    private boolean alarmOff() {
        return appOff() || AlarmReceiver.channelOff(this);
    }

    private boolean appOff() {
        return !NotificationManagerCompat.from(this).areNotificationsEnabled();
    }

    private String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 줄을 하나 넣고 오른쪽 글자 칸을 돌려줌. click이 null이면 누를 수 없는 줄 */
    private TextView row(int parent, String title, Runnable click) {
        ViewGroup list = findViewById(parent);
        View row = getLayoutInflater().inflate(R.layout.info_row, list, false);
        ((TextView) row.findViewById(R.id.rowTitle)).setText(title);
        if (click == null) row.findViewById(R.id.rowNext).setVisibility(View.GONE);
        else row.setOnClickListener(v -> click.run());
        list.addView(row);
        return row.findViewById(R.id.rowValue);
    }

    private void open(Class<?> screen) {
        startActivity(new Intent(this, screen));
        overridePendingTransition(R.transition.anim_slide_in_left, R.transition.anim_slide_out_right);
    }

    public void delete_account_click(View v) {
        open(delete_account.class);
    }

    public void logout_button(View v) {
        FirebaseAuth.getInstance().signOut();
        Ui.cleanCaptures(this, 0);
        forgetGoogle(getApplicationContext());
        // 이 계정의 알람은 저장만 해 두고, 다시 로그인하면 예약
        PillAlarm.scheduleAll(this);
        Toast.makeText(getApplicationContext(), "로그아웃 완료, 이 계정의 알람은 다시 로그인할 때까지 꺼짐",
                Toast.LENGTH_LONG).show();
        startActivity(new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK));
        overridePendingTransition(R.transition.anim_slide_a, R.transition.anim_slide_b);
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
