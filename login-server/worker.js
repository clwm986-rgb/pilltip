// 카카오 로그인 확인 뒤 Firebase 로그인 표를 만들어 주는 작은 서버 (Cloudflare Workers 무료)
// 대시보드 설정값: KAKAO_APP_ID(카카오 앱 ID 숫자), FIREBASE_KEY(비밀, 서비스 계정 키 JSON 전체)
const AUD = "https://identitytoolkit.googleapis.com/google.identity.identitytoolkit.v1.IdentityToolkit";
const b64 = (data) => btoa(String.fromCharCode(...new Uint8Array(data)))
  .replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
const part = (value) => b64(new TextEncoder().encode(JSON.stringify(value)));

async function firebaseToken(uid, key) {
  const der = Uint8Array.from(atob(key.private_key.replace(/-----[^-]+-----|\s/g, "")), (c) => c.charCodeAt(0));
  const rsa = { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" };
  const signer = await crypto.subtle.importKey("pkcs8", der, rsa, false, ["sign"]);
  const now = Math.floor(Date.now() / 1000);
  const text = part({ alg: "RS256", typ: "JWT" }) + "." + part({
    iss: key.client_email, sub: key.client_email, aud: AUD, iat: now, exp: now + 300, uid,
  });
  return text + "." + b64(await crypto.subtle.sign(rsa.name, signer, new TextEncoder().encode(text)));
}

export default {
  async fetch(request, env) {
    if (request.method !== "POST") return new Response(null, { status: 405 });
    const token = (await request.json().catch(() => null))?.token;
    if (typeof token !== "string" || !/^[\w.~+/=-]{1,2000}$/.test(token)) return new Response(null, { status: 400 });

    const kakao = await fetch("https://kapi.kakao.com/v1/user/access_token_info", {
      headers: { Authorization: "Bearer " + token },
    });
    if (kakao.status === 401) return new Response(null, { status: 401 });
    if (!kakao.ok) return new Response(null, { status: 502 });
    const info = await kakao.json();
    // 다른 앱에서 받은 카카오 표로 남의 계정에 들어오지 못하게 막음
    if (!info.id || String(info.app_id) !== String(env.KAKAO_APP_ID)) return new Response(null, { status: 401 });

    return Response.json({ token: await firebaseToken("kakao:" + info.id, JSON.parse(env.FIREBASE_KEY)) });
  },
};
