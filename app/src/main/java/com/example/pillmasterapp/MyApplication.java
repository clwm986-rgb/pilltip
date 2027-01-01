package com.example.pillmasterapp;

import android.app.Application;

import com.kakao.sdk.common.KakaoSdk;

public class MyApplication extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        // 로그인 중에 앱이 정리됐다가 카카오에서 돌아와도 쓸 수 있게 여기서 준비
        KakaoSdk.init(this, getString(R.string.kakao_key));
    }
}
