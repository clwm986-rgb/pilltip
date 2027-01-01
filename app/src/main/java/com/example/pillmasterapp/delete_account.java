package com.example.pillmasterapp;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.TaskCompletionSource;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.Source;
import com.kakao.sdk.user.UserApiClient;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import kotlin.Unit;

/** 지워지는 것을 보여 주고, 본인 확인을 한 번 더 한 뒤 계정과 기록을 지움 */
public class delete_account extends SocialLogin {

    /** 계정을 지우는 중인지. 그동안 저장한 약은 지울 사람이 없어지므로 저장을 막음. 앱이 꺼지면 저절로 풀림 */
    static boolean erasing = false;

    private FirebaseUser user;
    private boolean partly = false; // 지우기 시작한 뒤인지

    // 지우는 동안 뒤로 나가지 못하게 막음
    private final OnBackPressedCallback hold = new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        user = fAuth.getCurrentUser();
        if (user == null) {
            finish();
            return;
        }
        setContentView(R.layout.delete_account);
        getOnBackPressedDispatcher().addCallback(this, hold);
        boolean kakao = my_info.isKakao(user);
        findViewById(R.id.deleteKakao).setVisibility(kakao ? View.VISIBLE : View.GONE);
        ((TextView) findViewById(R.id.deleteNotice)).setText(
                "본인 확인을 위해 " + (kakao ? "카카오" : "구글") + " 로그인 한 번 더 필요");
    }

    public void delete_click(View v) {
        Ui.confirm(this, "계정 삭제", my_info.accountName(user),
                "이 계정의 알약, 알람, 사진, 복용 기록 삭제\n삭제 후 복구 불가", () -> {
                    if (my_info.isKakao(user)) kakao();
                    else google();
                });
    }

    @Override
    void setBusy(boolean busy) {
        super.setBusy(busy);
        if (!busy) hold.setEnabled(false);
        Button button = findViewById(R.id.deleteButton);
        button.setEnabled(!busy);
        button.setText(busy ? "삭제 중" : "계정 삭제");
        findViewById(R.id.deleteCancel).setEnabled(!hold.isEnabled());
    }

    // 본인 확인을 기다리는 동안 나가거나 계정이 바뀌면 지우지 않음
    @Override
    boolean ignored() {
        return super.ignored() || !isSame(user.getUid());
    }

    private boolean isSame(String uid) {
        FirebaseUser now = fAuth.getCurrentUser();
        return now != null && now.getUid().equals(uid);
    }

    @Override
    void onGoogle(AuthCredential credential) {
        // 다른 구글 계정을 고르면 거절됨
        erase(user.reauthenticate(credential));
    }

    @Override
    void onKakao(String token) {
        // 다른 카카오 계정으로 바꿔 들어가 그 계정을 지우지 않게 먼저 확인
        UserApiClient.getInstance().accessTokenInfo((info, error) -> {
            if (error != null) fail(error);
            else if (ignored()) forgetKakao();
            else if (!user.getUid().equals("kakao:" + info.getId())) fail(new OtherAccount());
            else erase(fAuth.signInWithCustomToken(token));
            return Unit.INSTANCE;
        });
    }

    private static class OtherAccount extends Exception {
    }

    private static class NoSpace extends Exception {
    }

    /** 중간에 실패하면 계정이 남아 다시 지울 수 있게 계정을 맨 나중에 지움 */
    private void erase(Task<?> confirmed) {
        Context app = getApplicationContext();
        String uid = user.getUid();
        boolean kakao = my_info.isKakao(user);
        boolean[] over = {false}; // 실패를 알린 뒤 늦게 이어지지 않게 함
        partly = false;
        erasing = true;
        hold.setEnabled(true);
        setBusy(true);
        confirmed.onSuccessTask(done -> {
            check(uid);
            // 인터넷이 끊기면 Firestore는 답하지 않음
            return Tasks.withTimeout(erasePills(uid, over), 30, TimeUnit.SECONDS);
        }).onSuccessTask(done -> {
            check(uid);
            partly = true;
            // 알람이 남았으면 먹은 기록도 남김. 기록만 지우면 이미 먹은 약이 다시 울림
            if (!PillAlarm.deleteMine(app, uid) || !IntakeLog.deleteMine(app, uid)) throw new NoSpace();
            Ui.cleanCaptures(app, 0);
            return kakao ? unlink() : Tasks.forResult(null);
        }).onSuccessTask(done -> {
            check(uid);
            return fAuth.getCurrentUser().delete();
        }).addOnCompleteListener(done -> {
            erasing = false;
            if (!done.isSuccessful()) {
                over[0] = true;
                fail(done.getException());
                return;
            }
            // 지우는 사이 알림으로 나가 새로 만든 알람까지 지움
            PillAlarm.deleteMine(app, uid);
            IntakeLog.deleteMine(app, uid);
            privacy_consent.forget(app, uid);
            my_info.forgetGoogle(app);
            PillAlarm.scheduleAll(app);
            Toast.makeText(app, "계정 삭제 완료", Toast.LENGTH_LONG).show();
            app.startActivity(Ui.home(app)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK));
        });
    }

    /** 그사이 로그아웃했거나 다른 계정으로 로그인했으면 멈춤 */
    private void check(String uid) throws OtherAccount {
        if (!isSame(uid)) throw new OtherAccount();
    }

    private static class Over extends Exception {
    }

    private Task<Void> erasePills(String uid, boolean[] over) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        // 지난번에 못 보낸 삭제가 남은 채 계정을 지우면 서버에 알약이 남으므로 먼저 기다림
        return db.waitForPendingWrites().onSuccessTask(done -> {
            if (over[0]) throw new Over();
            return db.collection("Users").document(uid).collection("Pills").get(Source.SERVER);
        }).onSuccessTask(saved -> {
            if (over[0]) throw new Over();
            check(uid);
            List<Task<Void>> deleting = new ArrayList<>();
            for (DocumentSnapshot pill : saved) {
                partly = true;
                deleting.add(pill.getReference().delete());
            }
            return Tasks.whenAll(deleting);
        });
    }

    private static Task<Void> unlink() {
        TaskCompletionSource<Void> result = new TaskCompletionSource<>();
        UserApiClient.getInstance().unlink(error -> {
            if (error == null) result.setResult(null);
            else result.setException(new Exception(error));
            return Unit.INSTANCE;
        });
        return result.getTask();
    }

    @Override
    String failTitle() {
        return "계정 삭제 실패";
    }

    @Override
    String errorText(Throwable e) {
        boolean other = e instanceof OtherAccount || e instanceof FirebaseAuthException
                && "ERROR_USER_MISMATCH".equals(((FirebaseAuthException) e).getErrorCode());
        boolean offline = e instanceof TimeoutException || e instanceof FirebaseFirestoreException
                && ((FirebaseFirestoreException) e).getCode() == FirebaseFirestoreException.Code.UNAVAILABLE;
        return (partly ? "일부만 삭제됨, " : "") + (other ? "지금 로그인된 계정으로 확인 필요"
                : offline ? "인터넷 연결 확인 후 재시도 필요"
                : e instanceof NoSpace ? "휴대폰 저장 공간 확인 후 재시도 필요" : super.errorText(e));
    }

    public void after_back(View v) {
        if (!hold.isEnabled()) finish();
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(R.transition.anim_slide_a, R.transition.anim_slide_b);
    }
}
