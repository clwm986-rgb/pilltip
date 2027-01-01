package com.example.pillmasterapp;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TabHost;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;

public class show_detail_before_login extends AppCompatActivity {

    private ListView mlistView;
    private ListViewAdapterDetail adapter;
    private TextView tab2, tab3;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.show_detail_before_login);

        TabHost tabHost = findViewById(R.id.tabHost1);
        tabHost.setup();

        TabHost.TabSpec ts1 = tabHost.newTabSpec("tab1");
        ts1.setContent(R.id.content1);
        ts1.setIndicator("기본 정보");
        tabHost.addTab(ts1);

        TabHost.TabSpec ts2 = tabHost.newTabSpec("tab2");
        ts2.setContent(R.id.content2);
        ts2.setIndicator("효능 효과");
        tabHost.addTab(ts2);

        TabHost.TabSpec ts3 = tabHost.newTabSpec("tab3");
        ts3.setContent(R.id.content3);
        ts3.setIndicator("주의 사항");
        tabHost.addTab(ts3);

        tab2 = findViewById(R.id.tab2);
        tab3 = findViewById(R.id.tab3);

        mlistView = findViewById(R.id.tab1_listView_before);
        adapter = new ListViewAdapterDetail();
        mlistView.setAdapter(adapter);

        long pillId = getIntent().getLongExtra("pillId", -1);

        if (pillId == -1) {
            Toast.makeText(this, "잘못된 접근", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        loadDetail(pillId);
    }

    private void loadDetail(long pillId) {
        new Thread(() -> {
            try {
                Pill found = PillDb.find(this, pillId);
                runOnUiThread(() -> showDetail(found));
            } catch (Exception e) {
                Log.e("show_detail_before_login", "알약 정보 불러오기 실패", e);
                runOnUiThread(() -> showDetail(null));
            }
        }).start();
    }

    private void showDetail(Pill pill) {
        if (isFinishing() || isDestroyed()) return;
        if (pill == null) {
            Toast.makeText(this, "알약 정보 없음", Toast.LENGTH_SHORT).show();
            tab2.setText(Pill.NO_INFO);
            tab3.setText(Pill.NO_INFO);
            return;
        }

        // 성분 칸은 자료에 따로 없고 약 이름의 괄호 안에 들어 있음
        adapter.addItem(pill.name, pill.company, "약 이름 참고", pill.howToUseText());
        tab2.setText(pill.effectText());
        tab3.setText(pill.cautionText());

        ImageView pillImage = findViewById(R.id.imageView_before);
        Glide.with(this)
                .load(pill.imageUrl)
                .placeholder(R.drawable.main_logo)
                .error(R.drawable.main_logo)
                .into(pillImage);
    }

    // 뒤로가기
    public void show_detail_before_login_back(View v) {
        Intent intent = new Intent(getApplicationContext(), MainActivity.class);
        startActivity(intent);
    }
}