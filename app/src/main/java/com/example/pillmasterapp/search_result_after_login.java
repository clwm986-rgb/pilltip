package com.example.pillmasterapp;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ListView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.pillmasterapp.data.PillDto;
import com.example.pillmasterapp.network.RetrofitClient;

import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class search_result_after_login extends AppCompatActivity {

    private ListView mlistView;
    private ListViewAdapterResult adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.search_result);

        adapter = new ListViewAdapterResult();

        mlistView = findViewById(R.id.result_listView);
        mlistView.setAdapter(adapter);

        // 검색 조건 받기
        String shape = getIntent().getStringExtra("shape");
        String color = getIntent().getStringExtra("color");
        String itemName = getIntent().getStringExtra("item_name");

        if (itemName == null) {
            itemName = "";
        }

        loadSearchResults(shape, color, itemName);
    }

    /**
     * Spring Boot 서버 검색
     */
    private void loadSearchResults(
            String shape,
            String color,
            String itemName
    ) {

        RetrofitClient.getApi()
                .searchPills(
                        shape,
                        color,
                        itemName
                )
                .enqueue(new Callback<List<PillDto>>() {

                    @Override
                    public void onResponse(
                            Call<List<PillDto>> call,
                            Response<List<PillDto>> response
                    ) {

                        if (response.isSuccessful()
                                && response.body() != null) {

                            List<PillDto> pills =
                                    response.body();

                            if (pills.isEmpty()) {

                                Toast.makeText(
                                        getApplicationContext(),
                                        "검색 결과가 없습니다",
                                        Toast.LENGTH_SHORT
                                ).show();

                                return;
                            }

                            for (PillDto pill : pills) {

                                adapter.addItem(
                                        pill.getId(),
                                        pill.getImageUrl(),
                                        pill.getName()
                                );
                            }

                            adapter.notifyDataSetChanged();

                            // 상세 페이지 이동
                            mlistView.setOnItemClickListener(
                                    new AdapterView.OnItemClickListener() {

                                        @Override
                                        public void onItemClick(
                                                AdapterView<?> parent,
                                                View view,
                                                int position,
                                                long id
                                        ) {

                                            long selectedId =
                                                    adapter.getItemId(position);

                                            Intent intent =
                                                    new Intent(
                                                            getApplicationContext(),
                                                            show_detail.class
                                                    );

                                            intent.putExtra(
                                                    "pillId",
                                                    selectedId
                                            );

                                            startActivity(intent);

                                            overridePendingTransition(
                                                    R.transition.anim_slide_in_left,
                                                    R.transition.anim_slide_out_right
                                            );
                                        }
                                    });

                        } else {

                            Toast.makeText(
                                    getApplicationContext(),
                                    "응답 실패",
                                    Toast.LENGTH_SHORT
                            ).show();
                        }
                    }

                    @Override
                    public void onFailure(
                            Call<List<PillDto>> call,
                            Throwable t
                    ) {

                        Toast.makeText(
                                getApplicationContext(),
                                "서버 연결 실패: "
                                        + t.getMessage(),
                                Toast.LENGTH_SHORT
                        ).show();
                    }
                });
    }

    /**
     * 뒤로가기
     */
    public void after_back(View v) {

        Intent intent =
                new Intent(
                        getApplicationContext(),
                        after_login.class
                );

        startActivity(intent);

        overridePendingTransition(
                R.transition.anim_slide_a,
                R.transition.anim_slide_b
        );

        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }
}
