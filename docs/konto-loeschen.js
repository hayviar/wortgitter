"use strict";
// Deletes the account of the person who signs in. The key and project ID are public identifiers, the same as in the app.
const KEY = "AIzaSyBkSAfnfxQtWCNiYdEhS1xc9wnidBd6Hww";
const ROOT = "projects/wortgitter-c64ab/databases/(default)/documents";
const STORE = "https://firestore.googleapis.com/v1/" + ROOT;
const TEXT = {
  working: ["Wird gelöscht …", "Deleting …", "Sedang dihapus …"],
  done: ["Dein Konto und alle Daten wurden gelöscht.", "Your account and all its data have been deleted.", "Akunmu dan semua datanya sudah dihapus."],
  login: ["E-Mail oder Passwort ist falsch. Es wurde nichts gelöscht.", "Email or password is wrong. Nothing was deleted.", "Email atau kata sandi salah. Tidak ada yang dihapus."],
  tries: ["Zu viele Versuche. Bitte versuch es später noch einmal.", "Too many attempts. Please try again later.", "Terlalu banyak percobaan. Coba lagi nanti."],
  failed: ["Das Löschen ist nicht vollständig gelungen. Bitte versuch es noch einmal oder schreib uns.", "Deletion was not completed. Please try again or write to us.", "Penghapusan belum selesai. Coba lagi atau hubungi kami."],
  needEmail: ["Gib zuerst deine E-Mail-Adresse ein.", "Enter your email address first.", "Masukkan alamat emailmu terlebih dahulu."],
  resetSent: ["Wenn es zu dieser Adresse ein Konto gibt, ist eine E-Mail unterwegs.", "If this address has an account, an email is on its way.", "Jika ada akun dengan alamat ini, email sedang dikirim."],
};
const $ = id => document.getElementById(id);

function say(key, bad = false) {
  const spans = ["de", "en", "id"].map((l, i) => Object.assign(document.createElement("span"), { lang: l, textContent: TEXT[key][i] }));
  $("status").replaceChildren(...spans);
  $("status").className = bad ? "bad" : "";
}

async function post(url, body, token) {
  const headers = { "Content-Type": "application/json" };
  if (token) headers.Authorization = "Bearer " + token;
  const r = await fetch(url, { method: "POST", headers, body: JSON.stringify(body) });
  const text = await r.text();
  if (!r.ok) throw new Error(text);
  return JSON.parse(text);
}
const auth = (action, body) => post(`https://identitytoolkit.googleapis.com/v1/accounts:${action}?key=${KEY}`, body);

/** ISO weeks from the first version with accounts until today, as in Stats.allWeeks of the app. */
function allWeeks() {
  const weeks = [], day = 86400000;
  for (let monday = Date.UTC(2026, 11, 21); monday <= Date.now(); monday += 7 * day) {
    const year = new Date(monday + 3 * day).getUTCFullYear();  // the Thursday decides the year
    const n = Math.floor((monday + 3 * day - Date.UTC(year, 0, 1)) / (7 * day)) + 1;
    weeks.push(`${year}-W${String(n).padStart(2, "0")}`);
  }
  return weeks;
}

async function remove(names, token) {
  for (let i = 0; i < names.length; i += 100)
    await post(STORE + ":commit", { writes: names.slice(i, i + 100).map(n => ({ delete: n })) }, token);
}

$("form").addEventListener("submit", async e => {
  e.preventDefault();
  $("delete").disabled = $("forgot").disabled = true;
  say("working");
  try {
    const { localId: uid, idToken } = await auth("signInWithPassword", { email: $("email").value.trim(), password: $("password").value, returnSecureToken: true });
    // The profile goes first: without it, devices that are still signed in stop uploading.
    await remove([`${ROOT}/users/${uid}`, ...allWeeks().map(w => `${ROOT}/ranking/${w}/players/${uid}`)], idToken);
    for (;;) {
      const page = await post(`${STORE}/users/${uid}:runQuery`, { structuredQuery: { from: [{ collectionId: "games" }], select: { fields: [{ fieldPath: "__name__" }] }, limit: 300 } }, idToken);
      const names = page.filter(r => r.document).map(r => r.document.name);
      if (!names.length) break;
      await remove(names, idToken);
    }
    await auth("delete", { idToken });  // last, so that a failure before it can be repeated
    $("form").reset();
    say("done");
  } catch (err) {
    const m = String(err.message);
    say(/INVALID_LOGIN|INVALID_PASSWORD|EMAIL_NOT_FOUND|USER_DISABLED|INVALID_EMAIL/.test(m) ? "login" : /TOO_MANY/.test(m) ? "tries" : "failed", true);
  } finally {
    $("delete").disabled = $("forgot").disabled = false;
  }
});

$("forgot").addEventListener("click", async () => {
  if (!$("email").value.trim() || !$("email").checkValidity()) return say("needEmail", true);
  try {
    await auth("sendOobCode", { requestType: "PASSWORD_RESET", email: $("email").value.trim() });
    say("resetSent");
  } catch (err) {
    if (/EMAIL_NOT_FOUND/.test(err.message)) say("resetSent"); else say(/TOO_MANY|LIMIT/.test(err.message) ? "tries" : "failed", true);
  }
});
