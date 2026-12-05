// Homedroid for Linux: small adjustments to the upstream dashboard (assets/dashboard.html is
// served unchanged; the build appends this script). Wording that assumes a phone becomes
// computer wording, and desktops without a battery get no battery card.
(() => {
  // 1. No battery card on machines without one (upstream always draws it).
  const wrap = () => {
    if (typeof window.stat !== 'function' || window.stat.linux) return;
    const orig = window.stat;
    window.stat = function (ic, k, v, sub, pct) {
      if (ic === 'battery' && Number(pct) < 0) return '';
      return orig.apply(this, arguments);
    };
    window.stat.linux = true;
  };
  wrap();
  document.addEventListener('DOMContentLoaded', wrap);

  // 2. Phone wording in visible text, placeholders and labels.
  const swaps = [
    [/Enter the dashboard password shown in the Homedroid app on your phone\./g,
      'Enter the dashboard password printed when the server first started (homedroid-server --show-password).'],
    [/ · Android (?=[A-Z])/g, ' · '],
    [/\bReach this phone\b/g, 'Reach this computer'],
    [/\bthis phone\b/g, 'this computer'],
    [/\bThis phone\b/g, 'This computer'],
    [/\bwhole phone\b/g, 'whole computer'],
    [/\byour only phone\b/g, 'your only node'],
    [/\bthe other phone's\b/g, "the other node's"],
    [/\bon the phone\b/g, 'on this computer'],
    [/\bthe phone's storage\b/g, "this computer's storage"],
    [/\bPhone storage\b/g, 'Homedroid storage'],
  ];
  // 3. Web hosting moved off 8080 (HOMEDROID_WEB_PORT): show and open the real port.
  const WEB = '__HOMEDROID_WEB_PORT__';
  if (/^\d+$/.test(WEB) && WEB !== '8080') {
    swaps.push([/\bPort 8080\b/g, 'Port ' + WEB], [/\bport 8080\b/g, 'port ' + WEB], [/:8080\b/g, ':' + WEB]);
    const open = window.open;
    window.open = function (url, ...rest) {
      if (typeof url === 'string') url = url.replace(/:8080(?=\/|$)/, ':' + WEB);
      return open.call(this, url, ...rest);
    };
    document.addEventListener('click', (e) => {
      const a = e.target.closest && e.target.closest('a[href*=":8080"]');
      if (a) a.href = a.href.replace(/:8080(?=\/|$)/, ':' + WEB);
    }, true);
  }
  const fix = (s) => { for (const [re, to] of swaps) s = s.replace(re, to); return s; };
  const ATTRS = ['placeholder', 'title', 'aria-label'];
  const walk = (root) => {
    const w = document.createTreeWalker(root, NodeFilter.SHOW_TEXT);
    for (let n = w.nextNode(); n; n = w.nextNode()) {
      if (/phone|Android|8080/.test(n.nodeValue)) { const t = fix(n.nodeValue); if (t !== n.nodeValue) n.nodeValue = t; }
    }
    if (root.querySelectorAll) for (const el of root.querySelectorAll('[placeholder],[title],[aria-label],option')) {
      for (const a of ATTRS) { const v = el.getAttribute(a); if (v && /phone/.test(v)) el.setAttribute(a, fix(v)); }
    }
  };
  const start = () => {
    walk(document.body);
    let queued = false;
    new MutationObserver(() => {
      if (queued) return;
      queued = true;
      requestAnimationFrame(() => { queued = false; walk(document.body); });
    }).observe(document.body, {childList: true, subtree: true, characterData: true});
    document.title = fix(document.title);
  };
  if (document.body) start(); else document.addEventListener('DOMContentLoaded', start);
})();
