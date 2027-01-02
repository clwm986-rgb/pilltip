package com.example.pillmasterapp;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Log;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.FileProvider;

import com.google.firebase.auth.FirebaseAuth;

import java.io.File;
import java.io.IOException;


public class MainActivity extends AppCompatActivity implements View.OnClickListener {
    static final int REQUEST_TAKE_PHOTO = 1;


    final String TAG = getClass().getSimpleName();
    ImageView imageView;
    View cameraBtn;

    Button buttonEvent;
    static int check_flag = 1;
    String mCurrentPhotoPath;
    private boolean photoShown = false;
    ImageView photoImageView;


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (FirebaseAuth.getInstance().getCurrentUser() != null) {
            startActivity(Ui.home(this));
            finish();
            return;
        }
        setContentView(R.layout.activity_main);

        // 예전에 복사해 둔 인식 파일
        new File(getFilesDir(), "crnn_scripted.pt").delete();

        // 레이아웃과 변수 연결
        imageView = findViewById(R.id.imageView4);
        cameraBtn = findViewById(R.id.cameraButton);
        cameraBtn.setOnClickListener(this);

        // 권한 체크
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, 1);
        }
        if (savedInstanceState != null) {
            mCurrentPhotoPath = savedInstanceState.getString("photoPath");
            if (savedInstanceState.getBoolean("photoShown")) showPhoto();
        } else {
            Ui.cleanCaptures(this, 0); // 첫 화면을 새로 열면 찍어 둔 사진은 더 쓰지 않음
        }
    }


    // 로그인하다 뒤로 나온 뒤 늦게 로그인돼도 로그인한 첫 화면으로 이동. 찍은 사진을 보는 중이면 그대로 둠
    private final FirebaseAuth.AuthStateListener goHome = auth -> {
        if (auth.getCurrentUser() == null || photoShown) return;
        startActivity(Ui.home(this).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK));
    };

    @Override
    protected void onStart() {
        super.onStart();
        FirebaseAuth.getInstance().addAuthStateListener(goHome);
    }

    @Override
    protected void onStop() {
        super.onStop();
        FirebaseAuth.getInstance().removeAuthStateListener(goHome);
    }

    @Override
    protected void onResume() {
        super.onResume();
        HomeCards.show(this);
    }

    // 카메라 촬영 및 갤러리 결과 처리 (하나로 합침)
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

    public void search_button(View v) {
        // 돌아왔을 때 "검색 중"으로 남지 않게 되돌림
        buttonEvent.setText("검색");

        Intent intent = new Intent(this, look_search.class);
        intent.putExtra("photoPath", mCurrentPhotoPath);
        startActivity(intent);
        overridePendingTransition(R.transition.anim_slide_in_left, R.transition.anim_slide_out_right);
    }

    public void back_button(View v) {
        Intent intent = new Intent(getApplicationContext(), MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
        overridePendingTransition(R.transition.anim_slide_a, R.transition.anim_slide_b);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        switch (item.getItemId()) {
            case android.R.id.home: {
                finish();
                return true;
            }
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    public void onClick(View v) {
        if (v.getId() == R.id.cameraButton) {
            dispatchTakePictureIntent();
        }
    }

    private File createImageFile() throws IOException {
        File image = Ui.newPhotoFile(this);
        mCurrentPhotoPath = image.getAbsolutePath();
        return image;
    }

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
                // Error occurred while creating the File
            }
            if (photoFile != null) {
                Uri photoURI = FileProvider.getUriForFile(this,
                        getPackageName() + ".provider",
                        photoFile);
                takePictureIntent.putExtra(MediaStore.EXTRA_OUTPUT, photoURI);
                startActivityForResult(takePictureIntent, REQUEST_TAKE_PHOTO);
            }
        }
        check_flag++;
    }

    public void camera_click(View v) {
    }

    public void login_click(View v) {
        Intent intent = new Intent(getApplicationContext(), login.class);
        startActivity(intent);
        overridePendingTransition(R.transition.anim_slide_in_left, R.transition.anim_slide_out_right);
    }

    public void alarm_click(View v) {
        Intent intent = new Intent(getApplicationContext(), add_pill_user.class);
        startActivity(intent);
    }

    public void name_search_click(View v) {
        startActivity(new Intent(getApplicationContext(), name_search.class));
        overridePendingTransition(R.transition.anim_slide_in_left, R.transition.anim_slide_out_right);
    }

    public void look_search_click(View v) {
        startActivity(new Intent(this, look_search.class));
        overridePendingTransition(R.transition.anim_slide_in_left, R.transition.anim_slide_out_right);
    }

}
