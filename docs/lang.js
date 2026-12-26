"use strict";
// German is the main version. Without JavaScript both languages are shown.
function setLang(l) {
  document.documentElement.dataset.lang = l;
  document.documentElement.lang = l;
  document.querySelectorAll(".langs button").forEach(b => b.setAttribute("aria-pressed", b.value === l));
}
document.querySelectorAll(".langs button").forEach(b => b.addEventListener("click", () => setLang(b.value)));
setLang(location.hash === "#en" || !/^(de|ar|uk)/.test(navigator.language) ? "en" : "de");
