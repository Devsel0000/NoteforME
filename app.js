import * as pdfjsLib from 'https://cdn.jsdelivr.net/npm/pdfjs-dist@4.10.38/legacy/build/pdf.min.mjs';
pdfjsLib.GlobalWorkerOptions.workerSrc = 'https://cdn.jsdelivr.net/npm/pdfjs-dist@4.10.38/legacy/build/pdf.worker.min.mjs';

const $ = s => document.querySelector(s);
const uid = () => Date.now().toString(36) + Math.random().toString(36).slice(2, 8);
const A4 = { w: 595, h: 842 };

// ---------- storage (IndexedDB: folders / notes / pdfs) ----------
const db = await new Promise((res, rej) => {
  const r = indexedDB.open('noteforme', 1);
  r.onupgradeneeded = () => ['folders', 'notes', 'pdfs'].forEach(s => r.result.createObjectStore(s, { keyPath: 'id' }));
  r.onsuccess = () => res(r.result);
  r.onerror = () => rej(r.error);
});
const tx = (store, mode, fn) => new Promise((res, rej) => {
  const t = db.transaction(store, mode), req = fn(t.objectStore(store));
  t.oncomplete = () => res(req.result);
  t.onerror = () => rej(t.error);
});
const get = (s, id) => tx(s, 'readonly', o => o.get(id));
const all = s => tx(s, 'readonly', o => o.getAll());
const put = (s, v) => tx(s, 'readwrite', o => o.put(v));
const del = (s, id) => tx(s, 'readwrite', o => o.delete(id));
navigator.storage?.persist?.(); // 브라우저가 저장소를 임의로 비우지 않도록 요청

// ---------- pens ----------
const DEFAULT_PRESETS = [
  { name: '펜', c: '#111111', w: 2.5, o: 1, ps: 0.6, sm: 0.3, hl: false },
  { name: '형광펜', c: '#ffe600', w: 14, o: 0.4, ps: 0, sm: 0.5, hl: true },
  { name: '붓펜', c: '#1a3a8a', w: 6, o: 1, ps: 1, sm: 0.5, hl: false },
];
let presets;
try { presets = JSON.parse(localStorage.presets); } catch {}
if (!Array.isArray(presets) || !presets.length) presets = structuredClone(DEFAULT_PRESETS);
const savePresets = () => { try { localStorage.presets = JSON.stringify(presets); } catch {} };
let tool = 0; // preset index, or 'eraser'
let fingerDraw = false;

// stroke: { c color, w width, o opacity, ps pressure sensitivity, hl highlighter, p: [x, y, pressure, ...] in page units }
function drawStroke(ctx, s) {
  const p = s.p, n = p.length / 3;
  const wAt = i => s.w * (1 - s.ps + s.ps * p[i * 3 + 2] * 2);
  const mid = i => [(p[i * 3] + p[i * 3 + 3]) / 2, (p[i * 3 + 1] + p[i * 3 + 4]) / 2];
  ctx.globalAlpha = s.o;
  ctx.strokeStyle = ctx.fillStyle = s.c;
  ctx.lineCap = ctx.lineJoin = 'round';
  if (n === 1) {
    ctx.beginPath(); ctx.arc(p[0], p[1], wAt(0) / 2, 0, Math.PI * 2); ctx.fill();
  } else if (s.o < 1 || !s.ps) {
    // ponytail: translucent strokes use constant width (one path = no overlap blotches); per-segment width would need offscreen compositing
    ctx.lineWidth = s.w;
    ctx.beginPath(); ctx.moveTo(p[0], p[1]);
    for (let i = 1; i < n - 1; i++) ctx.quadraticCurveTo(p[i * 3], p[i * 3 + 1], ...mid(i));
    ctx.lineTo(p[(n - 1) * 3], p[(n - 1) * 3 + 1]);
    ctx.stroke();
  } else {
    let [x, y] = [p[0], p[1]];
    for (let i = 0; i < n - 1; i++) {
      const [ex, ey] = i === n - 2 ? [p[(n - 1) * 3], p[(n - 1) * 3 + 1]] : mid(i);
      ctx.lineWidth = wAt(i);
      ctx.beginPath(); ctx.moveTo(x, y);
      if (i === 0) ctx.lineTo(ex, ey); else ctx.quadraticCurveTo(p[i * 3], p[i * 3 + 1], ex, ey);
      ctx.stroke();
      [x, y] = [ex, ey];
    }
  }
  ctx.globalAlpha = 1;
}

// ---------- library ----------
let curFolder = null; // null = 모든 노트

async function renderLibrary() {
  const folders = await all('folders'), notes = await all('notes');
  $('#folders').innerHTML = '';
  const row = (label, id, actions) => {
    const d = document.createElement('div');
    d.className = curFolder === id ? 'on' : '';
    d.textContent = label;
    d.onclick = () => { curFolder = id; renderLibrary(); };
    if (actions) {
      const b = document.createElement('span');
      b.textContent = '⋯';
      b.onclick = e => { e.stopPropagation(); actions(); };
      d.append(b);
    }
    $('#folders').append(d);
  };
  row('모든 노트', null);
  for (const f of folders) row('📁 ' + f.name, f.id, () => folderMenu(f));
  const add = document.createElement('button');
  add.textContent = '+ 폴더';
  add.onclick = async () => {
    const name = prompt('폴더 이름');
    if (name) { await put('folders', { id: uid(), name }); renderLibrary(); }
  };
  $('#folders').append(add);

  $('#notes').innerHTML = '';
  for (const n of notes.filter(n => !curFolder || n.folderId === curFolder).sort((a, b) => b.updated - a.updated)) {
    const card = document.createElement('div');
    card.className = 'card';
    card.innerHTML = `<b></b><small>${n.pages.length}쪽 · ${new Date(n.updated).toLocaleString()}</small>`;
    card.querySelector('b').textContent = n.title;
    card.querySelector('b').onclick = () => openNote(n.id);
    const sel = document.createElement('select');
    sel.innerHTML = '<option value="">(폴더 없음)</option>' + folders.map(f => `<option value="${f.id}">📁 </option>`).join('');
    folders.forEach((f, i) => sel.options[i + 1].text += f.name);
    sel.value = n.folderId || '';
    sel.onchange = async () => { n.folderId = sel.value || null; await put('notes', n); renderLibrary(); };
    const ren = document.createElement('button');
    ren.textContent = '이름 변경';
    ren.onclick = async () => {
      const t = prompt('노트 이름', n.title);
      if (t) { n.title = t; await put('notes', n); renderLibrary(); }
    };
    const rm = document.createElement('button');
    rm.textContent = '삭제';
    rm.onclick = async () => {
      if (!confirm(`"${n.title}" 노트를 삭제할까요?`)) return;
      for (const id of new Set(n.pages.filter(p => p.pdf).map(p => p.pdf.id))) await del('pdfs', id);
      await del('notes', n.id);
      renderLibrary();
    };
    card.append(sel, ren, rm);
    $('#notes').append(card);
  }
}

async function folderMenu(f) {
  const name = prompt('폴더 이름 변경 (비우면 폴더 삭제 — 안의 노트는 "폴더 없음"으로 이동)', f.name);
  if (name === null) return;
  if (name) { f.name = name; await put('folders', f); }
  else {
    for (const n of await all('notes')) if (n.folderId === f.id) { n.folderId = null; await put('notes', n); }
    await del('folders', f.id);
    if (curFolder === f.id) curFolder = null;
  }
  renderLibrary();
}

$('#newNote').onclick = async () => {
  const n = { id: uid(), title: '새 노트', folderId: curFolder, updated: Date.now(), pages: [{ ...A4, strokes: [] }] };
  await put('notes', n);
  openNote(n.id);
};
$('#importPdf').onclick = () => $('#pdfInput').click();
$('#pdfInput').onchange = async e => {
  for (const file of e.target.files) {
    const buf = await file.arrayBuffer(), id = uid();
    await put('pdfs', { id, data: buf }); // 원본 파일 그대로 보관 → 확대해도 벡터로 다시 렌더링
    const doc = await pdfjsLib.getDocument({ data: new Uint8Array(buf.slice(0)) }).promise;
    const pages = [];
    for (let i = 1; i <= doc.numPages; i++) {
      const vp = (await doc.getPage(i)).getViewport({ scale: 1 });
      pages.push({ w: vp.width, h: vp.height, pdf: { id, page: i }, strokes: [] });
    }
    docs.set(id, Promise.resolve(doc));
    await put('notes', { id: uid(), title: file.name.replace(/\.pdf$/i, ''), folderId: curFolder, updated: Date.now(), pages });
  }
  e.target.value = '';
  renderLibrary();
};

// ---------- editor ----------
const docs = new Map(); // pdf id -> Promise<PDFDocumentProxy>
const getDoc = id => {
  if (!docs.has(id)) docs.set(id, get('pdfs', id).then(r => pdfjsLib.getDocument({ data: new Uint8Array(r.data) }).promise));
  return docs.get(id);
};
let note, zoom = 1, history = [], saveTimer;
const pagesEl = $('#pages');
const save = () => {
  clearTimeout(saveTimer);
  saveTimer = setTimeout(() => { note.updated = Date.now(); put('notes', note); }, 400);
};

const observer = new IntersectionObserver(entries => {
  for (const { target: div, isIntersecting } of entries) {
    div._vis = isIntersecting;
    if (isIntersecting) renderPage(div);
    else { div._task?.cancel(); div.querySelectorAll('canvas').forEach(c => c.width = c.height = 0); } // 화면 밖 페이지는 메모리 해제
  }
}, { root: pagesEl, rootMargin: '100% 0px' });

function makePage(pg) {
  const div = document.createElement('div');
  div.className = 'page';
  div._pg = pg;
  div.innerHTML = '<canvas></canvas><canvas></canvas><canvas></canvas>'; // bg(pdf) / ink / live
  sizePage(div);
  observer.observe(div);
  return div;
}
const sizePage = div => { div.style.width = div._pg.w * zoom + 'px'; div.style.height = div._pg.h * zoom + 'px'; };
const scale = () => zoom * devicePixelRatio;

async function renderPage(div) {
  const k = scale(), pg = div._pg, [bg] = div.querySelectorAll('canvas');
  div.querySelectorAll('canvas').forEach(c => { c.width = Math.round(pg.w * k); c.height = Math.round(pg.h * k); });
  drawInk(div);
  if (!pg.pdf) return;
  div._task?.cancel();
  const page = await (await getDoc(pg.pdf.id)).getPage(pg.pdf.page);
  if (!div._vis || k !== scale()) return;
  div._task = page.render({ canvasContext: bg.getContext('2d'), viewport: page.getViewport({ scale: k }) });
  div._task.promise.catch(() => {}); // cancelled renders reject
}

function drawInk(div) {
  const ink = div.querySelectorAll('canvas')[1], ctx = ink.getContext('2d'), k = scale();
  ctx.setTransform(1, 0, 0, 1, 0, 0);
  ctx.clearRect(0, 0, ink.width, ink.height);
  ctx.setTransform(k, 0, 0, k, 0, 0);
  const strokes = div._pg.strokes;
  for (const s of strokes) if (s.hl) drawStroke(ctx, s); // 형광펜은 펜 아래에
  for (const s of strokes) if (!s.hl) drawStroke(ctx, s);
}

async function openNote(id) {
  note = await get('notes', id);
  history = [];
  $('#title').value = note.title;
  pagesEl.innerHTML = '';
  note.pages.forEach(pg => pagesEl.append(makePage(pg)));
  $('#lib').hidden = true;
  $('#editor').hidden = false;
  renderTools();
  setZoom(Math.min(1.5, (pagesEl.clientWidth - 24) / Math.max(...note.pages.map(p => p.w))));
}

// (fx, fy) = 화면에서 고정할 지점(핀치 중심). render=false면 크기만 바꾸고 다시 그리기는 나중에(핀치 중)
function setZoom(z, render = true, fx = pagesEl.clientWidth / 2, fy = pagesEl.clientHeight / 2) {
  const { scrollLeft: sl, scrollTop: st } = pagesEl, f = Math.min(4, Math.max(0.3, z)) / zoom;
  zoom *= f;
  $('#zoomLabel').textContent = Math.round(zoom * 100) + '%';
  for (const div of pagesEl.children) { sizePage(div); if (render && div._vis) renderPage(div); }
  pagesEl.scrollLeft = (sl + fx) * f - fx;
  pagesEl.scrollTop = (st + fy) * f - fy;
}

$('#back').onclick = async () => {
  clearTimeout(saveTimer);
  note.updated = Date.now();
  await put('notes', note);
  observer.disconnect();
  pagesEl.innerHTML = '';
  $('#editor').hidden = true;
  $('#lib').hidden = false;
  renderLibrary();
};
$('#title').onchange = () => { note.title = $('#title').value || '제목 없음'; save(); };
$('#zoomIn').onclick = () => setZoom(zoom * 1.25);
$('#zoomOut').onclick = () => setZoom(zoom / 1.25);
$('#addPage').onclick = () => {
  const last = note.pages.at(-1), pg = { w: last.w, h: last.h, strokes: [] };
  note.pages.push(pg);
  pagesEl.append(makePage(pg));
  save();
};
$('#fingerDraw').onclick = () => { fingerDraw = !fingerDraw; $('#fingerDraw').classList.toggle('on', fingerDraw); };
$('#eraser').onclick = () => { tool = 'eraser'; renderTools(); };
$('#addPreset').onclick = () => {
  const base = presets[tool] || presets[0];
  presets.push({ ...base, name: '커스텀 ' + presets.length });
  tool = presets.length - 1;
  savePresets(); renderTools();
};

function undo() {
  const h = history.pop();
  if (!h) return;
  if (h.del) h.pg.strokes.push(...h.del);
  else if (h.pg.strokes.includes(h.add)) h.pg.strokes.splice(h.pg.strokes.indexOf(h.add), 1);
  const div = [...pagesEl.children].find(d => d._pg === h.pg);
  if (div?._vis) drawInk(div);
  save();
}
$('#undo').onclick = undo;
addEventListener('keydown', e => { if ((e.ctrlKey || e.metaKey) && e.key === 'z' && !$('#editor').hidden) undo(); });

function renderTools() {
  $('#tools').innerHTML = '';
  presets.forEach((p, i) => {
    const b = document.createElement('button');
    b.className = tool === i ? 'on' : '';
    b.innerHTML = `<span class="dot"></span>`;
    b.firstChild.style.background = p.c;
    b.append(p.name);
    b.onclick = () => { tool = i; renderTools(); };
    $('#tools').append(b);
  });
  $('#eraser').classList.toggle('on', tool === 'eraser');

  const ed = $('#presetEdit'), p = presets[tool];
  ed.hidden = !p;
  if (!p) return;
  ed.innerHTML = '';
  const field = (label, key, attrs) => {
    const l = document.createElement('label'), inp = document.createElement('input');
    Object.assign(inp, attrs);
    if (inp.type === 'checkbox') inp.checked = p[key]; else inp.value = p[key];
    inp.oninput = () => {
      p[key] = inp.type === 'checkbox' ? inp.checked : inp.type === 'range' ? +inp.value : inp.value;
      savePresets();
      if (key === 'c' || key === 'name') renderTools();
    };
    l.append(label, inp);
    ed.append(l);
  };
  field('이름', 'name', { type: 'text', size: 8 });
  field('색', 'c', { type: 'color' });
  field('굵기', 'w', { type: 'range', min: 0.5, max: 40, step: 0.5 });
  field('투명도', 'o', { type: 'range', min: 0.05, max: 1, step: 0.05 });
  field('필압', 'ps', { type: 'range', min: 0, max: 1, step: 0.05 });
  field('손떨림 보정', 'sm', { type: 'range', min: 0, max: 0.9, step: 0.05 });
  field('형광펜(글씨 아래)', 'hl', { type: 'checkbox' });
  if (presets.length > 1) {
    const rm = document.createElement('button');
    rm.textContent = '이 펜 삭제';
    rm.onclick = () => { presets.splice(tool, 1); tool = 0; savePresets(); renderTools(); };
    ed.append(rm);
  }
}

// ---------- input ----------
let cur = null, erasing = null, pinch = null;
const touches = new Map(); // 손가락 pointerId -> {x, y}
const pinchState = () => {
  const [a, b] = [...touches.values()], r = pagesEl.getBoundingClientRect();
  return { d: Math.hypot(a.x - b.x, a.y - b.y), x: (a.x + b.x) / 2 - r.left, y: (a.y + b.y) / 2 - r.top };
};
// 브라우저 자체 확대는 캔버스를 늘려서 흐려지고 좌표도 어긋남 → 막고 직접 확대
document.addEventListener('gesturestart', e => e.preventDefault());

function pt(ev, div) {
  const r = div.getBoundingClientRect();
  return [(ev.clientX - r.left) / zoom, (ev.clientY - r.top) / zoom, ev.pointerType === 'pen' ? ev.pressure || 0.5 : 0.5];
}

pagesEl.addEventListener('pointerdown', e => {
  if (e.pointerType === 'touch' && !fingerDraw) {
    if (cur || erasing) return; // 펜 사용 중 손바닥 무시
    touches.set(e.pointerId, { x: e.clientX, y: e.clientY });
    if (touches.size === 2) pinch = { ...pinchState(), z: zoom };
    return;
  }
  const div = e.target.closest('.page');
  if (!div || cur || erasing) return;
  e.preventDefault();
  e.target.setPointerCapture(e.pointerId);
  if (tool === 'eraser') { erasing = { div, id: e.pointerId, removed: [] }; eraseAt(e); return; }
  const { c, w, o, ps, hl, sm } = presets[tool];
  cur = { div, id: e.pointerId, sm, s: { c, w, o, ps, hl, p: [] } };
  addPt(e);
  drawLive();
});

pagesEl.addEventListener('pointermove', e => {
  const t = touches.get(e.pointerId);
  if (t) {
    // ponytail: manual finger scroll without momentum; native scroll would also scroll on pen strokes (iPad)
    if (!pinch) pagesEl.scrollBy(t.x - e.clientX, t.y - e.clientY);
    t.x = e.clientX; t.y = e.clientY;
    if (pinch) {
      const p = pinchState();
      pagesEl.scrollBy(pinch.x - p.x, pinch.y - p.y); // 두 손가락 이동 = 스크롤
      setZoom(pinch.z * p.d / pinch.d, false, p.x, p.y);
      pinch.x = p.x; pinch.y = p.y; pinch.z = zoom; pinch.d = p.d;
    }
  } else if (cur?.id === e.pointerId) {
    for (const ev of e.getCoalescedEvents?.() || [e]) addPt(ev);
    drawLive();
  } else if (erasing?.id === e.pointerId) eraseAt(e);
});

const end = e => {
  if (touches.delete(e.pointerId) && pinch && touches.size < 2) {
    pinch = null;
    setZoom(zoom); // 손 뗀 뒤 새 배율로 선명하게 다시 렌더링
  }
  if (cur?.id === e.pointerId) {
    cur.sm = 0;
    if (e.type === 'pointerup') addPt(e); // 보정으로 뒤처진 끝점을 실제 펜 위치까지
    const { div, s } = cur, pg = div._pg;
    cur = null;
    pg.strokes.push(s);
    history.push({ pg, add: s });
    drawInk(div);
    clearLive(div);
    save();
  }
  if (erasing?.id === e.pointerId) {
    if (erasing.removed.length) history.push({ pg: erasing.div._pg, del: erasing.removed });
    erasing = null;
  }
};
pagesEl.addEventListener('pointerup', end);
pagesEl.addEventListener('pointercancel', end);

function addPt(ev) {
  let [x, y, pr] = pt(ev, cur.div);
  const p = cur.s.p, n = p.length;
  if (n) {
    x = p[n - 3] + (x - p[n - 3]) * (1 - cur.sm);
    y = p[n - 2] + (y - p[n - 2]) * (1 - cur.sm);
    if (Math.hypot(x - p[n - 3], y - p[n - 2]) < 0.3) return;
  }
  p.push(+x.toFixed(2), +y.toFixed(2), +pr.toFixed(2));
}

const clearLive = div => { const c = div.querySelectorAll('canvas')[2]; c.getContext('2d').clearRect(0, 0, c.width, c.height); };
function drawLive() {
  const ctx = cur.div.querySelectorAll('canvas')[2].getContext('2d'), k = scale();
  clearLive(cur.div);
  ctx.setTransform(k, 0, 0, k, 0, 0);
  drawStroke(ctx, cur.s);
  ctx.setTransform(1, 0, 0, 1, 0, 0);
}

function eraseAt(e) {
  const pg = erasing.div._pg, [x, y] = pt(e, erasing.div), r = 8 / zoom;
  const hit = s => { for (let i = 0; i < s.p.length; i += 3) if (Math.hypot(s.p[i] - x, s.p[i + 1] - y) < r + s.w / 2) return true; };
  const gone = pg.strokes.filter(hit);
  if (!gone.length) return;
  pg.strokes = pg.strokes.filter(s => !gone.includes(s));
  erasing.removed.push(...gone);
  drawInk(erasing.div);
  save();
}

renderLibrary();
