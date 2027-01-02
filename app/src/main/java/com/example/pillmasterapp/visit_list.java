package com.example.pillmasterapp;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 병원에 보여 줄 약 목록 */
public class visit_list extends AppCompatActivity {

    private List<VisitList.Row> rows;
    private int loads; // 늦게 온 예전 결과를 버리려고 셈

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.visit_list);
    }

    // 위젯에서 복용 체크를 하고 돌아와도 새 기록이 나가게 돌아올 때마다 다시 불러옴
    @Override
    protected void onResume() {
        super.onResume();
        IntakeLog.today(this); // 오늘 복용할 약까지 기록에 넣음
        load();
    }

    private void load() {
        findViewById(R.id.visitScroll).setVisibility(View.GONE);
        findViewById(R.id.visitShareBox).setVisibility(View.GONE);
        Ui.loading(this, "약 목록 불러오는 중");
        int mine = ++loads;
        VisitList.load(this, result -> {
            if (mine != loads) return;
            rows = result;
            if (result == null) {
                Ui.state(this, R.drawable.ic_info, "약 목록 불러오기 실패", this::load);
            } else if (result.isEmpty()) {
                Ui.state(this, R.drawable.ic_pill_gray, "등록된 약 없음", null);
            } else {
                Ui.hideState(this);
                show();
            }
        });
    }

    private void show() {
        ViewGroup list = findViewById(R.id.visitList);
        list.removeAllViews();
        for (VisitList.Row row : rows) {
            boolean note = row.kind == VisitList.Kind.NOTE;
            View view = getLayoutInflater().inflate(note ? R.layout.detail_note
                    : row.kind == VisitList.Kind.HEAD ? R.layout.visit_head : R.layout.visit_item, list, false);
            TextView text = note || row.kind == VisitList.Kind.HEAD ? (TextView) view : view.findViewById(R.id.visitName);
            text.setText(row.text);
            if (view != text) ((TextView) view.findViewById(R.id.visitText)).setText(row.sub);
            if (row.kind == VisitList.Kind.TITLE) view.setBackground(null);
            list.addView(view);
        }
        findViewById(R.id.visitScroll).setVisibility(View.VISIBLE);
        findViewById(R.id.visitShareBox).setVisibility(View.VISIBLE);
    }

    public void share_click(View v) {
        v.setEnabled(false);
        List<VisitList.Row> shown = rows;
        new Thread(() -> {
            File file = null;
            try {
                file = Ui.newPdfFile(this, "약팁_복용약목록_"
                        // 먼저 공유받은 앱이 새 목록까지 읽지 못하게 공유할 때마다 다른 이름
                        + new SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.US).format(new Date()) + ".pdf");
                VisitPdf.write(this, shown, file);
            } catch (IOException | RuntimeException e) {
                Log.e("visit_list", "PDF 만들기 실패", e);
                if (file != null) file.delete();
                file = null;
            }
            File made = file;
            runOnUiThread(() -> {
                v.setEnabled(true);
                if (isFinishing() || isDestroyed()) return;
                if (made == null) Toast.makeText(this, "PDF 생성 실패, 저장 공간 확인 필요", Toast.LENGTH_LONG).show();
                else send(made);
            });
        }).start();
    }

    private void send(File file) {
        Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".provider", file);
        startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("application/pdf")
                .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "약 목록 PDF 공유"));
    }

    public void after_back(View v) {
        finish();
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(R.transition.anim_slide_a, R.transition.anim_slide_b);
    }
}
