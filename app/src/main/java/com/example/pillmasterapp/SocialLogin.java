package com.example.pillmasterapp;

import android.os.CancellationSignal;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CredentialOption;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialCancellationException;
import androidx.credentials.exceptions.GetCredentialException;
import androidx.credentials.exceptions.NoCredentialException;

import com.android.volley.DefaultRetryPolicy;
import com.android.volley.NetworkError;
import com.android.volley.TimeoutError;
import com.android.volley.toolbox.JsonObjectRequest;
import com.android.volley.toolbox.Volley;
import com.google.android.libraries.identity.googleid.GetGoogleIdOption;
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.FirebaseTooManyRequestsException;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.GoogleAuthProvider;
import com.kakao.sdk.auth.model.OAuthToken;
import com.kakao.sdk.auth.model.Prompt;
import com.kakao.sdk.common.model.ClientError;
import com.kakao.sdk.common.model.ClientErrorCause;
import com.kakao.sdk.user.UserApiClient;

import org.json.JSONObject;

import java.util.Collections;

import kotlin.Unit;
import kotlin.jvm.functions.Function2;

/** 로그인과 계정 삭제 전 본인 확인이 같이 쓰는 카카오, 구글 로그인 */
abstract class SocialLogin extends AppCompatActivity {

    final FirebaseAuth fAuth = FirebaseAuth.getInstance();
    boolean busy = false; // 두 번 눌러 겹치지 않게 함

    abstract void onGoogle(AuthCredential credential);

    /** 서버가 카카오 로그인을 확인하고 준 Firebase 로그인 표 */
    abstract void onKakao(String token);

    /** 더 받지 않을 결과인지 */
    boolean ignored() {
        return isFinishing();
    }

    void setBusy(boolean busy) {
        this.busy = busy;
    }

    void google() {
        if (busy) return;
        setBusy(true);
        askGoogle(new GetSignInWithGoogleOption.Builder(getString(R.string.default_web_client_id)).build(), true);
    }

    private void askGoogle(CredentialOption option, boolean first) {
        CredentialManager.create(this).getCredentialAsync(this,
                new GetCredentialRequest.Builder().addCredentialOption(option).build(),
                new CancellationSignal(), ContextCompat.getMainExecutor(this),
                new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                    @Override
                    public void onResult(GetCredentialResponse result) {
                        if (ignored()) return;
                        String idToken = GoogleIdTokenCredential
                                .createFrom(result.getCredential().getData()).getIdToken();
                        onGoogle(GoogleAuthProvider.getCredential(idToken, null));
                    }

                    @Override
                    public void onError(@NonNull GetCredentialException e) {
                        if (ignored()) return;
                        if (e instanceof GetCredentialCancellationException) {
                            setBusy(false);
                        } else if (first && e instanceof NoCredentialException) {
                            // 오래된 구글 플레이 서비스는 첫 방식을 몰라 계정이 있어도 없다고 답함
                            askGoogle(new GetGoogleIdOption.Builder()
                                    .setServerClientId(getString(R.string.default_web_client_id))
                                    .setFilterByAuthorizedAccounts(false).build(), false);
                        } else {
                            fail(e);
                        }
                    }
                });
    }

    void kakao() {
        if (busy) return;
        setBusy(true);
        UserApiClient kakao = UserApiClient.getInstance();
        if (!kakao.isKakaoTalkLoginAvailable(this)) {
            kakaoWeb();
            return;
        }
        kakao.loginWithKakaoTalk(this, (token, error) -> {
            // 카카오톡에 연결된 계정이 없으면 웹에서 로그인
            if (error != null && !cancelled(error)) kakaoWeb();
            else kakaoResult(token, error);
            return Unit.INSTANCE;
        });
    }

    private void kakaoWeb() {
        Function2<OAuthToken, Throwable, Unit> result = (token, error) -> {
            kakaoResult(token, error);
            return Unit.INSTANCE;
        };
        // 브라우저에 남은 앞사람의 카카오 계정으로 바로 들어가지 않게 늘 다시 로그인
        UserApiClient.getInstance().loginWithKakaoAccount(this,
                Collections.singletonList(Prompt.LOGIN), result);
    }

    private static boolean cancelled(Throwable error) {
        return error instanceof ClientError && ((ClientError) error).getReason() == ClientErrorCause.Cancelled;
    }

    private void kakaoResult(OAuthToken token, Throwable error) {
        if (error != null) {
            if (cancelled(error)) setBusy(false);
            else fail(error);
            return;
        }
        if (ignored()) {
            forgetKakao();
            return;
        }
        JsonObjectRequest request = new JsonObjectRequest(getString(R.string.kakao_login_url),
                new JSONObject(Collections.singletonMap("token", token.getAccessToken())),
                response -> {
                    if (ignored()) forgetKakao();
                    else onKakao(response.optString("token"));
                }, this::fail);
        request.setShouldCache(false); // 로그인 표를 휴대폰에 남기지 않음
        request.setRetryPolicy(new DefaultRetryPolicy(10_000, 1, 1));
        Volley.newRequestQueue(getApplicationContext()).add(request);
    }

    /** 다 쓴 카카오 표를 휴대폰에 남기지 않음 */
    static void forgetKakao() {
        UserApiClient.getInstance().logout(e -> Unit.INSTANCE);
    }

    void fail(Throwable e) {
        forgetKakao();
        setBusy(false);
        Log.e("login", "로그인 실패", e);
        Toast.makeText(getApplicationContext(), failTitle() + "\n" + errorText(e), Toast.LENGTH_LONG).show();
    }

    String failTitle() {
        return "로그인 실패";
    }

    String errorText(Throwable e) {
        if (e instanceof FirebaseNetworkException || e instanceof NetworkError || e instanceof TimeoutError
                || e instanceof java.io.IOException) return "인터넷 연결 확인 후 다시 시도";
        if (e instanceof NoCredentialException) return "휴대폰에 구글 계정 등록 후 다시 시도";
        if (e instanceof FirebaseTooManyRequestsException) return "시도 횟수 초과, 잠시 후 다시 시도";
        return "잠시 후 다시 시도";
    }
}
