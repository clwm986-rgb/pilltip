package com.example.pillmasterapp;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ListView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.util.List;

public class name_search_result extends AppCompatActivity {

    ListView mlistView;
    ListViewAdapterResult adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.name_search_result);

        mlistView = findViewById(R.id.result_listView);
        adapter = new ListViewAdapterResult();
        mlistView.setAdapter(adapter);

        String pillName = getIntent().getStringExtra("pillName");

        if (pillName != null && !pillName.trim().isEmpty()) {
            search(pillName);
        } else {
            Ui.state(this, R.drawable.ic_search_gray, "약 이름 입력 필요", null);
        }

        mlistView.setOnItemClickListener((parent, view, position, id) -> {
            Intent intent = new Intent(this, show_detail.class);
            intent.putExtra("pillId", adapter.getItemId(position));
            startActivity(intent);
        });
    }

    // 뒤로가기 버튼 클릭 시
    public void after_back(View v) {
        finish();
    }

    private void search(String pillName) {
        Ui.loading(this, "약 검색 중");
        new Thread(() -> {
            try {
                List<Pill> pills = PillDb.searchByName(this, pillName);
                runOnUiThread(() -> showResult(pills));
            } catch (Exception e) {
                Log.e("name_search_result", "검색 실패", e);
                runOnUiThread(() -> Ui.state(this, R.drawable.ic_info, "약 검색 실패", () -> search(pillName)));
            }
        }).start();
    }

    private void showResult(List<Pill> pills) {
        if (pills.isEmpty()) {
            Ui.state(this, R.drawable.ic_search_gray, "검색 결과 없음", null);
            return;
        }
        Ui.hideState(this);
        for (Pill pill : pills) adapter.addItem(pill.id, pill.imageUrl, pill.name);
        adapter.notifyDataSetChanged();

        if (pills.size() == PillDb.LIMIT) {
            Toast.makeText(this, "검색 결과 중 " + PillDb.LIMIT + "개만 표시", Toast.LENGTH_SHORT).show();
        }
    }
}
