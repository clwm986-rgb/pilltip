package com.example.pillmasterapp;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.FileProvider;

import com.google.firebase.auth.FirebaseAuth;

import java.io.File;
import java.io.IOException;

public class after_login extends AppCompatActivity implements View.OnClickListener {


    final String TAG = getClass().getSimpleName();
    ImageView imageView;
    View cameraBtn;
    ImageButton cameraBtn2;
    Button buttonEvent;
    final static int TAKE_PICTURE = 1;
    ImageView photoImageView;

    String mCurrentPhotoPath;
    private boolean photoShown = false;
    static final int REQUEST_TAKE_PHOTO = 1;


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // 로그아웃한 뒤 예전 알림을 눌러 들어온 경우
        if (FirebaseAuth.getInstance().getCurrentUser() == null) {
            startActivity(Ui.home(this));
            finish();
            return;
        }
        setContentView(R.layout.after_login);
        // 레이아웃과 변수 연결

        cameraBtn = findViewById(R.id.cameraButton);

        // 카메라 버튼에 리스터 추가
        cameraBtn.setOnClickListener(this);
        //cameraBtn2.setOnClickListener(this);

        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, 1);
        }
        if (savedInstanceState != null) {
            mCurrentPhotoPath = savedInstanceState.getString("photoPath");
            if (savedInstanceState.getBoolean("photoShown")) showPhoto();
        } else {
            Ui.cleanCaptures(this, 0); // 첫 화면을 새로 열면 찍어 둔 사진은 더 쓰지 않음
            if (privacy_consent.shouldAsk(this)) startActivity(new Intent(this, privacy_consent.class));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        HomeCards.show(this);
    }

    public void search_button(View v) {
        // 돌아왔을 때 "검색 중"으로 남지 않게 되돌림
        buttonEvent.setText("검색");

        Intent intent = new Intent(this, look_search.class);
        intent.putExtra("photoPath", mCurrentPhotoPath);
        startActivity(intent);
        overridePendingTransition(R.transition.anim_slide_in_left, R.transition.anim_slide_out_right);
    }

    public void back_button(View v) {
        Intent intent = new Intent(getApplicationContext(), after_login.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
        overridePendingTransition(R.transition.anim_slide_a, R.transition.anim_slide_b);
    }

    @Override
    public void onClick(View v) {
        if (v.getId() == R.id.cameraButton) {// 카메라 앱을 여는 소스
            dispatchTakePictureIntent();
        }
    }

    // 카메라로 촬영한 영상을 가져오는 부분
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_TAKE_PHOTO && resultCode == RESULT_OK && mCurrentPhotoPath != null) showPhoto();
    }

    // 찍은 사진 화면
    private void showPhoto() {
        photoShown = true;
        setContentView(R.layout.after_camera);
        buttonEvent = findViewById(R.id.searchbutton);
        buttonEvent.setOnTouchListener((view, motionEvent) -> {
            if (motionEvent.getAction() == MotionEvent.ACTION_UP) {
                buttonEvent.setText("검색 중");
            }
            return false;
        });
        photoImageView = findViewById(R.id.imageView);
        try {
            photoImageView.setImageBitmap(
                    Ui.loadPhoto(this, Uri.fromFile(new File(mCurrentPhotoPath)), Ui.PHOTO_SIZE));
        } catch (IOException e) {
            Log.e(TAG, "사진 열기 실패", e);
            Toast.makeText(this, "사진을 열 수 없음", Toast.LENGTH_SHORT).show();
        }
    }

    // 카메라를 쓰는 동안 앱이 정리되거나 화면이 돌아가도 찍은 사진을 이어서 보여 줌
    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("photoPath", mCurrentPhotoPath);
        outState.putBoolean("photoShown", photoShown);
    }

    @Override
    public void onBackPressed() {
        if (photoShown) back_button(null);
        else super.onBackPressed();
    }

    // 카메라로 촬영한 이미지를 파일로 저장해주는 함수
    private File createImageFile() throws IOException {
        File image = Ui.newPhotoFile(this);
        mCurrentPhotoPath = image.getAbsolutePath();
        return image;
    }

    // 카메라 인텐트를 실행하는 부분
    private void dispatchTakePictureIntent() {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, 1);
            Toast.makeText(this, "카메라 권한 허용 필요", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent takePictureIntent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        if (takePictureIntent.resolveActivity(getPackageManager()) != null) {
            File photoFile = null;
            try {
                photoFile = createImageFile();
            } catch (IOException ex) {
            }
            if (photoFile != null) {
                Uri photoURI = FileProvider.getUriForFile(this,
                        getPackageName() + ".provider",
                        photoFile);
                takePictureIntent.putExtra(MediaStore.EXTRA_OUTPUT, photoURI);
                startActivityForResult(takePictureIntent, REQUEST_TAKE_PHOTO);
            }
        }
    }

    public void alarm_click(View v) {
        startActivity(new Intent(this, add_pill_user.class));
        overridePendingTransition(R.transition.anim_slide_in_left, R.transition.anim_slide_out_right);
    }

    public void my_info_click(View v) {
        startActivity(new Intent(this, my_info.class));
        overridePendingTransition(R.transition.anim_slide_in_left, R.transition.anim_slide_out_right);
    }

    public void name_search_button(View v) {
        Intent intent = new Intent(getApplicationContext(), name_search.class);
        startActivity(intent);
        overridePendingTransition(R.transition.anim_slide_in_left, R.transition.anim_slide_out_right);
    }
    public void look_search_click(View v) {
        startActivity(new Intent(this, look_search.class));
        overridePendingTransition(R.transition.anim_slide_in_left, R.transition.anim_slide_out_right);
    }

    public void show_pill_button(View v) {
        Intent intent = new Intent(getApplicationContext(), show_pill.class);
        startActivity(intent);
        overridePendingTransition(R.transition.anim_slide_in_left, R.transition.anim_slide_out_right);
    }
    public void add_pill(View v) {
        Intent intent = new Intent(getApplicationContext(), add_pill_user.class);
        startActivity(intent);
        overridePendingTransition(R.transition.anim_slide_in_left, R.transition.anim_slide_out_right);
    }
}
