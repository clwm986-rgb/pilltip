# 약팁 (PillTip)

알약을 이름, 모양, 사진으로 찾고 복용 시간을 알려 주는 안드로이드 앱.

의학적 판단을 대신하지 않음. 복용은 의사나 약사와 상의.

## 빌드

JDK 17, Android SDK 34 필요. 저장소에 없는 파일 두 개를 먼저 만듦.

1. `local.properties` (맨 위 폴더)

   ```
   sdk.dir=Android SDK 경로
   kakao.key=카카오 네이티브 앱 키
   kakao.login.url=로그인 서버 주소
   ```

   카카오 키는 카카오 디벨로퍼스의 앱 키 화면에 있음. 주소는 아래 로그인 서버를 올리면 나옴. 두 값이 비어도 빌드되며 카카오 로그인만 안 됨.

2. `app/src/google-services.json`

   Firebase 콘솔, 프로젝트 설정, 내 앱에서 `com.pilltip.app`의 파일을 받아 넣음. 빌드만 해 볼 때는 `google-services.example.json`을 이 이름으로 복사(로그인과 저장은 안 됨).

그다음 `gradlew assembleDebug`. 공개용(release) 빌드는 `app/src/main/assets/privacy/blanks.txt`의 빈칸을 모두 채워야 만들어짐.

Firebase에서는 Authentication의 Google 로그인과 Firestore를 켜고 `firestore.rules`를 게시. Google 로그인에는 서명 키의 SHA-1 등록도 필요.

## 사진 인식 모델

학습 자료의 재배포 조건을 확인하지 못해 모델은 저장소에 없음. 없어도 앱은 동작하며, 사진을 찍으면 글자, 모양, 색을 직접 입력하게 됨. 모델이 있으면 아래 자리에 넣음.

- `app/src/main/assets/pill_finder.onnx` (알약 위치)
- `app/src/main/assets/pill_reader.onnx` (글자, 모양, 색)

## 로그인 서버

`login-server`는 카카오 로그인을 Firebase 로그인으로 바꾸는 Cloudflare Workers 코드.

1. `wrangler.toml`의 `KAKAO_APP_ID`에 카카오 앱 ID 숫자를 적음
2. `npx wrangler deploy`
3. `npx wrangler secret put FIREBASE_KEY`에 Firebase 서비스 계정 키 JSON을 넣음. 이 키는 파일로 저장소에 두지 않음

확인: `node test.mjs`

## 자료와 라이선스

- 알약 정보, 약 상자 바코드, 병용금기, 복용 주의: 식품의약품안전처, 공공데이터포털
- 약국 정보: 국립중앙의료원, 공공데이터포털
- 글꼴과 라이브러리: `app/src/main/assets/licenses`
