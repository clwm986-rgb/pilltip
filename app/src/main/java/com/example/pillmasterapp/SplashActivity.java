package com.example.pillmasterapp;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;

public class SplashActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState){
        super.onCreate(savedInstanceState);

        PillAlarm.claimOld(this);
        PillAlarm.scheduleAll(this);
        PillAlarm.cleanPhotos(this);
        Ui.cleanCaptures(this, Ui.HOUR);

        // 2초 뒤에 첫 화면 실행
        new Handler().postDelayed(() -> {
            startActivity(Ui.home(this));
            finish();
        }, 2000);
    }
}

