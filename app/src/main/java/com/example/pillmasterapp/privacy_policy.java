package com.example.pillmasterapp;

import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;

/** 개인정보 처리방침. 로그인 전에도 볼 수 있음 */
public class privacy_policy extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.privacy_policy);
        PrivacyText.show(findViewById(R.id.policyText), "policy.md");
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
