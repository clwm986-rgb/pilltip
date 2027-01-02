package com.example.pillmasterapp;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

/** 복용중인 약 가운데 같이 먹으면 안 되는 약 */
public class pill_conflicts extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.pill_conflicts);
        load();
    }

    private void load() {
        Ui.loading(this, "병용금기 확인 중");
        PillConflict.check(this, result -> {
            if (result == null) {
                Ui.state(this, R.drawable.ic_info, "병용금기 확인 실패\n의사 또는 약사와 상담 필요", this::load);
            } else {
                Ui.hideState(this);
                show(result);
            }
        });
    }

    private void show(PillConflict.Result result) {
        ViewGroup list = findViewById(R.id.conflictList);
        list.removeAllViews();
        for (PillConflict.Conflict conflict : result.conflicts) {
            View view = getLayoutInflater().inflate(R.layout.conflict_item, list, false);
            ((TextView) view.findViewById(R.id.conflictPills)).setText(conflict.first + "\n+\n" + conflict.second);
            ((TextView) view.findViewById(R.id.conflictReason)).setText("사유: " + conflict.reason);
            list.addView(view);
        }
        if (result.conflicts.isEmpty()) {
            note(list, result.compared < 2 ? "병용금기를 확인하지 못함\n사유: 비교 가능한 약이 2개 미만\n의사 또는 약사와 상담 필요"
                    : "식약처 자료에서 찾은 내용 없음\n안전하다는 의미는 아님\n의사 또는 약사와 상담 필요");
        }
        note(list, "임의로 복용 중단 금지\n의사 또는 약사와 먼저 상담 필요");
        if (!result.unknown.isEmpty()) {
            note(list, "병용금기를 확인하지 못한 약\n" + TextUtils.join("\n", result.unknown)
                    + "\n사유: 제품 정보 없음\n의사 또는 약사와 상담 필요");
        }
        if (!result.missing.isEmpty()) {
            note(list, "병용금기를 확인하지 못한 약\n" + TextUtils.join("\n", result.missing)
                    + "\n사유: 식약처 병용금기 자료에 없음\n의사 또는 약사와 상담 필요");
        }
        if (result.offline) note(list, "인터넷 연결 안 됨\n다른 휴대폰에서 등록한 약 누락 가능");
        note(list, "목록에 없어도 안전하다는 의미는 아님\n비교 제외: 음식, 건강기능식품\n자료: 식약처 병용금기, " + result.made + " 기준");
    }

    private void note(ViewGroup list, String text) {
        TextView view = (TextView) getLayoutInflater().inflate(R.layout.detail_note, list, false);
        view.setText(Ui.headline(text));
        list.addView(view);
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
