package com.example.pillmasterapp;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;

/**
 * 사진에서 알약을 찾고 새겨진 글자, 모양, 색을 읽는다.
 * 오래 걸리므로 화면 스레드에서 부르지 않는다.
 */
public class PillReader implements AutoCloseable {

    public static class Result {
        /** 원본 사진에서 알약이 있는 자리 */
        public final RectF box;
        /** 읽은 글자. 못 읽으면 "" */
        public final String text;
        /** 가장 그럴듯한 두 개씩. PillMatcher.find에 그대로 넣는다. */
        public final String shapes, colors;
        /** 글자를 얼마나 확신하는지 0~1 */
        public final float confidence;
        /** 사진과 비슷한 약을 고를 때 쓰는 점수. 읽지 않은 알약이면 null */
        final PhotoScore score;

        Result(RectF box, String text, String shapes, String colors, float confidence, PhotoScore score) {
            this.box = box;
            this.text = text;
            this.shapes = shapes;
            this.colors = colors;
            this.confidence = confidence;
            this.score = score;
        }
    }

    private static final int DET = 512, SIZE = 192, TURNS = 8, MAX_PILLS = 6;
    private static final String CHARS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    // 순서는 prep.py의 SHAPES, COLORS와 같아야 한다
    private static final String[] SHAPES = {"원형", "타원형", "장방형", "사각형", "삼각형", "오각형", "마름모형", "육각형", "팔각형", "기타"};
    private static final String[] COLORS = {"하양", "노랑", "주황", "분홍", "파랑", "갈색", "초록,연두", "빨강", "보라,자주", "회색", "청록", "검정"};

    private final OrtEnvironment env = OrtEnvironment.getEnvironment();
    private final OrtSession detector, reader;

    public PillReader(Context context) throws IOException, OrtException {
        detector = open(context, "pill_finder");
        try {
            stopIfCancelled();
            reader = open(context, "pill_reader");
        } catch (Throwable e) {
            detector.close();
            throw e;
        }
    }

    /** 화면을 나가 더 읽을 필요가 없으면 멈춤 */
    static void stopIfCancelled() throws IOException {
        if (Thread.interrupted()) throw new InterruptedIOException("사진 읽기 취소");
    }

    private OrtSession open(Context context, String name) throws IOException, OrtException {
        try (OrtSession.SessionOptions options = new OrtSession.SessionOptions()) {
            return env.createSession(modelFile(context, name).getPath(), options);
        }
    }

    /** 통째로 메모리에 올리지 않고 열 수 있게 파일로 한 번 복사해 둠. 앱을 새로 설치하면 다시 복사 */
    private static File modelFile(Context context, String name) throws IOException {
        long installed;
        try {
            installed = context.getPackageManager().getPackageInfo(context.getPackageName(), 0).lastUpdateTime;
        } catch (PackageManager.NameNotFoundException e) {
            throw new IOException(e);
        }
        File file = new File(context.getCacheDir(), name + "-" + installed + ".onnx");
        if (file.exists()) return file;

        File[] old = context.getCacheDir().listFiles((dir, n) -> n.startsWith(name + "-"));
        if (old != null) for (File f : old) f.delete();
        // 복사하다 꺼져도 덜 된 파일을 쓰지 않게 다 쓴 뒤 이름을 바꿈
        File part = new File(context.getCacheDir(), name + "-part");
        try (InputStream in = context.getAssets().open(name + ".onnx"); OutputStream out = new FileOutputStream(part)) {
            byte[] buf = new byte[1 << 16];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
        } catch (IOException e) {
            part.delete(); // 저장 공간 부족
            throw e;
        }
        if (!part.renameTo(file)) throw new IOException("인식 파일 복사 실패");
        return file;
    }

    /** 찾은 알약마다 하나씩, 큰 것부터. 화면에 쓰는 가장 큰 것만 읽고 나머지는 자리만 돌려준다. 못 찾으면 빈 목록. */
    public List<Result> read(Bitmap photo) throws IOException, OrtException {
        // 카메라에서 온 HARDWARE 비트맵은 픽셀을 읽을 수 없다
        Bitmap src = photo.getConfig() == Bitmap.Config.ARGB_8888 ? photo : photo.copy(Bitmap.Config.ARGB_8888, false);
        List<Result> out = new ArrayList<>();
        List<RectF> boxes = detect(src);
        stopIfCancelled();
        for (RectF box : boxes) {
            out.add(out.isEmpty() ? readOne(src, box) : new Result(box, "", "", "", 0, null));
        }
        return out;
    }

    private List<RectF> detect(Bitmap src) throws OrtException {
        float k = Math.min((float) DET / src.getWidth(), (float) DET / src.getHeight());
        float dx = (DET - src.getWidth() * k) / 2, dy = (DET - src.getHeight() * k) / 2;
        Matrix m = new Matrix();
        m.postScale(k, k);
        m.postTranslate(dx, dy);
        FloatBuffer in = FloatBuffer.allocate(3 * DET * DET);
        put(in, draw(src, m, DET, 0xff727272), new float[]{0, 0, 0}, new float[]{1 / 255f, 1 / 255f, 1 / 255f}); // 0~255 그대로
        in.rewind();
        List<float[]> boxes = new ArrayList<>();
        try (OnnxTensor t = OnnxTensor.createTensor(env, in, new long[]{1, 3, DET, DET});
             OrtSession.Result r = detector.run(Collections.singletonMap(detector.getInputNames().iterator().next(), t))) {
            for (float[] p : ((float[][][]) r.get(0).getValue())[0]) {
                // 점수, 가운데 가로, 가운데 세로, 폭, 높이 (det.py의 Finder)
                // 가운데가 사진 바깥의 빈 곳이면 알약이 아님
                if (p[0] > .35f && p[1] >= dx && p[1] <= DET - dx && p[2] >= dy && p[2] <= DET - dy) boxes.add(new float[]{p[1] - p[3] / 2, p[2] - p[4] / 2, p[1] + p[3] / 2, p[2] + p[4] / 2, p[0]});
            }
        }
        boxes.sort((a, b) -> Float.compare(b[4], a[4]));
        List<float[]> kept = new ArrayList<>();
        for (float[] b : boxes) {
            boolean dup = false;
            for (float[] a : kept) if (iou(a, b) > .45f) { dup = true; break; }
            if (!dup) kept.add(b);
        }
        List<RectF> out = new ArrayList<>();
        for (float[] b : kept) out.add(new RectF((b[0] - dx) / k, (b[1] - dy) / k, (b[2] - dx) / k, (b[3] - dy) / k));
        out.sort((a, b) -> Float.compare(b.width() * b.height(), a.width() * a.height()));
        return out.subList(0, Math.min(MAX_PILLS, out.size()));
    }

    private static float iou(float[] a, float[] b) {
        float w = Math.min(a[2], b[2]) - Math.max(a[0], b[0]), h = Math.min(a[3], b[3]) - Math.max(a[1], b[1]);
        if (w <= 0 || h <= 0) return 0;
        return w * h / ((a[2] - a[0]) * (a[3] - a[1]) + (b[2] - b[0]) * (b[3] - b[1]) - w * h);
    }

    /** 알약이 어느 쪽으로 누웠는지 모르므로 45도씩 돌려 보고 가장 확실한 글자를 고른다. */
    private Result readOne(Bitmap src, RectF box) throws OrtException {
        float side = Math.max(box.width(), box.height()) * 1.15f, k = SIZE / side;
        int edge = src.getPixel(clamp(box.left - side * .05f, src.getWidth()), clamp(box.top - side * .05f, src.getHeight()));
        List<Bitmap> views = new ArrayList<>();
        for (int turn = 0; turn < TURNS; turn++) { // reader.py의 turn45와 같다
            views.add(draw(src, view(box.centerX(), box.centerY(), turn % 2 == 0 ? k : k * .75f, -45 * turn), SIZE, edge));
        }
        float[] axis = longAxis(views.get(0));
        String best = "", shapes, colors;
        float conf = 0, blank = 0;
        float[][][] whole;
        float[][] shape, color;
        try (OnnxTensor t = tensor(views);
             OrtSession.Result r = reader.run(Collections.singletonMap("x", t))) {
            float[][][] text = (float[][][]) r.get(0).getValue();
            whole = text;
            for (float[][] one : text) {
                StringBuilder sb = new StringBuilder();
                float c = decode(one, sb);
                blank += softmaxAt(one[0], 0) / text.length;
                if (sb.length() > 0 && c > conf) {
                    conf = c;
                    best = sb.toString();
                }
            }
            shapes = top2(shape = (float[][]) r.get(1).getValue(), SHAPES);
            colors = top2(color = (float[][]) r.get(2).getValue(), COLORS);
        }
        if (blank > .5f) { // 대부분의 방향에서 글자가 없다고 하면 빈 면이다 (reader.py의 best와 같다)
            best = "";
            conf = blank;
        }
        if (axis == null || axis[4] <= 1.5f) {
            return new Result(box, best, shapes, colors, conf, new PhotoScore(whole, null, shape, color));
        }

        // 캡슐처럼 긴 약은 글자가 작게 보이므로 반쪽씩 크게 한 번 더 읽고, 더 확실할 때만 그 글자를 쓴다
        float x = box.centerX() + (axis[0] - SIZE / 2f) / k, y = box.centerY() + (axis[1] - SIZE / 2f) / k;
        float half = axis[3] * .235f / k, zoom = k * SIZE * .95f / (axis[3] * .56f);
        for (int flip = 0; flip < 2; flip++) {
            double a = axis[2] + flip * Math.PI;
            for (int s = -1; s <= 1; s += 2) {
                views.add(draw(src, view(x + s * half * (float) Math.cos(a), y + s * half * (float) Math.sin(a), zoom, (float) -Math.toDegrees(a)), SIZE, edge));
            }
        }
        float[][][] halves;
        try (OnnxTensor t = tensor(views);
             OrtSession.Result r = reader.run(Collections.singletonMap("x", t))) {
            float[][][] text = halves = (float[][][]) r.get(0).getValue();
            for (int i = 0; i < 4; i += 2) {
                StringBuilder left = new StringBuilder(), right = new StringBuilder();
                float l = decode(text[i], left), r2 = decode(text[i + 1], right);
                // 빈 쪽의 점수는 글자를 얼마나 잘 읽었는지와 상관없으므로 뺀다
                float c = left.length() == 0 ? r2 : right.length() == 0 ? l : (l + r2) / 2;
                // 한 글자만 읽은 것이 먼저 읽은 글자를 밀어내지 않게 한다
                if (left.length() + right.length() > 1 && c > conf) {
                    conf = c;
                    best = left.toString() + right;
                }
            }
        }
        return new Result(box, best, shapes, colors, conf, new PhotoScore(whole, halves, shape, color));
    }

    /** 사진의 (x, y)가 가운데 오게 */
    private static Matrix view(float x, float y, float scale, float degrees) {
        Matrix m = new Matrix();
        m.postTranslate(-x, -y);
        m.postScale(scale, scale);
        m.postRotate(degrees);
        m.postTranslate(SIZE / 2f, SIZE / 2f);
        return m;
    }

    /** 읽을 그림들을 모델에 넣을 모양으로 바꾸고 목록을 비운다 */
    private OnnxTensor tensor(List<Bitmap> views) throws OrtException {
        int n = views.size();
        FloatBuffer in = FloatBuffer.allocate(n * 3 * SIZE * SIZE);
        for (Bitmap b : views) put(in, b, new float[]{.485f, .456f, .406f}, new float[]{.229f, .224f, .225f});
        views.clear();
        in.rewind();
        return OnnxTensor.createTensor(env, in, new long[]{n, 3, SIZE, SIZE});
    }

    /** 글자를 out에 붙이고 확신하는 정도를 돌려준다 */
    private static float decode(float[][] one, StringBuilder out) {
        float sum = 0;
        int n = 0;
        for (float[] c : one) {
            int i = argmax(c, -1);
            sum += softmaxAt(c, i);
            n++;
            if (i == 0) break;
            out.append(CHARS.charAt(i - 1));
        }
        return sum / n;
    }

    /** 배경과 색이 다른 곳의 {가운데 x, 가운데 y, 긴 쪽 각도, 긴 쪽 길이, 길이 비율}. 알약을 못 가리면 null */
    private static float[] longAxis(Bitmap b) {
        int[] px = new int[SIZE * SIZE], seen = new int[256], diff = new int[px.length];
        b.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE);
        int[] back = new int[3];
        for (int c = 0; c < 3; c++) { // 가장자리 네 줄의 가운데 값을 배경색으로 본다
            int[] count = new int[256];
            int n = 0;
            for (int i = 0; i < px.length; i++) {
                int x = i % SIZE, y = i / SIZE;
                if (x < 4 || y < 4 || x >= SIZE - 4 || y >= SIZE - 4) { count[px[i] >> 8 * c & 255]++; n++; }
            }
            for (int sum = count[0]; sum * 2 < n; sum += count[++back[c]]) ;
        }
        double total = 0;
        for (int i = 0; i < px.length; i++) {
            int d = 0;
            for (int c = 0; c < 3; c++) d += Math.abs((px[i] >> 8 * c & 255) - back[c]);
            seen[diff[i] = d / 3]++;
            total += diff[i];
        }
        // 배경과 알약이 가장 잘 갈리는 값(오츠)
        int cut = 0, low = 0;
        double lowSum = 0, top = -1;
        for (int v = 0; v < 255; v++) {
            low += seen[v];
            lowSum += (double) v * seen[v];
            if (low == 0 || low == px.length) continue;
            double gap = lowSum / low - (total - lowSum) / (px.length - low), score = gap * gap * low * (px.length - low);
            if (score > top) { top = score; cut = v; }
        }
        double n = 0, sx = 0, sy = 0, xx = 0, yy = 0, xy = 0;
        for (int i = 0; i < px.length; i++) {
            double x = i % SIZE - SIZE / 2., y = i / SIZE - SIZE / 2.;
            if (diff[i] <= cut || x * x + y * y >= SIZE * SIZE / 4.) continue;
            n++; sx += x; sy += y; xx += x * x; yy += y * y; xy += x * y;
        }
        if (n < 400) return null;
        sx /= n; sy /= n; xx = xx / n - sx * sx; yy = yy / n - sy * sy; xy = xy / n - sx * sy;
        double r = Math.hypot(xx - yy, 2 * xy), big = (xx + yy + r) / 2, small = Math.max((xx + yy - r) / 2, 1);
        return new float[]{(float) sx + SIZE / 2f, (float) sy + SIZE / 2f, (float) (.5 * Math.atan2(2 * xy, xx - yy)),
                (float) (3.7 * Math.sqrt(big)), (float) Math.sqrt(big / small)};
    }

    private static int clamp(float v, int size) {
        return Math.max(0, Math.min(size - 1, Math.round(v)));
    }

    private static Bitmap draw(Bitmap src, Matrix m, int size, int background) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawColor(background);
        // 많이 줄일 때 글자가 깨지지 않게 먼저 반씩 줄인다
        float[] v = new float[9];
        m.getValues(v);
        float scale = (float) Math.hypot(v[Matrix.MSCALE_X], v[Matrix.MSKEW_X]);
        Matrix mm = new Matrix(m);
        Bitmap s = src;
        while (scale < .5f && s.getWidth() > 2 && s.getHeight() > 2) {
            Bitmap half = Bitmap.createScaledBitmap(s, s.getWidth() / 2, s.getHeight() / 2, true);
            mm.preScale((float) s.getWidth() / half.getWidth(), (float) s.getHeight() / half.getHeight());
            if (s != src) s.recycle();
            s = half;
            scale *= 2;
        }
        c.drawBitmap(s, mm, new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG));
        if (s != src) s.recycle();
        return b;
    }

    private static void put(FloatBuffer out, Bitmap b, float[] mean, float[] std) {
        int n = b.getWidth() * b.getHeight();
        int[] px = new int[n];
        b.getPixels(px, 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight());
        b.recycle();
        for (int c = 0; c < 3; c++) {
            int shift = 16 - 8 * c;
            for (int p : px) out.put((((p >> shift) & 255) / 255f - mean[c]) / std[c]);
        }
    }

    private static int argmax(float[] v, int skip) {
        int best = skip == 0 ? 1 : 0;
        for (int i = 0; i < v.length; i++) if (i != skip && v[i] > v[best]) best = i;
        return best;
    }

    private static float softmaxAt(float[] v, int i) {
        double sum = 0;
        for (float x : v) sum += Math.exp(x - v[i]);
        return (float) (1 / sum);
    }

    private static String top2(float[][] turns, String[] names) {
        float[] sum = new float[names.length];
        for (float[] t : turns) for (int i = 0; i < sum.length; i++) sum[i] += t[i];
        int a = argmax(sum, -1);
        return names[a] + "," + names[argmax(sum, a)];
    }

    @Override
    public void close() throws OrtException {
        detector.close();
        reader.close();
    }
}
