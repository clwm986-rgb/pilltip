package com.example.pillmasterapp;

import android.content.res.AssetFileDescriptor;
import android.content.res.AssetManager;
import android.graphics.Bitmap;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.FloatBuffer;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.List;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OnnxValue;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;

public class CrnnRecognizer {

    private static final String MODEL_NAME = "crnn_merged.onnx";
    private static final String VOCAB_NAME = "merged_vocab.txt";

    private static final int IMG_H = 32;
    private static final int IMG_W = 100;

    private final OrtEnvironment env;
    private final OrtSession session;
    private final List<String> vocab;

    public CrnnRecognizer(AssetManager assetManager) throws IOException, OrtException {
        env = OrtEnvironment.getEnvironment();
        OrtSession.SessionOptions sessionOptions = new OrtSession.SessionOptions();

        MappedByteBuffer modelBuffer = loadModelFile(assetManager, MODEL_NAME);
        session = env.createSession(modelBuffer, sessionOptions);

        vocab = loadVocab(assetManager, VOCAB_NAME);
    }

    private MappedByteBuffer loadModelFile(AssetManager assetManager, String modelPath) throws IOException {
        AssetFileDescriptor fileDescriptor = assetManager.openFd(modelPath);
        FileInputStream inputStream = new FileInputStream(fileDescriptor.getFileDescriptor());
        FileChannel fileChannel = inputStream.getChannel();
        long startOffset = fileDescriptor.getStartOffset();
        long declaredLength = fileDescriptor.getDeclaredLength();
        return fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength);
    }

    private List<String> loadVocab(AssetManager assetManager, String vocabFile) throws IOException {
        List<String> chars = new ArrayList<>();
        InputStream is = assetManager.open(vocabFile);
        BufferedReader br = new BufferedReader(new InputStreamReader(is));
        String line;

        while ((line = br.readLine()) != null) {
            line = line.trim();
            if (!line.isEmpty()) {
                chars.add(line);
            }
        }

        br.close();
        return chars;
    }

    public String recognize(Bitmap bitmap) throws OrtException {
        Bitmap resized = Bitmap.createScaledBitmap(bitmap, IMG_W, IMG_H, true);

        float[] inputData = preprocess(resized);
        long[] inputShape = new long[]{1, 1, IMG_H, IMG_W};

        OnnxTensor inputTensor = OnnxTensor.createTensor(
                env,
                FloatBuffer.wrap(inputData),
                inputShape
        );

        String inputName = session.getInputNames().iterator().next();

        OrtSession.Result result = session.run(
                java.util.Collections.singletonMap(inputName, inputTensor)
        );

        OnnxValue outputValue = result.get(0);
        float[][][] output = (float[][][]) outputValue.getValue();

        String text = decode(output);

        inputTensor.close();
        result.close();

        return TextNormalizeUtil.normalizeText(text);
    }

    private float[] preprocess(Bitmap bitmap) {
        float[] data = new float[IMG_H * IMG_W];
        int[] pixels = new int[IMG_W * IMG_H];
        bitmap.getPixels(pixels, 0, IMG_W, 0, 0, IMG_W, IMG_H);

        int idx = 0;
        for (int y = 0; y < IMG_H; y++) {
            for (int x = 0; x < IMG_W; x++) {
                int pixel = pixels[y * IMG_W + x];

                int r = (pixel >> 16) & 0xFF;
                int g = (pixel >> 8) & 0xFF;
                int b = pixel & 0xFF;

                float gray = (r + g + b) / 3.0f;
                gray = gray / 255.0f;
                gray = (gray - 0.5f) / 0.5f;

                data[idx++] = gray;
            }
        }
        return data;
    }

    private String decode(float[][][] output) {
        int timeSteps = output.length;
        int numClasses = output[0][0].length;

        List<Integer> bestIndices = new ArrayList<>();

        for (int t = 0; t < timeSteps; t++) {
            float maxVal = -Float.MAX_VALUE;
            int maxIdx = 0;

            for (int c = 0; c < numClasses; c++) {
                if (output[t][0][c] > maxVal) {
                    maxVal = output[t][0][c];
                    maxIdx = c;
                }
            }

            bestIndices.add(maxIdx);
        }

        StringBuilder sb = new StringBuilder();
        int prev = -1;

        for (int idx : bestIndices) {
            if (idx != 0 && idx != prev) {
                int vocabIndex = idx - 1;
                if (vocabIndex >= 0 && vocabIndex < vocab.size()) {
                    sb.append(vocab.get(vocabIndex));
                }
            }
            prev = idx;
        }

        return sb.toString();
    }

    public void close() throws OrtException {
        session.close();
        env.close();
    }
}