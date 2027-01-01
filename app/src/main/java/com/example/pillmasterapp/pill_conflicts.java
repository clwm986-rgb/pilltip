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
        Ui.loading(this, "확인 중");
        PillConflict.check(this, result -> {
            if (result == null) {
                Ui.state(this, R.drawable.ic_info, "확인 실패\n의사 또는 약사에게 확인 필요", this::load);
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
            note(list, result.compared < 2 ? "비교할 수 있는 약이 2개보다 적어 확인하지 못함"
                    : "식약처 병용금기 자료에서 찾은 내용 없음");
        }
        note(list, "임의로 복용을 멈추지 말고 의사 또는 약사에게 확인 필요");
        if (!result.unknown.isEmpty()) {
            note(list, "어떤 약인지 몰라 확인하지 못함: " + TextUtils.join(", ", result.unknown));
        }
        if (!result.missing.isEmpty()) {
            note(list, "병용금기 자료에 없어 확인하지 못함: " + TextUtils.join(", ", result.missing));
        }
        if (result.offline) note(list, "인터넷 연결 안 됨, 다른 휴대폰에서 등록한 약은 빠졌을 수 있음");
        note(list, "목록에 없어도 안전하다는 뜻은 아님. 식약처 병용금기 자료에 있는 성분끼리만 비교하며 음식, 건강기능식품은 포함되지 않음\n식약처 자료, " + result.made + " 기준");
    }

    private void note(ViewGroup list, String text) {
        TextView view = (TextView) getLayoutInflater().inflate(R.layout.detail_note, list, false);
        view.setText(text);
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
