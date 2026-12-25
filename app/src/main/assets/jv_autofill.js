(function (DATA, OVERWRITE) {
  if (window.__jvRunning) return;
  window.__jvRunning = true;

  var filled = 0, missed = [];
  var OTHER = {}; // value typed into a "... (other)" box when the dropdown had no exact match
  var BN = /[\u0980-\u09FF]/;

  function sleep(ms) { return new Promise(function (r) { setTimeout(r, ms); }); }
  function txt(s) { return (s || '').replace(/\s+/g, ' ').trim(); }
  function norm(s) { return (s || '').toLowerCase().replace(/[^a-z0-9\u0980-\u09FF]+/g, ''); }
  function has(el, sel) { return !!el.querySelector(sel); }
  function isTrue(k) { return DATA[k] === 'true'; }
  function val(k) { return (DATA[k] || '').toString().trim(); }

  async function waitFor(fn, timeout, step) {
    var t = 0; step = step || 200;
    while (t <= timeout) { try { var r = fn(); if (r) return r; } catch (e) {} await sleep(step); t += step; }
    return null;
  }

  // ---------- section headings (document order) ----------
  var SECTIONS = [
    ['present', /present address|বর্তমান ঠিকানা/i],
    ['permanent', /permanent address|স্থায়ী ঠিকানা/i],
    ['ssc', /ssc\s*\/?\s*equivalent|^ssc\b/i],
    ['hsc', /hsc\s*\/?\s*equivalent|^hsc\b/i],
    ['graduation', /^graduation/i],
    ['masters', /^masters?/i],
    ['experience', /job experience/i],
    ['other', /other qualifications/i],
    ['verification', /verification code/i],
    ['basic', /basic information/i]
  ];

  function collectHeadings() {
    var found = [];
    var nodes = document.querySelectorAll('legend,h1,h2,h3,h4,h5,h6,div,span,td,th,p,b,strong,label');
    for (var i = 0; i < nodes.length; i++) {
      var el = nodes[i];
      if (has(el, 'input,select,textarea')) continue;
      var t = txt(el.textContent);
      if (!t || t.length > 70 || /same as|if applicable/i.test(t)) continue;
      for (var s = 0; s < SECTIONS.length; s++) {
        if (SECTIONS[s][1].test(t)) { found.push({ el: el, sec: SECTIONS[s][0] }); break; }
      }
    }
    // keep only the deepest element of each match
    return found.filter(function (a) {
      return !found.some(function (b) { return b !== a && a.el.contains(b.el); });
    });
  }

  function sectionOf(el, headings, meta) {
    var cur = null;
    for (var i = 0; i < headings.length; i++) {
      if (headings[i].el.compareDocumentPosition(el) & Node.DOCUMENT_POSITION_FOLLOWING) cur = headings[i].sec;
    }
    if (/permanent/i.test(meta)) return 'permanent';
    if (/present/i.test(meta) && (!cur || cur === 'basic')) return 'present';
    return cur || 'basic';
  }

  // ---------- label detection ----------
  function labelOf(el) {
    var t = '';
    if (el.id) {
      var l = null;
      try { l = document.querySelector('label[for="' + el.id.replace(/"/g, '') + '"]'); } catch (e) {}
      if (l) t = txt(l.textContent);
    }
    if (!t) { var p = el.closest('label'); if (p) t = txt(p.textContent); }
    if (!t) t = txt(el.getAttribute('aria-label'));
    if (!t) {
      var node = el;
      for (var i = 0; i < 4 && !t; i++) {
        if (!node.parentElement) break;
        var prev = node.previousElementSibling;
        if (prev && !has(prev, 'input,select,textarea') && !/^(INPUT|SELECT|TEXTAREA)$/.test(prev.tagName)) {
          var pt = txt(prev.textContent);
          if (pt && pt.length < 90) { t = pt; break; }
        }
        node = node.parentElement;
        var prevNode = node.previousElementSibling;
        if (prevNode && !has(prevNode, 'input,select,textarea')) {
          var nt = txt(prevNode.textContent);
          if (nt && nt.length < 90) { t = nt; break; }
        }
      }
    }
    if (!t) t = txt(el.placeholder);
    return t;
  }

  function checkboxLabel(el) {
    var t = '';
    if (el.id) {
      try {
        var l = document.querySelector('label[for="' + el.id.replace(/"/g, '') + '"]');
        if (l) t = txt(l.textContent);
      } catch (e) {}
    }
    if (!t) { var p = el.closest('label'); if (p) t = txt(p.textContent); }
    if (!t) {
      var n = el.nextSibling;
      while (n && !txt(n.textContent)) n = n.nextSibling;
      if (n) t = txt(n.textContent);
    }
    if (!t && el.parentElement) {
      var pt = txt(el.parentElement.textContent);
      if (pt.length < 40) t = pt;
    }
    return t || labelOf(el);
  }

  // ---------- controls ----------
  function controls() {
    var all = document.querySelectorAll('input,select,textarea');
    var out = [];
    for (var i = 0; i < all.length; i++) {
      var el = all[i];
      if (el.closest('#__jv_banner')) continue;
      var type = (el.type || '').toLowerCase();
      if (/^(hidden|submit|button|image|file|password|reset|radio)$/.test(type)) continue;
      out.push(el);
    }
    return out;
  }

  function isShown(el) {
    if (el.offsetParent !== null) return true;
    try { return getComputedStyle(el).position === 'fixed'; } catch (e) { return false; }
  }

  // ---------- setters ----------
  function fire(el, names) {
    names.forEach(function (n) { el.dispatchEvent(new Event(n, { bubbles: true })); });
  }
  function setText(el, v) {
    var proto = el.tagName === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
    var d = Object.getOwnPropertyDescriptor(proto, 'value');
    if (d && d.set) d.set.call(el, v); else el.value = v;
    fire(el, ['input', 'change', 'blur']);
  }
  function setDate(el, dmy) {
    var m = /^(\d{1,2})[-\/.](\d{1,2})[-\/.](\d{4})$/.exec(dmy);
    if (!m) return false;
    var dd = ('0' + m[1]).slice(-2), mm = ('0' + m[2]).slice(-2), yy = m[3];
    if ((el.type || '').toLowerCase() === 'date') setText(el, yy + '-' + mm + '-' + dd);
    else setText(el, dd + '-' + mm + '-' + yy);
    return true;
  }

  // ---------- select matching ----------
  var SYN = [
    ['jashore', 'jessore'], ['barishal', 'barisal'], ['cumilla', 'comilla'], ['chattogram', 'chittagong'],
    ['bogura', 'bogra'], ['coxsbazar', 'coxbazar'], ['jhalokati', 'jhalakathi', 'jhalokathi', 'jhalakati'],
    ['maulvibazar', 'moulvibazar'], ['netrokona', 'netrakona'], ['chapainawabganj', 'nawabganj', 'chapainababganj'],
    ['brahmanbaria', 'brahamanbaria'], ['gaibandha', 'gaibanda'], ['sirajganj', 'sirajgonj'], ['habiganj', 'hobiganj'],
    ['munshiganj', 'munshigonj'], ['narsingdi', 'narshingdi'], ['islam', 'muslim'], ['hinduism', 'hindu'],
    ['buddhism', 'buddhist'], ['christianity', 'christian'], ['thirdgender', 'transgender', 'hijra'],
    ['personwithdisability', 'physicallychallenged', 'disabled', 'disability', 'handicapped', 'প্রতিবন্ধী'],
    ['freedomfighter', 'freedomfighterchild', 'childoffreedomfighter', 'মুক্তিযোদ্ধা'], ['ethnicminority', 'tribal', 'ethnic', 'উপজাতি'],
    ['ansarvdp', 'ansar', 'vdp'], ['businessstudies', 'commerce', 'business'], ['humanities', 'arts'], ['technical', 'vocational'], ['male', 'পুরুষ'], ['female', 'মহিলা', 'নারী'],
    ['bangladeshi', 'bangladesh', 'বাংলাদেশী'],
    ['firstdivision', '1stdivision'], ['seconddivision', '2nddivision'], ['thirddivision', '3rddivision'],
    ['firstclass', '1stclass'], ['secondclass', '2ndclass'], ['thirdclass', '3rdclass'],
    ['notapplicable', 'none', 'na', 'nil']
  ];
  var YES_KEYS = ['national_id', 'birth_registration', 'passport_id', 'computer_skills'];

  function score(key, wantRaw, optText, optVal) {
    var w = norm(wantRaw), o = norm(optText), v = norm(optVal);
    if (!w || (!o && !v)) return 0;
    if (txt(optText).toLowerCase() === txt(wantRaw).toLowerCase()) return 110;
    if (YES_KEYS.indexOf(key) >= 0) {
      var yes = /^(yes|y|true|have|available|departmental|হ্যাঁ|আছে)/, no = /^(no|n|false|none|not|non|নেই|না)/;
      var want = w.charAt(0) === 'y' ? yes : no;
      if (want.test(o) || want.test(v)) return 90;
      return 0;
    }
    if (key === 'quota' && (w === 'none' || w === 'notapplicable')) return /^(none|general|noquota|nil|na|notapplicable|নেই)/.test(o) ? 90 : 0;
    if (/_gpa$/.test(key)) {
      var gw = parseFloat(wantRaw), go = parseFloat(optText), gv = parseFloat(optVal);
      if (!isNaN(gw) && (gw === go || gw === gv)) return 100;
    }
    if (o === w || v === w) return 100;
    for (var i = 0; i < SYN.length; i++) {
      var g = SYN[i];
      if (g.indexOf(w) >= 0 && (g.indexOf(o) >= 0 || g.indexOf(v) >= 0)) return 85;
    }
    if (key === 'duration') {
      var dw = wantRaw.match(/\d+(?:\.\d+)?/), dopt = (optText + ' ' + optVal).match(/\d+(?:\.\d+)?/);
      if (dw && dopt && parseFloat(dw[0]) === parseFloat(dopt[0]) && !/\+/.test(optText) === !/\+/.test(wantRaw)) return 80;
    }
    if (o.indexOf(w) === 0 || w.indexOf(o) === 0) return o.length > 2 ? 75 : 0;
    if (o.indexOf(w) >= 0 || (w.length > 3 && w.indexOf(o) >= 0 && o.length > 3)) return 60;
    // token overlap (e.g. "GPA (out of 5)" vs "GPA out of 5")
    var a = wantRaw.toLowerCase().split(/[^a-z0-9]+/).filter(Boolean);
    var b = (optText || '').toLowerCase().split(/[^a-z0-9]+/).filter(Boolean);
    if (a.length && b.length) {
      var common = a.filter(function (x) { return b.indexOf(x) >= 0; }).length;
      var ratio = common / Math.max(a.length, b.length);
      if (ratio >= 0.6) return Math.round(ratio * 50);
    }
    return 0;
  }

  function pickOption(el, key, want) {
    var best = null, bestScore = 0;
    for (var i = 0; i < el.options.length; i++) {
      var op = el.options[i];
      if (op.disabled || (op.value === '' && i === 0)) continue;
      var s = score(key, want, op.text, op.value);
      if (s > bestScore) { bestScore = s; best = op; }
    }
    return bestScore >= 40 ? best : null;
  }

  function selectIsEmpty(el) {
    return el.selectedIndex <= 0 || el.value === '';
  }

  async function fillSelect(el, key, want, overwrite) {
    if (!overwrite && !selectIsEmpty(el)) return 'skip';
    var op = pickOption(el, key, want);
    if (!op) {
      // Wait only when the list is still empty (district -> upazila loads by AJAX), and only once per
      // control. A list that is already loaded but has no match is a plain miss - no waiting.
      var real = 0;
      for (var q = 0; q < el.options.length; q++) if (!el.options[q].disabled && el.options[q].value !== '') real++;
      if (real === 0 && !el.__jvWaited) {
        el.__jvWaited = true;
        op = await waitFor(function () { return pickOption(el, key, want); }, 3000, 150);
      }
    }
    if (!op && /^(ssc|hsc)_(board|group)$|^(graduation|masters)_(institution|degree)$/.test(key)) {
      // no exact entry in the list -> choose "Other" and type the value into the extra box
      for (var j = 0; j < el.options.length; j++) {
        if (!el.options[j].disabled && norm(el.options[j].text) === 'other') { op = el.options[j]; OTHER[key] = want; break; }
      }
    }
    if (!op) { if (el.options.length > 1) el.__jvMiss = true; return 'miss'; }
    el.value = op.value;
    op.selected = true;
    fire(el, ['input', 'change']);
    return 'ok';
  }

  // ---------- field rules ----------
  var ADDR_RULES = [
    ['care_of', /care of|c\/o/i], ['village_road', /village|road|house|flat/i],
    ['district', /district/i], ['upazila', /upazila|upozila|thana|p\.?\s?s\b/i],
    ['post_office', /post office/i], ['post_code', /post ?code|zip/i]
  ];
  var SCHOOL_RULES = [
    ['exam', /examination|exam/i], ['board', /board/i], ['roll', /roll/i],
    ['group', /group|subject/i], ['result', /result/i], ['year', /passing year|year/i]
  ];
  var HIGHER_RULES = [
    ['exam', /examination|exam/i], ['institution', /university|inst/i], ['year', /passing year|year/i],
    ['degree', /subject|degree/i], ['result', /result/i], ['duration', /duration/i]
  ];

  function firstMatch(rules, lb) {
    for (var i = 0; i < rules.length; i++) if (rules[i][1].test(lb)) return rules[i][0];
    return null;
  }

  function gpaLike(low, meta) {
    return /gpa|cgpa|grade ?point|marks/i.test(low) || /gpa/i.test(meta);
  }

  // Result row: first control = result type; any further control in the same section
  // (labelled or not, text box or select) = the GPA / CGPA value.
  function resultKey(sec, isSel, st) {
    st.res[sec] = (st.res[sec] || 0) + 1;
    if (st.res[sec] > 1 || !isSel) return sec + '_gpa';
    return sec + '_result';
  }

  // Returns the profile key a control maps to, or null. State tracks experience blocks.
  function resolveKey(el, sec, lb, st, meta) {
    var tag = el.tagName, type = (el.type || '').toLowerCase();
    var isSel = tag === 'SELECT', isChk = type === 'checkbox', isDate = type === 'date';
    var low = lb.toLowerCase();

    if (/verification|captcha|declare|submit/i.test(low) || sec === 'verification') return null;

    // inputs identified by their name (their labels are missing or unreliable)
    var om = /(?:^|\s)(ssc|hsc|gra|mas)_(board|group|institute|subject)_other(?!\S)/.exec(meta);
    if (om) {
      var pfx = { ssc: 'ssc', hsc: 'hsc', gra: 'graduation', mas: 'masters' }[om[1]];
      var fld = { board: 'board', group: 'group', institute: 'institution', subject: 'degree' }[om[2]];
      return pfx + '_' + fld + '_other';
    }
    if (/(?:^|\s)quota_details(?!\S)/.test(meta)) return 'quota_details';
    if (/(?:^|\s)is_dictation_required(?!\S)/.test(meta)) return 'is_dictation_required';
    if (/(?:^|\s)spouse_name(?!\S)/.test(meta)) return 'spouse_name';

    if (sec === 'present' || sec === 'permanent') {
      if (isChk) return null;
      var a = firstMatch(ADDR_RULES, low);
      return a ? sec + '_' + a : null;
    }
    if (sec === 'ssc' || sec === 'hsc') {
      if (isChk) return null;
      if (gpaLike(low, meta)) return sec + '_gpa';
      var s = firstMatch(SCHOOL_RULES, low);
      if (!s) return null;
      if (s === 'result') return resultKey(sec, isSel, st);
      if (s === 'roll' ? isSel : !isSel) return null; // roll = text box, everything else = select
      return sec + '_' + s;
    }
    if (sec === 'graduation' || sec === 'masters') {
      if (isChk) return null;
      if (gpaLike(low, meta)) return sec + '_gpa';
      var h = firstMatch(HIGHER_RULES, low);
      if (h === 'result') return resultKey(sec, isSel, st);
      return (h && isSel) ? sec + '_' + h : null;
    }
    if (sec === 'experience') {
      if (/employed on/i.test(low) && isSel) { st.exp++; st.dates = 0; }
      if (st.exp < 0) return null;
      var p = 'experience_' + st.exp + '_';
      if (isChk) return /current/i.test(low) ? p + 'current' : null;
      if (isDate) { var which = st.dates === 0 ? 'from' : 'to'; st.dates++; return p + which; }
      if (/employed on/i.test(low)) return p + 'employed_on';
      if (/organi[sz]ation/i.test(low)) return p + 'organization';
      if (/designation|post/i.test(low)) return p + 'designation';
      if (/description/i.test(low) || tag === 'TEXTAREA') return p + 'description';
      if (/address/i.test(low)) return p + 'address';
      return null;
    }
    if (sec === 'other') return /computer/i.test(low) ? 'computer_skills' : null;

    // basic information
    if (isChk) return null;
    if (BN.test(lb)) {
      if (/আবেদনকারী/.test(lb)) return 'applicant_name_bn';
      if (/পিতার/.test(lb)) return 'father_name_bn';
      if (/মাতার/.test(lb)) return 'mother_name_bn';
      if (/জন্ম/.test(lb)) return 'dob';
      return null;
    }
    if (/date of birth|birth date|dob/.test(low)) return 'dob';
    if (/confirm/.test(low) && /mobile/.test(low)) return 'confirm_mobile';
    if (/mobile/.test(low)) return 'mobile';
    if (/e-?mail/.test(low)) return 'email';
    if (/applicant/.test(low)) return 'applicant_name';
    if (/father/.test(low)) return 'father_name';
    if (/mother/.test(low)) return 'mother_name';
    if (/nationality/.test(low)) return 'nationality';
    if (/religion/.test(low)) return 'religion';
    if (/gender|sex/.test(low)) return 'gender';
    if (/marital/.test(low)) return 'marital_status';
    if (/quota/.test(low)) return 'quota';
    if (/departmental/.test(low)) return 'departmental_status';
    if (/birth reg/.test(low)) return isSel ? 'birth_registration' : 'birth_registration_number';
    if (/national id|\bnid\b/.test(low)) return isSel ? 'national_id' : 'nid_number';
    if (/passport/.test(low)) return isSel ? 'passport_id' : 'passport_number';
    return null;
  }

  function wanted(key) {
    if (key === 'confirm_mobile') return val('mobile');
    var m = /^(graduation|masters)_/.exec(key);
    if (m && !isTrue(m[1] + '_applicable')) return '';
    if (/^experience_\d+_/.test(key)) {
      if (!isTrue('experience_applicable')) return '';
      var idx = parseInt(key.split('_')[1], 10);
      if (idx >= parseInt(DATA.experience_count || '1', 10)) return '';
      if (/_to$/.test(key) && DATA['experience_' + idx + '_current'] === 'true') return '';
    }
    if (key.slice(-6) === '_other') return val(key) || OTHER[key.slice(0, -6)] || '';
    return val(key);
  }

  function isEmptyCtl(el) {
    var type = (el.type || '').toLowerCase();
    if (type === 'checkbox') return !el.checked;
    if (el.tagName === 'SELECT') return selectIsEmpty(el);
    return !el.value;
  }

  // ---------- one full pass over the form ----------
  async function pass(overwrite) {
    var headings = collectHeadings();
    var st = { exp: -1, dates: 0, res: {} };
    var list = controls();
    for (var i = 0; i < list.length; i++) {
      var el = list[i];
      var type = (el.type || '').toLowerCase();
      var lb = type === 'checkbox' ? checkboxLabel(el) : labelOf(el);
      var meta = (el.name || '') + ' ' + (el.id || '');
      var sec = sectionOf(el, headings, meta);
      var key = resolveKey(el, sec, lb, st, meta);
      if (!key) continue;
      var want = wanted(key);
      if (!want) continue;
      var isDateKey = type === 'date' || /^dob$|_(from|to)$/.test(key);
      if (el.disabled || (el.readOnly && !isDateKey) || !isShown(el)) continue;

      if (type === 'checkbox') {
        if (want === 'true' && !el.checked) { el.click(); filled++; await sleep(150); }
        continue;
      }
      if (!overwrite && !isEmptyCtl(el)) continue;
      if (!overwrite && el.__jvMiss) continue; // already known not to match - don't retry on later passes

      if (el.tagName === 'SELECT') {
        var r = await fillSelect(el, key, want, overwrite);
        if (r === 'ok') {
          filled++;
          await sleep(120);
          // GPA / CGPA inputs often appear only after the result type is chosen
          if (/_result$/.test(key)) await sleep(250);
        } else if (r === 'miss') missed.push(lb || key);
      } else if (isDateKey) {
        if (setDate(el, want)) filled++; else missed.push(lb || key);
      } else {
        var v = want;
        if (el.maxLength > 0 && v.length > el.maxLength) v = v.slice(0, el.maxLength);
        setText(el, v);
        filled++;
      }
    }
  }

  // ---------- photo / signature upload fields ----------
  function b64File(b64, name) {
    var bin = atob(b64), n = bin.length, arr = new Uint8Array(n);
    for (var i = 0; i < n; i++) arr[i] = bin.charCodeAt(i);
    return new File([arr], name, { type: 'image/jpeg' });
  }

  function fileKind(el) {
    var meta = (el.name || '') + ' ' + (el.id || '');
    var near = '';
    var box = el.closest('.form-group,.form-row,.row,tr,td,li,fieldset');
    if (box) { var bt = txt(box.textContent); if (bt.length < 200) near = bt; }
    var t = labelOf(el) + ' ' + meta + ' ' + near;
    if (/300\s*[x\u00d7*]\s*80\b/i.test(t) || /signature|sign\b|sig\b|\u09b8\u09cd\u09ac\u09be\u0995\u09cd\u09b7\u09b0|\u09b8\u09be\u0995\u09cd\u09b7\u09b0/i.test(t)) return 'signature';
    if (/300\s*[x\u00d7*]\s*300\b/i.test(t) || /photo|picture|image|pic\b|\u099b\u09ac\u09bf/i.test(t)) return 'photo';
    return null;
  }

  async function fillFiles(overwrite) {
    if (!DATA.photo_image && !DATA.signature_image) return;
    if (typeof DataTransfer === 'undefined' || typeof File === 'undefined') return;
    var inputs = [].slice.call(document.querySelectorAll('input[type=file]')).filter(function (el) {
      return !el.disabled && !el.closest('#__jv_banner');
    });
    for (var i = 0; i < inputs.length; i++) {
      var el = inputs[i];
      var kind = fileKind(el);
      if (!kind && inputs.length === 2) kind = i === 0 ? 'photo' : 'signature';
      if (!kind) continue;
      var data = kind === 'signature' ? DATA.signature_image : DATA.photo_image;
      if (!data) continue;
      if (!overwrite && el.files && el.files.length) continue;
      try {
        var dt = new DataTransfer();
        dt.items.add(b64File(data, kind === 'signature' ? 'signature.jpg' : 'photo.jpg'));
        el.files = dt.files;
        fire(el, ['input', 'change']);
        filled++;
        await sleep(300);
      } catch (e) { missed.push(kind === 'signature' ? 'Signature' : 'Photo'); }
    }
  }

  // ---------- "If Applicable" toggles and extra experience blocks ----------
  async function openApplicableSections() {
    var headings = collectHeadings();
    var boxes = [].slice.call(document.querySelectorAll('input[type=checkbox]')).filter(function (c) {
      return /if applicable/i.test(checkboxLabel(c));
    });
    for (var i = 0; i < boxes.length; i++) {
      var box = boxes[i], target = sectionOf(box, headings, '');
      if ((target === 'graduation' || target === 'masters' || target === 'experience') && isTrue(target + '_applicable') && !box.checked) {
        box.click();
        await sleep(300);
      }
    }
  }

  function experienceSelects() {
    var headings = collectHeadings(), st = { exp: -1, dates: 0 };
    return controls().filter(function (el) {
      return el.tagName === 'SELECT' && /employed on/i.test(labelOf(el)) &&
        sectionOf(el, headings, (el.name || '') + ' ' + (el.id || '')) === 'experience';
    });
  }

  async function ensureExperienceBlocks() {
    if (!isTrue('experience_applicable')) return;
    var need = Math.min(parseInt(DATA.experience_count || '1', 10) || 1, 10);
    for (var guard = 0; guard < 12 && experienceSelects().length < need; guard++) {
      var btn = [].slice.call(document.querySelectorAll('a,button,span,div,i,input[type=button]')).filter(function (b) {
        return /add more/i.test(txt(b.textContent || b.value)) && txt(b.textContent || b.value).length < 20;
      }).pop();
      if (!btn) break;
      btn.click();
      await sleep(400);
    }
  }

  function banner(msg, ok) {
    var old = document.getElementById('__jv_banner');
    if (old) old.remove();
    var d = document.createElement('div');
    d.id = '__jv_banner';
    d.style.cssText = 'position:fixed;left:10px;right:10px;bottom:14px;z-index:2147483647;padding:12px 14px;' +
      'border-radius:12px;font:13px/1.45 sans-serif;color:#fff;box-shadow:0 4px 18px rgba(0,0,0,.3);' +
      'background:' + (ok ? '#0F7A4A' : '#B45309');
    d.textContent = msg;
    d.onclick = function () { d.remove(); };
    document.body.appendChild(d);
    setTimeout(function () { if (d.parentNode) d.remove(); }, 9000);
  }

  (async function main() {
    try {
      if (DATA.__images_only) {
        // Teletalk preview page: only the Photo / Signature upload boxes are filled.
        var fileInput = await waitFor(function () { return document.querySelector('input[type=file]'); }, 10000, 300);
        if (!fileInput) return;
        await fillFiles(OVERWRITE);
        await sleep(800);
        await fillFiles(false);
        if (filled > 0) banner('Job Vault: ছবি ও সিগনেচার অটো-আপলোড হয়েছে। Preview মিলিয়ে দেখুন; Declaration ও Submit নিজে করুন।', true);
        else if (OVERWRITE) banner('Job Vault: ছবি/সিগনেচার দেওয়া যায়নি। Autofill Profile-এ ছবি আছে কিনা দেখুন।', false);
        return;
      }
      var ready = await waitFor(function () {
        return document.querySelectorAll('input,select,textarea').length >= 8 && collectHeadings().length > 0;
      }, 10000, 300);
      if (!ready) { if (OVERWRITE) banner('Job Vault: এই পেইজে আবেদন ফর্ম পাওয়া যায়নি।', false); return; }

      await openApplicableSections();
      await ensureExperienceBlocks();
      await pass(OVERWRITE);
      await fillFiles(OVERWRITE);
      await sleep(600);
      await pass(false); // pick up fields that appeared after a selection (NID number, GPA, upazila...)
      await sleep(1200);
      await pass(false); // slower AJAX-loaded fields
      await fillFiles(false);

      if (filled > 0) {
        var msg = 'Job Vault: ' + filled + 'টি ঘর অটো-ফিল হয়েছে। সব তথ্য মিলিয়ে দেখুন; Verification Code, Declaration ও Submit নিজে করুন।';
        var uniq = missed.filter(function (m, i) { return missed.indexOf(m) === i; });
        if (uniq.length) msg += ' মেলেনি: ' + uniq.slice(0, 6).join(', ');
        banner(msg, true);
      } else if (OVERWRITE) {
        banner('Job Vault: পূরণ করার মতো কোনো ঘর পাওয়া যায়নি। Autofill Profile সম্পূর্ণ আছে কিনা দেখুন।', false);
      }
    } catch (e) {
      if (OVERWRITE) banner('Job Vault: অটো-ফিলে সমস্যা হয়েছে।', false);
    } finally {
      window.__jvRunning = false;
    }
  })();
})
