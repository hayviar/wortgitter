// Runs the account deletion page in a real browser against the Firebase emulators. Start with:
//   cd firebase && firebase emulators:exec --project demo-wortgitter --only auth,firestore "node ../docs-test/delete-page.test.js"
const assert = require("assert"), fs = require("fs"), http = require("http"), path = require("path");
const { chromium } = require("playwright");
const DOCS = path.join(__dirname, "../docs"), SHOTS = process.env.SHOTS;
const AUTH = `http://${process.env.FIREBASE_AUTH_EMULATOR_HOST}/identitytoolkit.googleapis.com/v1/accounts:`;
const REAL = "wortgitter-c64ab", TEST = "demo-wortgitter";
const ROOT = `projects/${TEST}/databases/(default)/documents`, STORE = `http://${process.env.FIRESTORE_EMULATOR_HOST}/v1/`;
const json = (url, body, token = "owner") => fetch(url, { method: body ? "POST" : "GET", headers: { "Content-Type": "application/json", Authorization: "Bearer " + token }, body: body && JSON.stringify(body) });
const TYPES = { ".html": "text/html", ".css": "text/css", ".js": "text/javascript" };

(async () => {
  const server = http.createServer((q, r) => {
    const f = path.join(DOCS, q.url === "/" ? "index.html" : path.basename(q.url));
    if (!fs.existsSync(f)) return r.writeHead(404).end();
    r.writeHead(200, { "Content-Type": TYPES[path.extname(f)] }).end(fs.readFileSync(f));
  }).listen(0);
  const base = `http://127.0.0.1:${server.address().port}/`;
  const users = [];
  for (const n of ["a", "b"]) {
    const u = await (await json(AUTH + "signUp?key=k", { email: `${n}${Date.now()}@example.com`, password: "geheim123", returnSecureToken: true })).json();
    const names = [`users/${u.localId}`, ...Array.from({ length: 320 }, (_, i) => `users/${u.localId}/games/g${i}`), `ranking/2026-W52/players/${u.localId}`];
    const r = await json(STORE + ROOT + ":commit", { writes: names.map(x => ({ update: { name: `${ROOT}/${x}`, fields: { data: { stringValue: "{}" } } } })) });
    assert.equal(r.status, 200, await r.text());
    users.push({ ...u, names });
  }
  const left = async u => (await Promise.all([u.names[0], u.names[1], u.names[320], u.names[321]].map(async n => (await json(STORE + ROOT + "/" + n)).status))).join();

  const browser = await chromium.launch();
  const page = await browser.newPage({ viewport: { width: 400, height: 850 }, deviceScaleFactor: 2, locale: "de-AT" });
  const errors = []; page.on("pageerror", e => errors.push(String(e)));
  page.on("console", m => { if (/Content Security/.test(m.text())) errors.push(m.text()); });
  // The page itself only knows the real addresses; send them to the emulators.
  await page.route("https://*.googleapis.com/**", async route => {
    const q = route.request(), u = new URL(q.url());
    const cors = { "Access-Control-Allow-Origin": "*", "Access-Control-Allow-Headers": "authorization, content-type" };
    if (q.method() === "OPTIONS") return route.fulfill({ status: 204, headers: cors });
    const to = u.host.startsWith("identity") ? AUTH + u.pathname.split("accounts:")[1] + u.search : STORE + u.pathname.slice(4).replace(REAL, TEST);
    const r = await fetch(to, { method: "POST", headers: { "Content-Type": "application/json", ...(q.headers().authorization && { Authorization: q.headers().authorization }) }, body: q.postData().replaceAll(REAL, TEST) });
    await route.fulfill({ status: r.status, headers: cors, contentType: "application/json", body: (await r.text()).replaceAll(TEST, REAL) });
  });
  const shot = n => SHOTS && page.screenshot({ path: `${SHOTS}/${n}.png`, fullPage: true });

  await page.goto(base + "konto-loeschen.html"); await shot("delete-de");
  await page.click("#delete"); assert.equal(await page.textContent("#status"), "");  // nothing without input and tick
  await page.fill("#email", users[0].email); await page.fill("#password", "falsch123"); await page.check("#sure");
  await page.click("#delete"); await page.getByText("Es wurde nichts gelöscht").waitFor();
  assert.equal(await left(users[0]), "200,200,200,200");
  await page.fill("#password", "geheim123"); await page.click("#delete");
  await page.getByText("Dein Konto und alle Daten wurden gelöscht").waitFor(); await shot("delete-done");
  assert.equal(await left(users[0]), "404,404,404,404"); assert.equal(await left(users[1]), "200,200,200,200");
  assert.equal((await json(AUTH + "signInWithPassword?key=k", { email: users[0].email, password: "geheim123" })).status, 400);
  assert.equal((await json(AUTH + "signInWithPassword?key=k", { email: users[1].email, password: "geheim123" })).status, 200);
  await page.fill("#email", users[1].email); await page.click("#forgot"); await page.getByText("ist eine E-Mail unterwegs").waitFor();
  await page.click("text=English"); await page.getByText("If this address has an account").waitFor(); await shot("delete-en");
  await page.click("text=Indonesia"); await page.getByText("Jika ada akun dengan alamat ini").waitFor(); await shot("delete-id");
  for (const p of ["", "datenschutz.html", "impressum.html"]) {
    await page.goto(base + p); await shot("page-" + (p || "index"));
    assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth));
    for (const h of await page.$$eval("a[href]", as => as.map(a => a.getAttribute("href")).filter(h => !h.startsWith("http"))))
      assert.equal((await fetch(new URL(h.split("#")[0], base + p))).status, 200, h);
  }
  // Every page has the same sections in every language, and shows only the chosen one.
  for (const p of ["index.html", "datenschutz.html", "impressum.html", "konto-loeschen.html"]) {
    const tags = {};
    for (const l of ["de", "en", "id"]) {
      await page.goto("about:blank"); await page.goto(base + p + "#" + l); await shot(`${l}-${p}`);
      assert.deepEqual(await page.$$eval("main [lang]", es => [...new Set(es.filter(e => e.offsetParent).map(e => e.lang))]), [l]);
      assert.equal(await page.getAttribute(`.langs button[value=${l}]`, "aria-pressed"), "true");
      assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), p + l);
      tags[l] = await page.$$eval(`main [lang=${l}] *`, es => es.map(e => e.tagName).join());
      for (const h of await page.$$eval(`main [lang=${l}] a[href$=".html"], main [lang=${l}] a[href*=".html#"]`, as => as.map(a => a.getAttribute("href")))) assert.ok(h.endsWith("#" + l), h);
    }
    assert.equal(tags.en, tags.de, p); assert.equal(tags.id, tags.de, p);
  }
  assert.deepEqual(errors, []);
  await browser.close(); server.close(); console.log("delete page OK");
})().catch(e => { console.error(e); process.exit(1); });
