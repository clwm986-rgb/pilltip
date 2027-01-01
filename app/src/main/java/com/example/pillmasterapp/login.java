package com.example.pillmasterapp;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import com.google.android.gms.tasks.Task;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.AuthResult;
import com.google.firebase.auth.FirebaseAuth;

public class login extends SocialLogin {

    private static final int GOOGLE = 101, KAKAO = 102;

    // 기다리는 동안 화면을 돌리거나 홈에 나갔다 와도 로그인되면 첫 화면으로 이동
    private final FirebaseAuth.AuthStateListener goHome = auth -> {
        if (auth.getCurrentUser() == null) return;
        // 로그인 전 화면으로 되돌아가지 않게 비움
        startActivity(Ui.home(this).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK));
        overridePendingTransition(R.transition.anim_slide_in_left, R.transition.anim_slide_out_right);
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.login);
        // 지난번에 동의만 하고 나간 사람과 지금 로그인하는 사람이 다를 수 있음
        if (savedInstanceState == null) privacy_consent.clearPending(this);
    }

    @Override
    protected void onStart() {
        super.onStart();
        fAuth.addAuthStateListener(goHome);
    }

    @Override
    protected void onStop() {
        super.onStop();
        fAuth.removeAuthStateListener(goHome);
    }

    public void google_button(View v) {
        if (agreed(GOOGLE)) google();
    }

    public void kakao_button(View v) {
        if (agreed(KAKAO)) kakao();
    }

    /** 개인정보 동의를 아직 안 했으면 먼저 받음. 동의하고 돌아오면 누른 로그인을 이어서 함 */
    private boolean agreed(int way) {
        if (privacy_consent.isPending(this)) return true;
        startActivityForResult(new Intent(this, privacy_consent.class), way);
        overridePendingTransition(R.transition.anim_slide_in_left, R.transition.anim_slide_out_right);
        return false;
    }

    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (result != RESULT_OK || fAuth.getCurrentUser() != null) return;
        if (code == GOOGLE) google();
        else if (code == KAKAO) kakao();
    }

    public void policy_click(View v) {
        startActivity(new Intent(this, privacy_policy.class));
        overridePendingTransition(R.transition.anim_slide_in_left, R.transition.anim_slide_out_right);
    }

    // 취소하거나 실패하면 앞사람의 동의로 다른 사람이 로그인하지 않게 다시 받음
    @Override
    void setBusy(boolean busy) {
        super.setBusy(busy);
        // 이미 나간 화면의 늦은 실패는 새로 받은 동의를 지우지 않게 함
        if (!busy && !isFinishing()) privacy_consent.clearPending(this);
    }

    // 늦게 온 결과가 그사이 로그인한 다른 계정을 덮지 않게 함
    @Override
    boolean ignored() {
        return super.ignored() || fAuth.getCurrentUser() != null;
    }

    @Override
    void onGoogle(AuthCredential credential) {
        finishLogin(fAuth.signInWithCredential(credential));
    }

    @Override
    void onKakao(String token) {
        forgetKakao();
        finishLogin(fAuth.signInWithCustomToken(token));
    }

    private void finishLogin(Task<AuthResult> task) {
        Context app = getApplicationContext();
        // 화면을 나가도 알람이 켜지게 화면에 묶지 않음
        task.addOnCompleteListener(done -> {
            if (!done.isSuccessful()) {
                fail(done.getException());
                return;
            }
            PillAlarm.scheduleAll(app); // 이 계정의 알람 다시 켜기
            Toast.makeText(app, "로그인 성공!", Toast.LENGTH_SHORT).show();
        });
    }

    public void login_back(View v) {
        finish();
    }
}
