package com.example.pillmasterapp;

import android.app.Application;
import android.content.SharedPreferences;

import com.bumptech.glide.Glide;
import com.kakao.sdk.common.KakaoSdk;

public class MyApplication extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        // 로그인 중에 앱이 정리됐다가 카카오에서 돌아와도 쓸 수 있게 여기서 준비
        KakaoSdk.init(this, getString(R.string.kakao_key));
        cleanOldCopies();
    }

    /** 예전 버전이 남긴 찍은 사진의 작은 사본을 한 번 지움 */
    private void cleanOldCopies() {
        SharedPreferences settings = getSharedPreferences("settings", MODE_PRIVATE);
        if (settings.getBoolean("copies_cleaned", false)) return;
        new Thread(() -> {
            Glide.get(this).clearDiskCache();
            settings.edit().putBoolean("copies_cleaned", true).apply();
        }).start();
    }
}
