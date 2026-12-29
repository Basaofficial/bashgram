"use strict";
/*
 * Radi u svijetu same stranice: izbacuje reklame iz podataka prije nego ih Instagram iscrta.
 * Ako se bilo sta neocekivano desi, podaci prolaze netaknuti.
 */
(() => {
  try {
    if (localStorage.getItem("bashgram-ads") === "off") return;
  } catch { /* bez pristupa pohrani blokiranje ostaje ukljuceno */ }

  const MAYBE = /"xdt_injected_(?:reels|story)_units"|"ad":\s*\{/;
  const isObject = (v) => v !== null && typeof v === "object";

  /** Izbaci iz liste stavke feeda koje nose reklamu. */
  const cleanEdges = (edges) => {
    for (let i = edges.length - 1; i >= 0; i--) if (isObject(edges[i]?.node?.ad)) edges.splice(i, 1);
  };

  const prune = (root) => {
    let left = 20000; // granica posla, da veliki odgovor ne ukoci sat
    const stack = [root];
    while (stack.length && left-- > 0) {
      const at = stack.pop();
      if (Array.isArray(at)) {
        for (const v of at) if (isObject(v)) stack.push(v);
        continue;
      }
      if ("xdt_injected_reels_units" in at) delete at.xdt_injected_reels_units;
      if (isObject(at.xdt_injected_story_units)) delete at.xdt_injected_story_units.ad_media_items;
      if (Array.isArray(at.edges)) cleanEdges(at.edges);
      for (const k in at) if (isObject(at[k])) stack.push(at[k]);
    }
  };
  const clean = (value, text) => {
    try {
      if (isObject(value) && (text === undefined || MAYBE.test(text))) prune(value);
    } catch { /* nepoznat oblik podataka */ }
    return value;
  };

  const parse = JSON.parse;
  JSON.parse = function (text, reviver) {
    const value = arguments.length > 1 ? parse.call(this, text, reviver) : parse.call(this, text);
    return typeof text === "string" && text.length > 60 ? clean(value, text) : value;
  };
  const json = Response.prototype.json;
  Response.prototype.json = function () {
    return json.call(this).then((value) => clean(value));
  };

  // Zasebni pozivi koji donose samo reklame.
  const ONLY_ADS = /\/ads\/igwww_ads_graphql\/|\/api\/v\d+\/injected_story_units\//;
  const open = XMLHttpRequest.prototype.open;
  XMLHttpRequest.prototype.open = function (method, url, ...rest) {
    this.bashgramAd = ONLY_ADS.test(String(url));
    return open.call(this, method, url, ...rest);
  };
  const send = XMLHttpRequest.prototype.send;
  XMLHttpRequest.prototype.send = function (body) {
    if (!this.bashgramAd) return send.call(this, body);
    // Isto sto stranica vidi kad blokator u pregledniku zaustavi zahtjev.
    setTimeout(() => {
      this.dispatchEvent(new ProgressEvent("error"));
      this.dispatchEvent(new ProgressEvent("loadend"));
    });
  };
  const get = window.fetch;
  window.fetch = function (input, init) {
    const url = typeof input === "string" ? input : input?.url ?? String(input);
    return ONLY_ADS.test(url) ? Promise.reject(new TypeError("NetworkError when attempting to fetch resource.")) : get.call(this, input, init);
  };
})();
