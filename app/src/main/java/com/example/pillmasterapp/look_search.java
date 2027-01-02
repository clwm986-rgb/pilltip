package com.example.pillmasterapp;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.util.Consumer;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;

import java.io.File;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** 알약에 새겨진 글자, 모양, 색으로 찾는 화면 */
public class look_search extends AppCompatActivity {

    // 첫 칸은 모를 때 고르는 값
    private static final String[] SHAPES = {"모름", "원형", "타원형", "장방형", "팔각형", "사각형",
            "삼각형", "마름모형", "육각형", "오각형", "반원형", "기타"};
    private static final String[] COLORS = {"모름", "하양", "분홍", "노랑", "주황", "갈색", "파랑",
            "연두", "초록", "빨강", "회색", "보라", "청록", "자주", "검정", "남색", "투명"};

    // shortcut: 두 글자 이상이고 이 값을 넘어도 네 번에 한 번쯤 틀림, 모델을 바꾸면 다시 재기
    private static final float MIN_CONFIDENCE = 0.936f;

    private EditText front, back;
    private Spinner shape, color1, color2;
    private String shapes, colors; // 사진에서 읽은 값. "원형,타원형"처럼 여러 개
    private ArrayList<String> alike; // 사진과 비슷한 약의 번호. 못 골랐으면 null
    private ArrayList<String> others; // 읽은 글자가 틀렸을 때의 후보
    private String readText = ""; // 사진에서 읽어 넣은 글자
    private float[] mark;
    private Reading reading;

    /** 화면을 돌려도 이어지는 사진 읽기 */
    public static class Reading extends ViewModel {
        private static final ExecutorService ONE = Executors.newSingleThreadExecutor(); // 한 번에 한 장만
        /** 읽은 알약. 실패하면 null. 읽는 중이 아니면 이 칸 자체가 null */
        MutableLiveData<List<PillReader.Result>> pills;
        /** 읽은 알약의 자리. PillMark 참고 */
        volatile float[] mark;
        /** 사진과 비슷한 약의 번호. 못 골랐으면 null */
        volatile ArrayList<String> alike;
        /** 읽은 글자가 틀렸다고 보고 고른 후보. 화면에 넣을 글자가 없으면 alike와 같음 */
        volatile ArrayList<String> others;
        private Future<?> job;

        void start(Context app, String path) {
            MutableLiveData<List<PillReader.Result>> result = pills = new MutableLiveData<>();
            job = ONE.submit(() -> {
                try (PillReader reader = new PillReader(app)) {
                    result.postValue(read(app, reader, path, 4096));
                } catch (Exception | OutOfMemoryError e) {
                    Log.e("look_search", "사진 읽기 실패", e);
                    result.postValue(null);
                }
            });
        }

        private List<PillReader.Result> read(Context app, PillReader reader, String path, int size) throws Exception {
            try {
                Bitmap photo = Ui.loadPhoto(app, Uri.fromFile(new File(path)), size);
                if (photo == null) throw new IOException("사진 파일이 깨짐");
                PillReader.stopIfCancelled();
                List<PillReader.Result> read = reader.read(photo);
                if (!read.isEmpty() && !known(app, read.get(0).text)) { // 자료에 없는 글자는 잘못 읽은 것
                    PillReader.Result r = read.get(0);
                    read.set(0, new PillReader.Result(r.box, "", r.shapes, r.colors, r.confidence, r.score));
                }
                alike = read.isEmpty() ? null : alike(app, read.get(0).score, "");
                others = read.isEmpty() || !sure(read.get(0)) ? alike : alike(app, read.get(0).score, read.get(0).text);
                if (!read.isEmpty()) mark = PillMark.place(read.get(0).box, photo.getWidth(), photo.getHeight());
                return read;
            } catch (OutOfMemoryError e) {
                if (size <= 1024) throw e;
                Log.w("look_search", "메모리 부족, 사진을 줄여 다시 읽음", e);
            }
            return read(app, reader, path, size / 2);
        }

        /** 못 고르면 null. 그때는 글자, 모양, 색으로 찾음 */
        private static ArrayList<String> alike(Context app, PhotoScore score, String wrong) throws InterruptedIOException {
            try {
                return PillDb.searchByPhoto(app, score, wrong);
            } catch (InterruptedIOException e) {
                throw e; // 화면을 나가면 다음 계산도 하지 않음
            } catch (Exception e) {
                Log.e("look_search", "비슷한 약 고르기 실패", e);
                return null;
            }
        }

        /** 자료를 못 읽으면 확인할 수 없으므로 글자만 비우고 모양과 색은 그대로 씀 */
        private static boolean known(Context app, String text) {
            try {
                return PillDb.hasPrint(app, text);
            } catch (Exception e) {
                Log.e("look_search", "글자 확인 실패", e);
                return false;
            }
        }

        @Override
        protected void onCleared() {
            if (job != null) job.cancel(true); // 나가면 그만 읽어 다음 사진이 기다리지 않게
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.look_search);
        PillDb.preload(getApplicationContext());

        front = findViewById(R.id.look_front);
        back = findViewById(R.id.look_back);
        shape = spinner(R.id.look_shape, SHAPES);
        color1 = spinner(R.id.look_color1, COLORS);
        color2 = spinner(R.id.look_color2, COLORS);
        // 다른 값을 골랐다가 추정값으로 되돌려도 직접 고른 것
        onPick(shape, value -> shapes = keep(value, shapes));
        onPick(color1, value -> colors = keep(value, colors));

        String photoPath = getIntent().getStringExtra("photoPath");
        ImageView photo = findViewById(R.id.look_photo);
        if (photoPath != null) {
            photo.setClipToOutline(true);
            Glide.with(this).load(photoPath)
                    .diskCacheStrategy(DiskCacheStrategy.NONE) // 찍은 사진의 사본을 남기지 않음
                    .into(photo);
        } else {
            photo.setVisibility(View.GONE);
        }
    }

    // 읽은 값을 넣은 뒤 예전 입력칸 값으로 덮이지 않게, 입력칸이 되돌아온 다음에 시작
    @Override
    protected void onPostCreate(@Nullable Bundle state) {
        super.onPostCreate(state);
        String path = getIntent().getStringExtra("photoPath");
        if (path == null) return;
        reading = new ViewModelProvider(this).get(Reading.class);
        if (reading.pills != null) {
            waitForRead(path);
        } else if (state != null && state.getString("notice") != null) {
            shapes = state.getString("shapes");
            colors = state.getString("colors");
            alike = state.getStringArrayList("alike");
            others = state.getStringArrayList("others");
            readText = state.getString("readText");
            showMark(state.getFloatArray("mark"));
            notice(state.getString("notice"), state.getBoolean("failed") ? () -> readPhoto(path) : null);
        } else {
            readPhoto(path);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (reading == null || reading.pills != null) return; // 읽는 중이면 다시 읽음
        state.putString("shapes", shapes);
        state.putString("colors", colors);
        state.putStringArrayList("alike", alike);
        state.putStringArrayList("others", others);
        state.putString("readText", readText);
        state.putFloatArray("mark", mark);
        state.putString("notice", ((TextView) findViewById(R.id.look_notice)).getText().toString());
        state.putBoolean("failed", findViewById(R.id.look_retry).getVisibility() == View.VISIBLE);
    }

    private void readPhoto(String path) {
        reading.start(getApplicationContext(), path);
        waitForRead(path);
    }

    private void waitForRead(String path) {
        notice("사진 읽는 중", null);
        reading.pills.observe(this, pills -> {
            reading.pills = null;
            if (pills == null) notice("사진 읽기 실패\n글자, 모양, 색 직접 입력 필요", () -> readPhoto(path));
            else showRead(pills);
        });
    }

    private void showRead(List<PillReader.Result> pills) {
        if (pills.isEmpty()) {
            notice("사진에서 알약 찾기 실패\n글자, 모양, 색 직접 입력 필요", null);
            return;
        }
        PillReader.Result pill = pills.get(0); // 가장 큰 알약
        showMark(reading.mark);
        // 이미 직접 고른 칸에는 사진의 추정값을 쓰지 않음
        shapes = shape.getSelectedItemPosition() == 0 ? pill.shapes : null;
        colors = color1.getSelectedItemPosition() == 0 ? pill.colors : null;
        // 그사이 직접 넣은 값은 그대로 둠
        boolean typed = front.getText().length() > 0 || back.getText().length() > 0;
        // 잘못 읽은 글자로 찾으면 맞는 약이 빠지므로 자신 없으면 비워 둠
        boolean sure = sure(pill);
        readText = !typed && sure ? pill.text : "";
        alike = reading.alike;
        others = reading.others;
        if (!typed && sure) front.setText(pill.text);
        fill(shape, shapes);
        fill(color1, colors);
        notice((pills.size() > 1 ? "알약 " + pills.size() + "개 중 가장 큰 알약의 추정값" : "사진에서 읽은 추정값")
                + "\n실제 약과 비교 후 수정 필요\n"
                + (typed || sure ? "글자가 안 맞으면 지운 뒤 검색"
                : "글자는 읽기 어려움, 약에 적힌 글자 직접 입력 필요"), null);
    }

    /** 읽은 글자를 입력칸에 넣을 만한지 */
    private static boolean sure(PillReader.Result pill) {
        return pill.confidence >= MIN_CONFIDENCE && pill.text.length() > 1;
    }

    /** 여러 알약 중 어느 것을 읽었는지 사진에 네모로 표시 */
    private void showMark(float[] place) {
        mark = place;
        if (place != null) findViewById(R.id.look_photo).setForeground(new PillMark(place, getResources().getDisplayMetrics().density));
    }

    private void notice(String text, Runnable retry) {
        TextView notice = findViewById(R.id.look_notice);
        notice.setVisibility(View.VISIBLE);
        notice.setText(text);
        View button = findViewById(R.id.look_retry);
        button.setVisibility(retry == null ? View.GONE : View.VISIBLE);
        button.setOnClickListener(v -> retry.run());
    }

    private static String first(String values) {
        return values.split(",")[0];
    }

    private static void fill(Spinner spinner, String values) {
        if (values == null) return;
        for (int i = 1; i < spinner.getCount(); i++) {
            if (spinner.getItemAtPosition(i).equals(first(values))) spinner.setSelection(i);
        }
    }

    private static String keep(String chosen, String read) {
        return read != null && chosen.equals(first(read)) ? read : null;
    }

    private static void onPick(Spinner spinner, Consumer<String> picked) {
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                picked.accept((String) parent.getItemAtPosition(position));
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    /** 읽은 값을 고치지 않았으면 두 번째로 그럴듯한 값도 같이 찾음 */
    private static String withSecond(String chosen, String read) {
        return read != null && chosen.equals(first(read)) ? read : chosen;
    }

    private Spinner spinner(int id, String[] items) {
        Spinner spinner = findViewById(id);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, R.layout.spinner_item, items);
        adapter.setDropDownViewResource(R.layout.spinner_dropdown_item);
        spinner.setAdapter(adapter);
        return spinner;
    }

    private static String chosen(Spinner spinner) {
        return spinner.getSelectedItemPosition() == 0 ? "" : (String) spinner.getSelectedItem();
    }

    public void look_search_button(View v) {
        String frontText = front.getText().toString().trim();
        String backText = back.getText().toString().trim();
        String shapeText = withSecond(chosen(shape), shapes);
        String colorText = withSecond(chosen(color1), colors) + "," + chosen(color2);

        String twoColors = chosen(color1).isEmpty() || chosen(color2).isEmpty() ? ""
                : chosen(color1) + "," + chosen(color2);

        if ((frontText + backText + shapeText).isEmpty() && colorText.equals(",")) {
            Toast.makeText(this, "글자, 모양, 색 중 하나 이상 필요", Toast.LENGTH_SHORT).show();
            return;
        }

        Intent intent = new Intent(this, search_result.class);
        intent.putExtra("front", frontText);
        intent.putExtra("back", backText);
        intent.putExtra("shape", shapeText);
        intent.putExtra("color", colorText);
        intent.putExtra("twoColors", twoColors);
        // 읽은 값을 고치지 않았거나 틀린 글자를 지우기만 했으면 사진과 비슷한 순서로 보여 줌. 지운 글자의 약은 뒤로 보냄
        boolean untouched = backText.isEmpty() && (frontText.isEmpty() || frontText.equals(readText))
                && shapes != null && chosen(shape).equals(first(shapes))
                && colors != null && chosen(color1).equals(first(colors)) && chosen(color2).isEmpty();
        ArrayList<String> ids = frontText.isEmpty() && !readText.isEmpty() ? others : alike;
        if (ids != null && untouched) intent.putStringArrayListExtra("alike", ids);
        startActivity(intent);
        overridePendingTransition(R.transition.anim_slide_in_left, R.transition.anim_slide_out_right);
    }

    public void after_back(View v) {
        finish();
    }
}
