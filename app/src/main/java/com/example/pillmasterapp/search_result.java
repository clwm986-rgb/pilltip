package com.example.pillmasterapp;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.util.List;
import java.util.Locale;

/** 글자, 모양, 색이 비슷한 후보 약 목록 */
public class search_result extends AppCompatActivity {

    private static final int PAGE = 20;

    private ListViewAdapterResult adapter;
    private ListView listView;
    private View more;
    private Button moreButton;
    private PillDb.LookResult found;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.search_result);

        listView = findViewById(R.id.result_listView);
        more = getLayoutInflater().inflate(R.layout.result_more, listView, false);
        moreButton = more.findViewById(R.id.result_more);
        moreButton.setOnClickListener(v -> showMore());
        adapter = new ListViewAdapterResult();
        listView.setAdapter(adapter);
        listView.setOnItemClickListener((parent, view, position, id) -> {
            Intent intent = new Intent(this, show_detail.class);
            intent.putExtra("pillId", id);
            startActivity(intent);
        });
        search();
    }

    private void search() {
        Ui.loading(this, "약 검색 중");

        Intent in = getIntent();
        String front = in.getStringExtra("front");
        String back = in.getStringExtra("back");
        String shape = in.getStringExtra("shape");
        String color = in.getStringExtra("color");
        String twoColors = in.getStringExtra("twoColors");
        List<String> alike = in.getStringArrayListExtra("alike"); // 사진과 비슷한 약

        new Thread(() -> {
            try {
                PillDb.LookResult result = new PillDb.LookResult();
                if (alike != null) result.ids.addAll(alike);
                else result = PillDb.searchByLook(this, front, back, shape, color, twoColors);
                PillDb.LookResult ready = result;
                List<Pill> pills = PillDb.findAll(this, page(ready, 0));
                runOnUiThread(() -> {
                    found = ready;
                    addPills(pills);
                });
            } catch (Exception e) {
                Log.e("search_result", "검색 실패", e);
                runOnUiThread(() -> Ui.state(this, R.drawable.ic_info, "약 검색 실패", this::search));
            }
        }).start();
    }

    private static List<String> page(PillDb.LookResult result, int from) {
        return result.ids.subList(from, Math.min(from + PAGE, result.ids.size()));
    }

    private void showMore() {
        moreButton.setEnabled(false);
        List<String> ids = page(found, adapter.getCount());
        new Thread(() -> {
            try {
                List<Pill> pills = PillDb.findAll(this, ids);
                runOnUiThread(() -> addPills(pills));
            } catch (Exception e) {
                Log.e("search_result", "더 보기 실패", e);
                runOnUiThread(() -> {
                    moreButton.setEnabled(true);
                    Toast.makeText(getApplicationContext(), "추가 목록 불러오기 실패", Toast.LENGTH_SHORT).show();
                });
            }
        }).start();
    }

    private void addPills(List<Pill> pills) {
        if (pills.isEmpty()) {
            Ui.state(this, R.drawable.ic_search_gray, "검색 결과 없음", null);
            return;
        }
        Ui.hideState(this);
        for (Pill pill : pills) adapter.addItem(pill.id, pill.imageUrl, pill.name);
        adapter.notifyDataSetChanged();
        moreButton.setEnabled(true);
        int shown = adapter.getCount(), all = found.ids.size();
        if (shown == all) listView.removeFooterView(more);
        else if (listView.getFooterViewsCount() == 0) listView.addFooterView(more, null, false);

        String text = "유사한 약 목록, 실제 약과 비교 필요";
        if (shown < all) {
            text += String.format(Locale.KOREA, shown < found.best ? "\n가장 유사한 약 %,d개 중 %,d개 표시"
                    : "\n유사한 약 %,d개 중 %,d개 표시", shown < found.best ? found.best : all, shown);
            Intent in = getIntent();
            if ((in.getStringExtra("front") + in.getStringExtra("back")).isEmpty()) {
                text += "\n글자 입력 시 더 정확한 검색 가능";
            }
        }
        TextView notice = findViewById(R.id.result_notice);
        notice.setText(Ui.headline(text));
        notice.setVisibility(View.VISIBLE);
    }

    public void after_back(View v) {
        finish();
    }
}
