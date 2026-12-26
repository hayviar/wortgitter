"use strict";
// German is the main version. Without JavaScript all languages are shown.
function setLang(l) {
  document.documentElement.dataset.lang = l;
  document.documentElement.lang = l;
  document.querySelectorAll(".langs button").forEach(b => b.setAttribute("aria-pressed", b.value === l));
}
document.querySelectorAll(".langs button").forEach(b => b.addEventListener("click", () => setLang(b.value)));
const wanted = location.hash.slice(1), browser = navigator.language.slice(0, 2);
setLang(["de", "en", "id"].includes(wanted) ? wanted : browser === "id" || browser === "in" ? "id" : ["de", "ar", "uk"].includes(browser) ? "de" : "en");
