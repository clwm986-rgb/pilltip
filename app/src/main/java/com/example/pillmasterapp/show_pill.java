package com.example.pillmasterapp;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.widget.ListView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.MetadataChanges;

import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class show_pill extends AppCompatActivity {

    public static String saved_pill;

    private ListView mlistView;
    private ListViewAdapter adapter;
    private ListenerRegistration listening;
    private final Runnable offline =
            () -> Ui.state(this, R.drawable.ic_wifi_off, "인터넷 연결 확인 필요", this::load);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.show_pill);

        adapter = new ListViewAdapter();
        mlistView = findViewById(R.id.listview1);
        mlistView.setAdapter(adapter);
    }

    // 돌아올 때마다 다시 읽고, 보는 동안 지워지거나 바뀐 것도 바로 반영
    @Override
    protected void onStart() {
        super.onStart();
        load();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (listening != null) listening.remove();
        mlistView.removeCallbacks(offline);
    }

    private void load() {
        if (FirebaseAuth.getInstance().getCurrentUser() == null) {
            Ui.state(this, R.drawable.ic_info, "로그인 후 이용 가능", null);
            return;
        }
        if (adapter.getCount() == 0) Ui.loading(this, "약 목록 불러오는 중");

        FirebaseFirestore db = FirebaseFirestore.getInstance();
        String uid = FirebaseAuth.getInstance().getCurrentUser().getUid();

        if (listening != null) listening.remove();
        listening = db.collection("Users").document(uid).collection("Pills")
                .addSnapshotListener(MetadataChanges.INCLUDE, (querySnapshot, e) -> {
                    mlistView.removeCallbacks(offline);
                    adapter.clear();
                    adapter.notifyDataSetChanged();
                    if (e != null) {
                        Log.e("show_pill", "알약 목록 불러오기 실패", e);
                        Ui.state(this, R.drawable.ic_info, "약 목록 불러오기 실패", this::load);
                        return;
                    }

                    if (querySnapshot.isEmpty()) {
                        // 서버 확인 전이거나 인터넷이 끊기면 빈 목록이 먼저 옴. 잠시 기다려도 답이 없으면 끊긴 것
                        if (querySnapshot.getMetadata().isFromCache()) {
                            Ui.loading(this, "약 목록 불러오는 중");
                            mlistView.postDelayed(offline, 5000);
                        } else {
                            Ui.state(this, R.drawable.ic_pill_gray, "복용 중인 약 없음", null);
                        }
                        return;
                    }
                    Ui.hideState(this);

                    List<String> ids = new ArrayList<>();
                    Map<ListViewItem, Long> noPhoto = new HashMap<>();
                    List<Long> itemSeqs = new ArrayList<>();
                    List<String> names = new ArrayList<>();
                    List<String> nicknames = new ArrayList<>();
                    for (DocumentSnapshot doc : querySnapshot) names.add(doc.getString("pill_name"));
                    for (DocumentSnapshot doc : querySnapshot) {

                        String name = doc.getString("pill_name");
                        String nickname = doc.getString("nickname");
                        String imageUrl = doc.getString("imageUrl");
                        // 앱을 다시 설치했거나 다른 휴대폰이면 서버에 적힌 사진 파일이 없음
                        if (ListViewAdapter.isFile(imageUrl) && !new File(Uri.parse(imageUrl).getPath()).exists()) imageUrl = null;

                        ids.add(doc.getId());
                        nicknames.add(nickname);
                        Long itemSeq = doc.getLong("item_seq");
                        itemSeqs.add(itemSeq == null ? 0 : itemSeq);
                        // 같은 약을 시간별로 등록했으면 시간으로 구분
                        boolean repeated = Collections.frequency(names, name) > 1;
                        ListViewItem item = adapter.addItem(name, nickname, imageUrl, repeated ? alarmTime(doc.getId()) : "");
                        if ((imageUrl == null || imageUrl.isEmpty()) && itemSeq != null) noPhoto.put(item, itemSeq);
                    }

                    adapter.notifyDataSetChanged();
                    showOfficialPhotos(noPhoto);

                    mlistView.setOnItemClickListener((parent, view, position, id) -> {

                        saved_pill = adapter.getPillName(position);

                        Intent intent = new Intent(getApplicationContext(), saved_pill.class);
                        intent.putExtra("pillName", saved_pill);
                        intent.putExtra("pillId", ids.get(position));
                        intent.putExtra("nickname", nicknames.get(position));
                        intent.putExtra("itemSeq", itemSeqs.get(position));

                        startActivity(intent);

                        overridePendingTransition(
                                R.transition.anim_slide_in_left,
                                R.transition.anim_slide_out_right
                        );
                    });

                });
    }

    /** 직접 찍은 사진이 없는 약은 식약처 사진을 보여 줌 */
    private void showOfficialPhotos(Map<ListViewItem, Long> pills) {
        if (pills.isEmpty()) return;
        new Thread(() -> {
            try {
                Map<ListViewItem, String> urls = new HashMap<>();
                for (Map.Entry<ListViewItem, Long> entry : pills.entrySet()) {
                    Pill pill = PillDb.find(this, entry.getValue());
                    if (pill != null) urls.put(entry.getKey(), pill.imageUrl);
                }
                runOnUiThread(() -> {
                    for (Map.Entry<ListViewItem, String> entry : urls.entrySet()) entry.getKey().setImageUrl(entry.getValue());
                    if (!isDestroyed()) adapter.notifyDataSetChanged();
                });
            } catch (Exception e) {
                Log.e("show_pill", "알약 사진 불러오기 실패", e);
            }
        }).start();
    }

    /** 이 휴대폰에 저장된 알람 시각. 없으면 "" */
    private String alarmTime(String id) {
        JSONObject alarm = PillAlarm.load(this, PillAlarm.id(id));
        return alarm == null ? "" : PillAlarm.timeText(alarm);
    }

    public void after_back(android.view.View v) {
        finish();
        overridePendingTransition(R.transition.anim_slide_a, R.transition.anim_slide_b);
    }
}