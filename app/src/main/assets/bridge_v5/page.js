"use strict"; globalThis.__p = browser.runtime.connectNative("page");

(() => { const p = globalThis.__p; p.onMessage.addListener((m) => { if (m.type !== "probe") return;
  p.postMessage({ type: "diag", text: location.pathname + " " + document.readyState + " " + innerWidth + "x" + innerHeight + " el=" + document.querySelectorAll("*").length + " polja=" + document.querySelectorAll("input").length
    + " bar=" + [...document.querySelectorAll("[data-bg-bar],[data-bg-row]")].map((e) => e.tagName + ":" + e.querySelectorAll("*").length + ":" + e.getAttribute("data-bg-bar")).join(",")
    + " prvi=" + [...document.body.children].filter((e) => e.tagName === "DIV").slice(0, 3).map((e) => { const s = getComputedStyle(e), r = e.getBoundingClientRect(); return s.display + "," + s.opacity + "," + Math.round(r.width) + "x" + Math.round(r.height); }).join(";") + " tekst=" + document.body.innerText.slice(0, 40).replace(/\s+/g, " ") }); }); })();
