package com.example.pillmasterapp;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TabHost;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;

public class show_detail extends AppCompatActivity {

    private LinearLayout tab2, tab3;
    private Pill pill;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.show_detail);

        // 탭 설정
        TabHost tabHost1 = findViewById(R.id.tabHost1);
        tabHost1.setup();

        Ui.addTab(tabHost1, "기본 정보", R.id.content1);
        Ui.addTab(tabHost1, "효능 효과", R.id.content2);
        Ui.addTab(tabHost1, "주의 사항", R.id.content3);
        tab2 = findViewById(R.id.tab2);
        tab3 = findViewById(R.id.tab3);

        // 검색 화면에서 전달받은 알약 번호 또는 이름
        long pillId = getIntent().getLongExtra("pillId", -1);
        String pillName = getIntent().getStringExtra("pillName");

        if (pillId != -1 || pillName != null) {
            loadDetail(pillId, pillName);
        } else {
            showDetail(null);
        }
    }

    // 뒤로가기 버튼 클릭 시
    public void show_detail_back(View v) {
        finish();
    }

    // 알약 등록하기 버튼 클릭 시: 보고 있던 알약을 등록 화면으로 전달
    public void add_pill(View v) {
        if (pill == null) {
            Toast.makeText(this, "알약 정보 없음", Toast.LENGTH_SHORT).show();
            return;
        }

        Intent intent = new Intent(this, add_pill_user.class);
        intent.putExtra("pillName", pill.name);
        intent.putExtra("company", pill.company);
        intent.putExtra("itemSeq", pill.id);
        startActivity(intent);
    }

    private void loadDetail(long pillId, String pillName) {
        new Thread(() -> {
            try {
                Pill found = pillId != -1 ? PillDb.find(this, pillId) : PillDb.findByName(this, pillName);
                if (found != null) found.care = PillCare.load(this, found.id);
                runOnUiThread(() -> showDetail(found));
            } catch (Exception e) {
                Log.e("show_detail", "알약 정보 불러오기 실패", e);
                runOnUiThread(() -> showDetail(null));
            }
        }).start();
    }

    private void showDetail(Pill pill) {
        if (isFinishing() || isDestroyed()) return;
        if (pill == null) {
            Toast.makeText(this, "알약 정보 없음", Toast.LENGTH_SHORT).show();
            Ui.showPill(this, null, null, tab2, tab3);
            return;
        }
        this.pill = pill;

        Ui.showPill(this, pill.name, pill, tab2, tab3);

        ImageView pillImage = findViewById(R.id.imageView4);
        pillImage.setClipToOutline(true);
        Glide.with(this)
                .load(pill.imageUrl)
                .placeholder(R.drawable.pill_placeholder)
                .error(R.drawable.pill_placeholder)
                .into(pillImage);
    }
}
