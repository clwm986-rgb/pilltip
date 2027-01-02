package com.example.pillmasterapp;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TabHost;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;

public class saved_pill extends AppCompatActivity {

    /** 삭제하는 동안 화면을 돌려도 끝나면 목록으로 가게 남겨 둠 */
    public static class Deleting extends ViewModel {
        /** 지우는 중이면 true, 거절되면 false */
        final MutableLiveData<Boolean> running = new MutableLiveData<>();
        final MutableLiveData<Boolean> done = new MutableLiveData<>();
    }

    private Deleting deleting;
    private LinearLayout tab2;
    private LinearLayout tab3;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.saved_pill);

        TabHost tabHost1 = findViewById(R.id.saved_tabHost1);
        tabHost1.setup();

        Ui.addTab(tabHost1, "기본 정보", R.id.saved_content1);
        Ui.addTab(tabHost1, "효능·효과", R.id.saved_content2);
        Ui.addTab(tabHost1, "주의사항", R.id.saved_content3);
        tab2 = findViewById(R.id.saved_tab2);
        tab3 = findViewById(R.id.saved_tab3);

        deleting = new ViewModelProvider(this).get(Deleting.class);
        deleting.running.observe(this, running -> findViewById(R.id.saved_deleteButton).setEnabled(!running));
        deleting.done.observe(this, done -> {
            startActivity(new Intent(this, show_pill.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));
            finish();
        });

        // Intent에서 알약 이름 받기
        String pillName = getIntent().getStringExtra("pillName");

        if (pillName == null || pillName.isEmpty()) {
            Ui.showPill(this, "제품명 없음", null, tab2, tab3);
            return;
        }

        loadPillDetail(pillName, getIntent().getLongExtra("itemSeq", 0));
    }

    // 설명은 앱 안의 알약 자료에서 읽음. 예전에 저장한 알약은 번호 없이 이름만 있음
    private void loadPillDetail(String pillName, long itemSeq) {
        new Thread(() -> {
            Pill found = null;
            try {
                found = itemSeq != 0 ? PillDb.find(this, itemSeq) : PillDb.findByName(this, pillName);
                if (found != null) found.care = PillCare.load(this, found.id);
            } catch (Exception e) {
                Log.e("saved_pill", "알약 정보 불러오기 실패", e);
            }
            Pill pill = found;
            runOnUiThread(() -> showDetail(pillName, pill));
        }).start();
    }

    private void showDetail(String pillName, Pill pill) {
        if (isFinishing() || isDestroyed()) return;
        Ui.showPill(this, pillName, pill, tab2, tab3);
    }

    public void back_button(View v) {
        finish();
        overridePendingTransition(
                R.transition.anim_slide_a,
                R.transition.anim_slide_b
        );
    }

    public void delete_button(View v) {
        String name = getIntent().getStringExtra("nickname");
        if (name == null || name.isEmpty()) name = getIntent().getStringExtra("pillName");
        int alarmId = PillAlarm.id(getIntent().getStringExtra("pillId"));
        Ui.confirmDelete(this, name, PillAlarm.load(this, alarmId), this::deletePill);
    }

    private void deletePill() {
        String pillId = getIntent().getStringExtra("pillId");
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (pillId == null || user == null) {
            Toast.makeText(this, "로그인 후 이용 가능", Toast.LENGTH_SHORT).show();
            return;
        }
        // 답을 기다리다 앱이 꺼져도 알람이 남지 않게 먼저 끄고, 거절되면 되돌림
        int alarmId = PillAlarm.id(pillId);
        String savedAlarm = PillAlarm.prefs(this).getString(String.valueOf(alarmId), null);
        if (!PillAlarm.turnOff(this, alarmId)) {
            Toast.makeText(this, "약 삭제 실패, 저장 공간 확인 필요", Toast.LENGTH_LONG).show();
            return;
        }

        // 인터넷이 없으면 Firestore가 답하지 않음. 삭제는 연결된 뒤 자동으로 이어짐
        // 화면을 돌리면 이 화면은 사라지므로 아래에서는 화면 대신 state를 씀
        Context app = getApplicationContext();
        Deleting state = deleting;
        state.running.setValue(true);
        Handler handler = new Handler(Looper.getMainLooper());
        handler.postDelayed(() -> finishDelete(app, state, alarmId, "휴대폰에서 삭제 완료\n인터넷 연결 후 계정에서도 삭제"), 7000);

        FirebaseFirestore.getInstance().collection("Users").document(user.getUid())
                .collection("Pills").document(pillId)
                .delete()
                .addOnSuccessListener(done -> {
                    handler.removeCallbacksAndMessages(null);
                    finishDelete(app, state, alarmId, "약 삭제 완료");
                })
                .addOnFailureListener(e -> {
                    handler.removeCallbacksAndMessages(null);
                    Log.e("saved_pill", "알약 삭제 실패", e);
                    state.running.setValue(false);
                    PillAlarm.restore(app, alarmId, savedAlarm);
                    Toast.makeText(app, "약 삭제 실패, 다시 시도 필요", Toast.LENGTH_SHORT).show();
                });
    }

    private static void finishDelete(Context app, Deleting state, int alarmId, String message) {
        PillAlarm.delete(app, alarmId);
        Toast.makeText(app, message, Toast.LENGTH_LONG).show();
        state.done.setValue(true);
    }
}
