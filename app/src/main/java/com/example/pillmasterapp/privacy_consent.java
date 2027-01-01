package com.example.pillmasterapp;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 개인정보 수집·이용 동의. 로그인하기 전에 받고, 전부터 로그인해 있던 사람에게는 앱을 열 때 한 번 물음.
 * 동의한 때와 글의 버전은 이 휴대폰에 계정마다 남김.
 */
public class privacy_consent extends AppCompatActivity {

    private static final String PENDING = "pending"; // 동의했지만 아직 로그인하지 않음

    private CheckBox[] boxes;

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("privacy_consent", Context.MODE_PRIVATE);
    }

    /** 로그인하려고 방금 동의했는지 */
    static boolean isPending(Context context) {
        return isCurrent(context, prefs(context).getString(PENDING, ""));
    }

    static void clearPending(Context context) {
        prefs(context).edit().remove(PENDING).apply();
    }

    /** 지금 로그인한 계정이 지금 글에 동의했는지. 동의 전에는 서버에 약을 저장하지 않음 */
    static boolean given(Context context) {
        return isCurrent(context, record(context));
    }

    /** 예: "2027-01-02 동의" */
    static String stateText(Context context) {
        String record = record(context);
        if (!isCurrent(context, record)) return "동의 전";
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US)
                .format(new Date(Long.parseLong(record.split(",")[1]))) + " 동의";
    }

    /** 전부터 로그인해 있어 아직 묻지 않았는지 */
    static boolean shouldAsk(Context context) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user != null && !given(context)
                && !PrivacyText.version(context).equals(prefs(context).getString("asked " + user.getUid(), ""));
    }

    static void forget(Context context, String uid) {
        prefs(context).edit().remove(uid).remove("asked " + uid).apply();
    }

    private static boolean isCurrent(Context context, String record) {
        return record.startsWith(PrivacyText.version(context) + ",");
    }

    /** "버전,동의한 때". 로그인하면서 한 동의는 이때 계정에 붙임 */
    private static String record(Context context) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return "";
        String pending = prefs(context).getString(PENDING, "");
        if (!pending.isEmpty()) {
            prefs(context).edit().putString(user.getUid(), pending).remove(PENDING).apply();
        }
        return prefs(context).getString(user.getUid(), "");
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.privacy_consent);
        boxes = new CheckBox[]{findViewById(R.id.agreeAge), findViewById(R.id.agreePersonal),
                findViewById(R.id.agreeHealth)};
        Button agree = findViewById(R.id.agreeButton);
        if (FirebaseAuth.getInstance().getCurrentUser() != null) agree.setText("동의");
        if (given(this)) { // 내 정보에서 동의한 내용을 다시 볼 때
            agree.setVisibility(View.GONE);
            for (CheckBox box : boxes) {
                box.setChecked(true);
                box.setEnabled(false);
            }
            return;
        }
        for (CheckBox box : boxes) box.setOnCheckedChangeListener((button, checked) -> showButton());
        showButton();
    }

    @Override
    protected void onRestoreInstanceState(Bundle state) {
        super.onRestoreInstanceState(state);
        showButton();
    }

    private void showButton() {
        boolean all = true;
        for (CheckBox box : boxes) all &= box.isChecked();
        View agree = findViewById(R.id.agreeButton);
        agree.setEnabled(all);
        agree.setAlpha(all ? 1 : .4f);
    }

    public void agree_click(View v) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        prefs(this).edit().putString(user == null ? PENDING : user.getUid(),
                PrivacyText.version(this) + "," + System.currentTimeMillis()).apply();
        setResult(RESULT_OK);
        finish();
    }

    public void personal_click(View v) {
        showPart("개인정보 수집·이용 동의");
    }

    public void health_click(View v) {
        showPart("민감정보 수집·이용 동의");
    }

    private void showPart(String title) {
        View view = getLayoutInflater().inflate(R.layout.privacy_part, null);
        PrivacyText.showPart((ViewGroup) view.findViewById(R.id.partText), "consent.md", "내용 보기: " + title);
        new AlertDialog.Builder(this).setTitle(title).setView(view).setPositiveButton("닫기", null).show();
    }

    public void policy_click(View v) {
        startActivity(new Intent(this, privacy_policy.class));
        overridePendingTransition(R.transition.anim_slide_in_left, R.transition.anim_slide_out_right);
    }

    public void after_back(View v) {
        finish();
    }

    @Override
    public void finish() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        // 동의하지 않고 나가면 같은 글로는 저절로 다시 묻지 않음. 내 정보에서 동의할 수 있음
        if (user != null && !given(this)) {
            prefs(this).edit().putString("asked " + user.getUid(), PrivacyText.version(this)).apply();
        }
        super.finish();
        overridePendingTransition(R.transition.anim_slide_a, R.transition.anim_slide_b);
    }
}
