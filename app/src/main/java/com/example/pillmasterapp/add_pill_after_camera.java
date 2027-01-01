package com.example.pillmasterapp;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.io.IOException;

import ai.onnxruntime.OrtException;

public class add_pill_after_camera extends AppCompatActivity {

    private ImageView pillImageView;
    private Uri imageUri;
    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.add_pill_after_camera);

        pillImageView = findViewById(R.id.imageView);
        db = FirebaseFirestore.getInstance();

        imageUri = getIntent().getParcelableExtra("imageUri");

        if (imageUri != null) {
            pillImageView.setImageURI(imageUri);
        } else {
            Toast.makeText(this, "이미지를 불러오지 못했습니다", Toast.LENGTH_SHORT).show();
        }
    }

    public void back_button(View v) {
        finish();
    }

    public void search_button(View v) {
        if (imageUri == null) {
            Toast.makeText(this, "이미지가 없습니다", Toast.LENGTH_SHORT).show();
            return;
        }

        String imprintNormalized = runModel(imageUri);

        if (imprintNormalized == null) {
            Toast.makeText(this, "인식 실패", Toast.LENGTH_SHORT).show();
            return;
        }

        // 대문자 + 공백 제거
        imprintNormalized = imprintNormalized.toUpperCase().trim();

        final String finalImprint = imprintNormalized;

        Log.d("IMPRINT", finalImprint);

        db.collection("medicines")
                .whereEqualTo("imprint_normalized", finalImprint)
                .get()
                .addOnSuccessListener(query -> {
                    if (!query.isEmpty()) {
                        DocumentSnapshot doc = query.getDocuments().get(0);
                        String pillName = doc.getString("pill_name");

                        if (pillName == null || pillName.trim().isEmpty()) {
                            Toast.makeText(this, "약 이름 정보가 없습니다", Toast.LENGTH_SHORT).show();
                            return;
                        }

                        Intent intent = new Intent(add_pill_after_camera.this, show_detail.class);
                        intent.putExtra("pillName", pillName);
                        intent.putExtra("imprint_normalized", finalImprint);
                        startActivity(intent);
                        overridePendingTransition(
                                R.transition.anim_slide_in_left,
                                R.transition.anim_slide_out_right
                        );
                    } else {
                        Toast.makeText(
                                this,
                                "DB에 등록되지 않은 각인입니다: " + finalImprint,
                                Toast.LENGTH_LONG
                        ).show();
                    }
                })
                .addOnFailureListener(e ->
                        Toast.makeText(
                                this,
                                "검색 실패: " + e.getMessage(),
                                Toast.LENGTH_SHORT
                        ).show()
                );
    }

    private String runModel(Uri imageUri) {
        CrnnRecognizer recognizer = null;

        try {
            Bitmap bitmap = loadBitmapFromUri(imageUri);

            if (bitmap == null) {
                return null;
            }

            recognizer = new CrnnRecognizer(getAssets());

            return recognizer.recognize(bitmap);

        } catch (IOException | OrtException e) {
            e.printStackTrace();
            return null;
        } finally {
            if (recognizer != null) {
                try {
                    recognizer.close();
                } catch (Exception ignored) {}
            }
        }
    }

    private Bitmap loadBitmapFromUri(Uri uri) throws IOException {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            ImageDecoder.Source source = ImageDecoder.createSource(getContentResolver(), uri);
            return ImageDecoder.decodeBitmap(source);
        } else {
            return MediaStore.Images.Media.getBitmap(getContentResolver(), uri);
        }
    }
}