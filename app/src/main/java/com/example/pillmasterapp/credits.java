package com.example.pillmasterapp;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** 자료 출처와 오픈소스 표시. 글은 assets/licenses */
public class credits extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.credits);
        try {
            ((TextView) findViewById(R.id.creditsText)).setText(
                    read("licenses/credits.txt") + read("licenses/torchvision.txt"));
        } catch (IOException e) {
            throw new IllegalStateException(e); // 앱에 들어 있는 파일이라 없을 수 없음
        }
    }

    private String read(String name) throws IOException {
        StringBuilder text = new StringBuilder();
        try (BufferedReader in = new BufferedReader(
                new InputStreamReader(getAssets().open(name), StandardCharsets.UTF_8))) {
            for (String line; (line = in.readLine()) != null; ) text.append(line).append('\n');
        }
        return text.toString();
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
