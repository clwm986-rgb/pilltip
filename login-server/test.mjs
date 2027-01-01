// node test.mjs : 가짜 카카오 응답과 임시 키로 확인
import assert from "node:assert";
import { generateKeyPairSync, createVerify } from "node:crypto";
import { readFileSync } from "node:fs";
const { default: worker } = await import("data:text/javascript;base64," + readFileSync(new URL("worker.js", import.meta.url)).toString("base64"));
const { privateKey, publicKey } = generateKeyPairSync("rsa", { modulusLength: 2048 });
const env = { KAKAO_APP_ID: "1234", FIREBASE_KEY: JSON.stringify({ client_email: "a@b.iam", private_key: privateKey.export({ type: "pkcs8", format: "pem" }) }) };
const call = (kakao, body = { token: "abc" }, method = "POST") => {
  globalThis.fetch = async () => kakao;
  return worker.fetch(new Request("https://x/", { method, body: method === "POST" ? JSON.stringify(body) : undefined }), env);
};
const ok = await call(Response.json({ id: 77, app_id: 1234 }));
assert.equal(ok.status, 200);
const [h, p, s] = (await ok.json()).token.split(".");
assert(createVerify("RSA-SHA256").update(h + "." + p).verify(publicKey, s, "base64url"));
const claims = JSON.parse(Buffer.from(p, "base64url"));
assert.equal(claims.uid, "kakao:77"); assert.equal(claims.exp - claims.iat, 300);
assert.equal((await call(Response.json({ id: 77, app_id: 9 }))).status, 401); // 다른 앱의 표
assert.equal((await call(Response.json({ app_id: 1234 }))).status, 401);
assert.equal((await call(new Response(null, { status: 401 }))).status, 401);
assert.equal((await call(new Response(null, { status: 500 }))).status, 502);
assert.equal((await call(null, {})).status, 400);
assert.equal((await call(null, { token: "a\nb" })).status, 400);
assert.equal((await call(null, null, "GET")).status, 405);
console.log("통과");
