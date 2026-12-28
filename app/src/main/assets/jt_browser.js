(function () {
  if (window.__jtSel) return;
  window.__jtSel = true;

  var timer = 0, pasteUntil = 0, shown = false;

  function send(o) { try { JTSel.onSel(JSON.stringify(o)); } catch (e) {} }
  function hide() { if (shown) { shown = false; send({ show: false }); } }

  // The editable element that has focus (text field, text area or contenteditable), if any
  function editor() {
    var a = document.activeElement;
    if (!a) return null;
    var t = (a.tagName || '').toUpperCase();
    if (t === 'TEXTAREA') return a;
    if (t === 'INPUT') {
      var ty = (a.type || 'text').toLowerCase();
      if (['text', 'search', 'url', 'tel', 'email', 'password', 'number', ''].indexOf(ty) >= 0) return a;
      return null;
    }
    if (a.isContentEditable) return a;
    return null;
  }

  function measure() {
    var el = editor(), txt = '', r = null, collapsed = true;
    try {
      var t = el ? (el.tagName || '').toUpperCase() : '';
      if (el && (t === 'INPUT' || t === 'TEXTAREA')) {
        var s = el.selectionStart, e = el.selectionEnd;
        if (s != null && e != null && e > s) { txt = el.value.substring(s, e); collapsed = false; }
        r = el.getBoundingClientRect();
      } else {
        var sel = window.getSelection();
        if (sel && sel.rangeCount > 0) {
          txt = sel.toString();
          collapsed = sel.isCollapsed;
          if (!collapsed || el) {
            r = sel.getRangeAt(0).getBoundingClientRect();
            if (r && r.width === 0 && r.height === 0 && el) r = el.getBoundingClientRect();
          }
        }
      }
    } catch (err) {}
    if (!r) return null;
    return { txt: txt, collapsed: collapsed, editable: !!el, r: r };
  }

  function update() {
    var m = measure();
    var show = false;
    if (m) {
      if (!m.collapsed && m.txt.length > 0) show = true;
      else if (m.editable && m.collapsed && Date.now() < pasteUntil) show = true;
      if (m.r.bottom < 0 || m.r.top > window.innerHeight) show = false;
      if (!m.editable && m.r.width === 0 && m.r.height === 0) show = false;
    }
    if (!show) { hide(); return; }
    var vv = window.visualViewport;
    var k = (vv ? vv.scale : 1) * (window.devicePixelRatio || 1);
    var ox = vv ? vv.offsetLeft : 0, oy = vv ? vv.offsetTop : 0;
    shown = true;
    send({
      show: true,
      text: m.txt.substring(0, 5000),
      editable: m.editable,
      collapsed: m.collapsed,
      l: (m.r.left - ox) * k,
      t: (m.r.top - oy) * k,
      r: (m.r.right - ox) * k,
      b: (m.r.bottom - oy) * k
    });
  }

  window.__jtClear = function () { pasteUntil = 0; };

  function schedule(ms) { clearTimeout(timer); timer = setTimeout(update, ms); }

  // The toolbar disappears while the selection handles are being dragged or the page scrolls, then comes back
  document.addEventListener('selectionchange', function () { hide(); schedule(380); });
  document.addEventListener('contextmenu', function () { pasteUntil = Date.now() + 1800; schedule(300); }, true);
  window.addEventListener('scroll', function () { if (shown) { hide(); schedule(300); } }, true);
  if (window.visualViewport) {
    window.visualViewport.addEventListener('scroll', function () { if (shown) { hide(); schedule(300); } });
    window.visualViewport.addEventListener('resize', function () { if (shown) { hide(); schedule(300); } });
  }

  // window.print() does nothing in a WebView: open the system print dialog (Save as PDF) instead
  try {
    var origPrint = window.print;
    window.print = function () {
      try { JTDl.print(); } catch (e) { try { origPrint.apply(window, arguments); } catch (e2) {} }
    };
  } catch (e) {}

  // Remember the file name a page gives to a download link (a[download]) so a saved blob keeps its name
  try {
    var origClick = HTMLAnchorElement.prototype.click;
    HTMLAnchorElement.prototype.click = function () {
      try { if (this.hasAttribute('download')) window.__jtDlName = this.getAttribute('download') || window.__jtDlName || ''; } catch (e) {}
      return origClick.apply(this, arguments);
    };
  } catch (e) {}
  document.addEventListener('click', function (ev) {
    try {
      var a = ev.target && ev.target.closest && ev.target.closest('a[download]');
      if (a) window.__jtDlName = a.getAttribute('download') || '';
    } catch (e) {}
  }, true);
})();

;(function(){if(window.__jtPost)return;window.__jtPost=1;
function rec(f,s){try{if(!f||String(f.method).toLowerCase()!=='post')return;var d=new FormData(f);
if(s&&s.name)d.append(s.name,s.value);var p=new URLSearchParams();d.forEach(function(v,k){if(typeof v==='string')p.append(k,v)});
JTDl.onPost(new URL(f.getAttribute('action')||location.href,location.href).href,p.toString())}catch(e){}}
document.addEventListener('submit',function(e){rec(e.target,e.submitter)},true);
var o=HTMLFormElement.prototype.submit;HTMLFormElement.prototype.submit=function(){rec(this);return o.call(this)};})();
