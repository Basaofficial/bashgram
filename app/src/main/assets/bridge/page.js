"use strict";
(() => {
  const port = typeof browser !== "undefined" ? browser.runtime.connectNative("page") : null;

  const overflows = (el, axis) => {
    const x = axis === "x";
    const room = x ? el.scrollWidth - el.clientWidth : el.scrollHeight - el.clientHeight;
    if (room < 8) return false;
    const style = getComputedStyle(el);
    return /auto|scroll/.test(x ? style.overflowX : style.overflowY);
  };

  /** Moze li se element pod prstom pomjeriti vodoravno (karusel, red sa storyjima). */
  const horizontalRoom = (target) => {
    let left = false, right = false;
    for (let el = target; el && el !== document.body && el !== document.documentElement; el = el.parentElement) {
      if (overflows(el, "x")) {
        const max = el.scrollWidth - el.clientWidth;
        const at = Math.abs(el.scrollLeft);
        left = left || at > 4;
        right = right || at < max - 4;
      }
    }
    return { left, right };
  };

  /** Element koji se skrola na sredini ekrana: Reels i chat ne skrolaju cijelu stranicu. */
  const scroller = () => {
    const mid = document.elementFromPoint(innerWidth / 2, innerHeight / 2);
    for (let el = mid; el && el !== document.body && el !== document.documentElement; el = el.parentElement) {
      if (overflows(el, "y")) return el;
    }
    return document.scrollingElement || document.documentElement;
  };

  let trip = 0;
  const go = (path) => {
    const mine = ++trip;
    // Klik na Instagramov vlastiti link mijenja sekciju bez ponovnog ucitavanja cijele stranice.
    const link = [...document.querySelectorAll("a[href]")].find((a) => a.getAttribute("href") === path);
    if (!link) return location.assign(path);
    const before = location.href;
    link.click();
    // Rezerva ako klik nije uspio. Vazi samo zadnji zahtjev: brzo lijevo-desno ne smije vratiti stari.
    setTimeout(() => { if (mine === trip && location.href === before) location.assign(path); }, 3000);
  };

  // ---- vise prostora: sakrij trake i dugmad ----

  const page = () => {
    const p = location.pathname;
    return p === "/" ? "feed" : p.startsWith("/reels") ? "reels" : "other";
  };

  // Instagram mijenja imena klasa, pa se ikone prepoznaju po obliku ili nazivu.
  const LIKE = /^(like|sviđa mi se|označi da mi se sviđa|gefällt mir)$/i;
  const UNLIKE = /^(unlike|ne sviđa mi se|više mi se ne sviđa|gefällt mir nicht mehr)$/i;
  const COMMENT = /^(comment|komentar|komentiraj|komentariši|kommentieren|kommentar)$/i;
  const SHARE = /^(share|share post|direct|podijeli|pošalji|teilen|senden)$/i;
  const label = (svg) => (svg.getAttribute("aria-label") || svg.querySelector("title")?.textContent || "").trim();
  const big = (svg) => (parseFloat(svg.getAttribute("height")) || svg.getBoundingClientRect().height) >= 20;
  const shape = (svg, start) => (svg.querySelector("path")?.getAttribute("d") || "").startsWith(start);
  const isLike = (svg) => big(svg) && (LIKE.test(label(svg)) || shape(svg, "M16.792 3.904"));
  const isUnlike = (svg) => big(svg) && (UNLIKE.test(label(svg)) || shape(svg, "M34.6 3.1"));
  const hearts = (root) => [...root.querySelectorAll("svg")].filter((s) => isLike(s) || isUnlike(s));

  /** Najmanji element koji drzi srce, komentar i slanje. */
  const rowOf = (heart) => {
    for (let el = heart.parentElement, i = 0; el && i < 9; el = el.parentElement, i++) {
      if (el.matches("article, main, body") || el.querySelector("video")) return null;
      if ([...el.querySelectorAll("svg")].filter(big).length < 3) continue;
      // Red je nizak, stupac na Reelsu uzak. Sve vece je dio objave i ne smije se sakriti.
      const r = el.getBoundingClientRect();
      return r.height > 110 && r.width > 110 ? null : el;
    }
    return null;
  };

  /** Traka preko cijele sirine, zalijepljena za vrh ili dno, koja sadrzi ovaj link. */
  const barOf = (link, now) => {
    if (innerHeight < 150) return null; // stranica jos nema pravu velicinu
    let found = null;
    for (let el = link; el && el !== document.body; el = el.parentElement) {
      if (el.matches("main, article") || el.querySelector("article, video, main, form, input")) break;
      const r = el.getBoundingClientRect();
      if (r.height > 100) break;
      if (r.width < innerWidth * 0.8 || r.height === 0) continue;
      if (r.bottom >= innerHeight - 6) found = [el, "bottom"];
      else if (r.top <= 6 && now !== "other") found = [el, "top"];
    }
    return found;
  };

  const hideBars = (selector, now) => {
    for (const a of document.querySelectorAll(selector)) {
      if (a.closest("[data-bg-bar]")) continue;
      const bar = barOf(a, now);
      if (bar) bar[0].setAttribute("data-bg-bar", bar[1]);
    }
  };

  // ---- reklame u feedu ----

  let ads = true;
  try { ads = localStorage.getItem("bashgram-ads") !== "off"; } catch { /* ostaje ukljuceno */ }
  const AD = /^(sponsored|gesponsert|anzeige|sponzorisano|sponzorirano|спонзорисано|sponzorirane|sponsorizzato|sponsorisée?|publicidad|patrocinado|gesponsord|sponsorowane|sponsorlu|sponsrat|sponset|sponsoreret|sponzorováno|sponzorované|hirdetés|sponsorizat|реклама|χορηγούμενη)$/i;
  const AD_LINK = 'a[href*="facebook.com/ads/"], a[href*="%2Fads%2Fig_redirect"], a[href*="/ads/about"]';

  /** Oznaka mora biti cijeli tekst elementa: opis koji samo pominje "sponsored" nije reklama. */
  const isAd = (article) => !!article.querySelector(AD_LINK)
    || [...article.querySelectorAll("span, a, div")].some((el) => !el.childElementCount && AD.test(el.textContent.trim()) && !el.closest("ul, h1"));

  let blocked = 0;
  const hideAds = () => {
    if (!ads) return;
    for (const article of document.querySelectorAll("article")) {
      // Instagram isti okvir zna popuniti drugom objavom, pa se provjerava svaki put.
      const ad = isAd(article);
      if (ad === article.hasAttribute("data-bg-ad")) continue;
      if (ad) blocked++;
      article.toggleAttribute("data-bg-ad", ad);
    }
  };
  const setAds = (on) => {
    if (on === ads) return;
    try { localStorage.setItem("bashgram-ads", on ? "on" : "off"); } catch { return tell("Nije sačuvano"); }
    location.reload();
  };

  const tidy = () => {
    const now = page();
    document.documentElement.dataset.bgPage = now;
    hideBars('a[href="/"], a[href="/reels/"], a[href="/explore/"]', now);
    if (now === "feed") hideBars('a[href="/direct/inbox/"], a[href="/notifications/"], a[href="/accounts/activity/"]', now);
    if (now === "feed") hideAds();
    if (now !== "other") for (const h of hearts(document)) {
      if (!h.closest("[data-bg-row]")) rowOf(h)?.setAttribute("data-bg-row", "");
    }
  };

  /** Link na vlastiti profil postoji samo u donjoj traci; aplikacija ga zapamti. */
  let me = "";
  const findMe = () => {
    const mine = [...document.querySelectorAll("[data-bg-bar] a[href]")]
      .find((a) => a.querySelector("img") && /^\/[\w.]+\/$/.test(a.getAttribute("href")));
    const path = mine?.getAttribute("href") || me;
    if (path !== me) port?.postMessage({ type: "me", path });
    return (me = path);
  };

  let waiting = 0;
  const later = () => {
    if (waiting) return;
    waiting = setTimeout(() => { waiting = 0; tidy(); findMe(); }, 250);
  };
  new MutationObserver(later).observe(document, { childList: true, subtree: true });
  addEventListener("popstate", later);
  later();

  // Kad Instagram odbije adresu ili primi previse zahtjeva, posalje potpuno praznu stranicu.
  addEventListener("load", () => setTimeout(() => {
    try {
      const parse = String(window.wrappedJSObject.JSON.parse);
      port?.postMessage({ type: "state", ads: !parse.includes("[native code]") });
    } catch { /* samo za zapis u logu */ }
    if (document.body && !document.body.childElementCount && !document.body.textContent.trim()) port?.postMessage({ type: "empty" });
  }, 1500));

  // ---- lajk, komentar, slanje ----

  const gap = (el, y) => {
    const r = el.getBoundingClientRect();
    return y < r.top ? r.top - y : y > r.bottom ? y - r.bottom : 0;
  };

  /** Srce objave na visini y: u feedu iz tog clanka, na Reelsu najblize na ekranu. */
  const heartAt = (y, target) => {
    const article = target?.closest?.("article")
      || [...document.querySelectorAll("article:not([data-bg-ad])")].sort((a, b) => gap(a, y) - gap(b, y))[0];
    if (article) return hearts(article)[0] || null;
    return hearts(document)
      .filter((h) => { const r = h.getBoundingClientRect(); return r.bottom > 0 && r.top < innerHeight; })
      .sort((a, b) => gap(a, y) - gap(b, y))[0] || null;
  };

  const press = (svg) => {
    const button = svg.closest('button, [role="button"], a') || svg.parentElement;
    button.click();
  };

  const tell = (text) => port?.postMessage({ type: "say", text });

  /** Samo lajka, nikad ne skida lajk. */
  const like = (y, target) => {
    const heart = heartAt(y, target);
    if (!heart) return tell("Nema objave");
    if (isUnlike(heart)) return tell("♥");
    press(heart);
    tell("♥");
    setTimeout(() => {
      const now = heart.isConnected ? heart : heartAt(y, target);
      if (now && isLike(now)) tell("Lajk nije prošao");
    }, 1500);
  };

  const act = (what) => {
    const y = innerHeight / 2;
    if (what === "like") return like(y);
    const heart = heartAt(y);
    const row = heart && (heart.closest("[data-bg-row]") || rowOf(heart));
    const wanted = what === "comment" ? COMMENT : SHARE;
    const icon = row && [...row.querySelectorAll("svg")].find((s) => wanted.test(label(s)));
    if (icon) press(icon);
    else tell("Dugme nije nađeno");
  };

  // ---- brzi odgovor ----

  const SEND = /^(send|pošalji|senden)$/i;
  const pause = (ms) => new Promise((done) => setTimeout(done, ms));
  const until = async (test, ms) => {
    for (let t = 0; t < ms; t += 50) {
      const found = test();
      if (found) return found;
      await pause(50);
    }
    return test();
  };
  const seen = (el) => el.getClientRects().length > 0;
  const composer = () => [...document.querySelectorAll('textarea, [contenteditable="true"]')].filter(seen).pop();
  const content = (box) => (box.matches("textarea") ? box.value : box.textContent).trim();

  const write = async (box, text) => {
    box.focus();
    if (box.matches("textarea")) {
      Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, "value").set.call(box, text);
      box.dispatchEvent(new InputEvent("input", { bubbles: true, inputType: "insertText", data: text }));
      return content(box) === text;
    }
    const selection = getSelection();
    selection.selectAllChildren(box);
    selection.collapseToEnd();
    document.execCommand("insertText", false, text);
    if (await until(() => content(box) === text, 400)) return true;
    if (content(box) !== "") return false;
    const data = new DataTransfer();
    data.setData("text/plain", text);
    box.dispatchEvent(new ClipboardEvent("paste", { clipboardData: data, bubbles: true, cancelable: true }));
    return until(() => content(box) === text, 400);
  };

  const sendButton = (box) => {
    for (let el = box.parentElement, i = 0; el && el !== document.body && i < 7; el = el.parentElement, i++) {
      const button = [...el.querySelectorAll('button, [role="button"]')].find((b) => seen(b)
        && (SEND.test(b.textContent.trim()) || [...b.querySelectorAll("svg")].some((s) => SEND.test(label(s)))));
      if (button) return button;
    }
    return null;
  };

  let replying = false;
  const reply = async (text) => {
    const where = location.pathname;
    if (replying || !where.startsWith("/direct/t/")) return;
    replying = true;
    try {
      const box = composer();
      if (!box) return tell("Polje za poruku nije nađeno");
      if (content(box)) return tell("Već imaš započetu poruku");
      if (!await write(box, text)) return tell("Nije upisano");
      const button = await until(() => sendButton(box), 700);
      // Razgovor se u medjuvremenu mogao promijeniti: tada se ne salje.
      if (location.pathname !== where) return;
      if (button) button.click();
      else box.dispatchEvent(new KeyboardEvent("keydown", { key: "Enter", code: "Enter", keyCode: 13, which: 13, bubbles: true, cancelable: true }));
      tell(await until(() => !box.isConnected || !content(box), 3000) ? "Poslano" : "Nije poslano, dodirni Pošalji");
      box.blur();
    } finally {
      replying = false;
    }
  };

  // ---- stednja: video se pusta samo na dodir ----

  let saver = false, tapAt = -1e9;
  addEventListener("play", (e) => {
    if (saver && e.target.tagName === "VIDEO" && performance.now() - tapAt > 1000) e.target.pause();
  }, true);
  const save = (on) => {
    if (on && !saver) for (const v of document.querySelectorAll("video")) if (!v.paused) v.pause();
    saver = on;
  };

  let start = null, last = null;
  addEventListener("touchstart", (e) => {
    const t = e.touches[0];
    start = e.touches.length === 1 ? { x: t.clientX, y: t.clientY, at: e.timeStamp } : null;
  }, { passive: true, capture: true });
  addEventListener("touchend", (e) => {
    const t = e.changedTouches[0];
    if (!e.isTrusted || e.target.closest?.("button, input, textarea")) { last = null; return; }
    const near = (a) => a && Math.hypot(t.clientX - a.x, t.clientY - a.y) < 30;
    if (!near(start) || e.timeStamp - start.at > 250) { last = null; return; }
    tapAt = performance.now();
    if (page() === "other") { last = null; return; }
    if (near(last) && e.timeStamp - last.at < 350) {
      last = null;
      const { clientY } = t, { target } = e;
      // Ako Instagram sam obradi dupli dodir, srce je tada vec puno i ne diramo ga.
      const from = location.href;
      setTimeout(() => { if (location.href === from) like(clientY, target); }, 250);
    } else last = { x: t.clientX, y: t.clientY, at: e.timeStamp };
  }, { passive: true, capture: true });

  const onMessage = (m) => {
    if (m.type === "scroll") scroller().scrollBy({ top: m.dy, behavior: "auto" });
    else if (m.type === "page") {
      const el = scroller();
      el.scrollBy({ top: m.dir * el.clientHeight, behavior: "smooth" });
    } else if (m.type === "act") act(m.what);
    else if (m.type === "reply") reply(m.text);
    else if (m.type === "saver") save(m.on);
    else if (m.type === "ads") setAds(m.on);
    else if (m.type === "go") {
      if (location.pathname === m.path) trip++;
      else go(m.path);
    }
  };

  if (port) {
    port.onMessage.addListener(onMessage);
    addEventListener("touchstart", (e) => {
      if (e.touches.length === 1) port.postMessage({ type: "touch", ...horizontalRoom(e.target) });
    }, { passive: true, capture: true });
  } else {
    globalThis.__bashgram = { onMessage, horizontalRoom, scroller, findMe };
  }
})();
