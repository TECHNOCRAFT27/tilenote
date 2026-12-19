/* TileNote Desktop — offline note editor + file-exchange companion.
 * Plain JavaScript, no build step. The data model matches core/document Models.kt:
 * schemaVersion 1 library JSON, signed 32-bit ARGB colours, page units 1240 × 1754.
 */
(() => {
  "use strict";

  // ------------------------------------------------------------------ constants
  const PAGE_W = 1240;
  const PAGE_H = 1754;
  const LIBRARY_SCHEMA = 1;
  const LS_LIBRARY = "tilenote.desktop.library.v1";
  const LS_BRIDGE = "tilenote.desktop.bridge.v1";
  const LS_DEVICE = "tilenote.desktop.device.v1";
  const LS_IMPORTED = "tilenote.desktop.imported.v1";
  const LS_CORRUPT = "tilenote.desktop.corrupt-library.v1";
  const LS_THEME = "tilenote.desktop.theme.v1";
  const LS_HELP = "tilenote.desktop.help-seen.v1";
  const SWATCHES = ["#221f19", "#6b4bff", "#d4483b", "#1b9a62", "#d97706"];
  const INK_ARGB = [
    { argb: -14606567, hex: "#221f19" },
    { argb: -9753857, hex: "#6b4bff" },
    { argb: -2870215, hex: "#d4483b" },
    { argb: -14958110, hex: "#1b9a62" },
    { argb: -2525434, hex: "#d97706" },
  ];
  const TOOL_COLORS = {
    pen: "#221f19",
    highlighter: "#ffc83d",
  };
  const TOOL_WIDTHS = {
    pen: [3.2, 5.6, 9.5],
    highlighter: [10, 16, 24, 32],
    eraser: [32, 52],
  };

  // ------------------------------------------------------------------ DOM
  const $ = (id) => document.getElementById(id);
  const canvas = $("pageCanvas");
  const ctx = canvas.getContext("2d");
  const desk = $("desk");
  const pageFrame = $("pageFrame");
  const treeEl = $("libraryTree");
  const fileListEl = $("fileList");
  const toastEl = $("toast");

  // ------------------------------------------------------------------ state
  const state = {
    library: null,
    notebookId: null,
    pageId: null,
    openNotebooks: new Set(),
    tool: null,
    penColor: "#221f19",
    highlighterColor: "#ffc83d",
    width: 5.6,
    sizeByTool: { pen: 5.6, highlighter: 24, eraser: 32 },
    colorByTool: { pen: "#221f19", highlighter: "#ffc83d" },
    undo: [],
    redo: [],
    liveStroke: null,
    erasing: false,
    eraserDirty: false,
    drawing: false,
    bridgeUrl: "",
    connected: false,
    deviceId: localStorage.getItem(LS_DEVICE) || "",
    files: [],
    fileFilter: "",
    toastTimer: null,
    saveTimer: null,
    canvasSize: { w: 0, h: 0 },
    hadLocalLibrary: false,
  };

  const imageCache = new Map(); // url -> { status: "loading"|"ready"|"error", bitmap }
  const toast = (msg, isError = false) => {
    toastEl.textContent = msg;
    toastEl.classList.toggle("err", isError);
    toastEl.classList.add("show");
    clearTimeout(state.toastTimer);
    state.toastTimer = setTimeout(() => toastEl.classList.remove("show"), 2800);
  };

  // ------------------------------------------------------------------ colours
  function parseArgb(value, fallback = "#ffffff") {
    if (value === null || value === undefined) return fallback;
    const n = Number(value);
    if (!Number.isFinite(n)) return fallback;
    const u = n >>> 0;
    return {
      css: "#" + (u & 0xffffff).toString(16).padStart(6, "0"),
      alpha: ((u >>> 24) & 0xff) / 255,
    };
  }
  function cssOf(argb, fallback = "#221f19") {
    const parsed = parseArgb(argb, fallback);
    return typeof parsed === "string" ? parsed : parsed.css;
  }
  function alphaOf(argb, fallback = 1) {
    const parsed = parseArgb(argb);
    return typeof parsed === "string" ? fallback : parsed.alpha;
  }
  function hexToRgba(hex, alpha = 1) {
    const n = parseInt(hex.replace("#", ""), 16);
    return `rgba(${(n >> 16) & 255},${(n >> 8) & 255},${n & 255},${alpha})`;
  }
  function argbFromHex(hex, alpha = 1) {
    const n = parseInt(hex.replace("#", ""), 16);
    const a = Math.round(Math.max(0, Math.min(1, alpha)) * 255);
    return ((a << 24) | n) | 0;
  }
  function relativeLuminance(hex) {
    const n = parseInt(hex.replace("#", ""), 16);
    return (0.2126 * ((n >> 16) & 255) + 0.7152 * ((n >> 8) & 255) + 0.0722 * (n & 255)) / 255;
  }
  function mixHex(from, to, fraction) {
    const a = parseInt(from.replace("#", ""), 16);
    const b = parseInt(to.replace("#", ""), 16);
    const f = Math.max(0, Math.min(1, fraction));
    const ch = (shift) => Math.round(((a >> shift) & 255) + (((b >> shift) & 255) - ((a >> shift) & 255)) * f);
    return "#" + [ch(16), ch(8), ch(0)].map((v) => v.toString(16).padStart(2, "0")).join("");
  }

  // ------------------------------------------------------------------ helpers
  const uid = (prefix) => `${prefix}-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 8)}`;
  const clamp = (v, lo, hi) => Math.max(lo, Math.min(hi, v));
  const now = () => Date.now();
  const esc = (s) => String(s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  const fmtBytes = (n) => {
    if (n < 1024) return `${n} B`;
    if (n < 1024 * 1024) return `${(n / 1024).toFixed(1)} KB`;
    return `${(n / 1024 / 1024).toFixed(1)} MB`;
  };
  const fmtAgo = (ts) => {
    const s = Math.max(0, Math.round((Date.now() - ts) / 1000));
    if (s < 60) return "just now";
    if (s < 3600) return `${Math.floor(s / 60)}m ago`;
    if (s < 86400) return `${Math.floor(s / 3600)}h ago`;
    return `${Math.floor(s / 86400)}d ago`;
  };
  const baseName = (p) => String(p || "").split(/[\\/]/).pop();

  // ------------------------------------------------------------------ library model
  function emptyLibrary() {
    const stamp = now();
    return {
      schemaVersion: LIBRARY_SCHEMA,
      notebooks: [],
      lastNotebookId: null,
      lastPageId: null,
      settings: {
        paperStyle: "dots",
        savedColors: [],
        ui: { foldersVisible: true, pagesVisible: true, toolbarFloating: false, toolbarX: 0.55, toolbarY: 0.82, toolbarGroups: ["tools", "size", "color", "history", "media", "export", "extras"] },
        theme: { mode: "light", preset: "light", accentArgb: -16747520, toolbarArgb: null, pageArgb: -1, saved: [] },
      },
    };
  }

  function makeNotebook(title, subject = "") {
    const stamp = now();
    const page = makePage("Page 1");
    return { id: uid("nb"), title: title || "Untitled notebook", subject, pages: [page], createdAt: stamp, updatedAt: stamp };
  }

  function makePage(title = "Untitled page") {
    const stamp = now();
    return { id: uid("pg"), title, strokes: [], elements: [], createdAt: stamp, updatedAt: stamp };
  }

  function starterLibrary() {
    const lib = emptyLibrary();
    const nb = makeNotebook("Welcome", "Desktop companion");
    const page = nb.pages[0];
    page.title = "Your desk, on the laptop";
    page.elements = [
      { id: uid("el"), kind: "text", x: 120, y: 130, width: 820, height: 170, label: "Welcome to TileNote Desktop", target: "", durationMs: 0, rotation: 0, cropLeft: 0, cropTop: 0, cropRight: 0, cropBottom: 0, layer: 0 },
      {
        id: uid("el"), kind: "text", x: 120, y: 330, width: 900, height: 230,
        label: "This is the same library format your tablet writes. Connect to the TileNote Bridge, pull the latest library, and your pages appear here. Draw with a mouse or pen; everything auto-saves in this browser.",
        target: "", durationMs: 0, rotation: 0, cropLeft: 0, cropTop: 0, cropRight: 0, cropBottom: 0, layer: 0,
      },
      { id: uid("el"), kind: "link", x: 120, y: 610, width: 520, height: 76, label: "Virtual office dashboard", target: "/", durationMs: 0, rotation: 0, cropLeft: 0, cropTop: 0, cropRight: 0, cropBottom: 0, layer: 0 },
    ];
    page.strokes = [
      { id: uid("st"), tool: "marker", colorArgb: argbFromHex("#ffc83d"), width: 36, points: [{ x: 150, y: 1010 }, { x: 540, y: 996 }, { x: 1030, y: 1014 }] },
    ];
    lib.notebooks.push(nb);
    lib.lastNotebookId = nb.id;
    lib.lastPageId = page.id;
    return lib;
  }

  function currentNotebook() {
    if (!state.library) return null;
    return state.library.notebooks.find((n) => n.id === state.notebookId) || state.library.notebooks[0] || null;
  }
  function currentPage() {
    const nb = currentNotebook();
    if (!nb) return null;
    return nb.pages.find((p) => p.id === state.pageId) || nb.pages[0] || null;
  }
  function settings() {
    if (!state.library.settings) state.library.settings = emptyLibrary().settings;
    if (!state.library.settings.theme) state.library.settings.theme = emptyLibrary().settings.theme;
    return state.library.settings;
  }

  function normalizeLibrary(raw) {
    if (!raw || typeof raw !== "object") throw new Error("Not a library file.");
    if (Number(raw.schemaVersion) !== LIBRARY_SCHEMA) {
      throw new Error(`Unsupported library schema ${raw.schemaVersion ?? "?"} — this build reads schema ${LIBRARY_SCHEMA}.`);
    }
    if (!Array.isArray(raw.notebooks)) throw new Error("Library has no notebooks list.");
    const base = emptyLibrary();
    raw.notebooks = raw.notebooks.map((nb) => ({
      ...nb,
      id: nb.id || uid("nb"),
      title: String(nb.title || "Untitled notebook"),
      subject: String(nb.subject || ""),
      createdAt: Number(nb.createdAt) || now(),
      updatedAt: Number(nb.updatedAt) || now(),
      pages: (Array.isArray(nb.pages) ? nb.pages : []).map((pg) => ({
        ...pg,
        id: pg.id || uid("pg"),
        title: String(pg.title || "Untitled page"),
        strokes: Array.isArray(pg.strokes) ? pg.strokes.filter((s) => s && Array.isArray(s.points)) : [],
        elements: Array.isArray(pg.elements) ? pg.elements.filter((e) => e && typeof e === "object") : [],
        createdAt: Number(pg.createdAt) || now(),
        updatedAt: Number(pg.updatedAt) || now(),
      })),
    }));
    raw.settings = { ...base.settings, ...(raw.settings || {}) };
    raw.settings.ui = { ...base.settings.ui, ...(raw.settings.ui || {}) };
    raw.settings.theme = { ...base.settings.theme, ...(raw.settings.theme || {}) };
    if (!Array.isArray(raw.settings.theme.saved)) raw.settings.theme.saved = [];
    if (!Array.isArray(raw.settings.savedColors)) raw.settings.savedColors = [];
    return raw;
  }

  function ensureSelection() {
    const lib = state.library;
    if (!lib) return;
    let nb = lib.notebooks.find((n) => n.id === state.notebookId);
    if (!nb) nb = lib.notebooks.find((n) => n.id === lib.lastNotebookId) || lib.notebooks[0] || null;
    state.notebookId = nb ? nb.id : null;
    if (nb) {
      let pg = nb.pages.find((p) => p.id === state.pageId);
      if (!pg) pg = nb.pages.find((p) => p.id === lib.lastPageId) || nb.pages[0] || null;
      state.pageId = pg ? pg.id : null;
      state.openNotebooks.add(nb.id);
    } else {
      state.pageId = null;
    }
  }

  function setLibrary(raw, { remember = true, toastMessage = "" } = {}) {
    state.library = normalizeLibrary(raw);
    ensureSelection();
    state.undo = [];
    state.redo = [];
    imageCache.clear();
    if (remember) {
      try {
        localStorage.setItem(LS_LIBRARY, JSON.stringify(state.library));
        state.hadLocalLibrary = true;
      } catch (_) {}
    }
    syncToolUi();
    layoutCanvas();
    renderLibrary();
    renderFiles();
    renderStatus();
    if (toastMessage) toast(toastMessage);
  }

  function touchPage(page) {
    page.updatedAt = now();
    const nb = currentNotebook();
    if (nb) nb.updatedAt = page.updatedAt;
    const lib = state.library;
    lib.lastNotebookId = state.notebookId;
    lib.lastPageId = page.id;
    scheduleSave();
  }

  // ------------------------------------------------------------------ persistence
  function scheduleSave() {
    setSavedState("Saving…", "dirty");
    clearTimeout(state.saveTimer);
    state.saveTimer = setTimeout(() => {
      try {
        localStorage.setItem(LS_LIBRARY, JSON.stringify(state.library));
        state.hadLocalLibrary = true;
        const t = new Date().toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
        setSavedState(`Saved locally · ${t}`, "saved");
      } catch (err) {
        setSavedState("Local save failed — export the JSON", "dirty");
        toast("Could not save to this browser. Download the .json to keep your pages.", true);
      }
      renderStatus();
    }, 320);
  }
  function setSavedState(text, cls) {
    const el = $("savedState");
    el.textContent = text;
    el.className = cls;
  }
  function saveNow() {
    clearTimeout(state.saveTimer);
    state.saveTimer = null;
    try {
      localStorage.setItem(LS_LIBRARY, JSON.stringify(state.library));
      state.hadLocalLibrary = true;
      const t = new Date().toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
      setSavedState(`Saved locally · ${t}`, "saved");
    } catch (_) {}
  }
  // Closing a tab, switching apps, or hiding the PWA can beat the 320 ms debounce.
  // Flush synchronously so the last stroke is never lost.
  function flushPendingSave() {
    if (!state.library) return;
    if (!state.saveTimer) return;
    clearTimeout(state.saveTimer);
    state.saveTimer = null;
    try {
      localStorage.setItem(LS_LIBRARY, JSON.stringify(state.library));
      state.hadLocalLibrary = true;
    } catch (_) {}
  }
  window.addEventListener("pagehide", flushPendingSave);
  window.addEventListener("beforeunload", flushPendingSave);
  document.addEventListener("visibilitychange", () => {
    if (document.visibilityState === "hidden") flushPendingSave();
  });

  // ------------------------------------------------------------------ rendering: library tree
  const NB_COLORS = ["#6b4bff", "#1b9a62", "#d4483b", "#d97706", "#0e7490", "#7c3aed", "#be185d"];
  function nbColor(id) {
    let h = 0;
    for (let i = 0; i < id.length; i++) h = (h * 31 + id.charCodeAt(i)) >>> 0;
    return NB_COLORS[h % NB_COLORS.length];
  }

  function renderLibrary() {
    if (!state.library) { treeEl.innerHTML = ""; return; }
    const lib = state.library;
    if (!lib.notebooks.length) {
      treeEl.innerHTML = `<div class="lib-empty"><strong>No notebooks yet</strong>Start a blank notebook here, import a <code>library.json</code>, or pull the latest one from the bridge on the right.</div>`;
      updateEmptyState();
      return;
    }
    treeEl.innerHTML = lib.notebooks.map((nb) => {
      const open = state.openNotebooks.has(nb.id) || nb.id === state.notebookId;
      const pages = nb.pages.map((pg) => `
        <button class="page-row${pg.id === state.pageId && nb.id === state.notebookId ? " active" : ""}" data-nb="${esc(nb.id)}" data-pg="${esc(pg.id)}" title="${esc(pg.title)}">
          <span class="pdot"></span>
          <span class="ptitle">${esc(pg.title || "Untitled page")}</span>
          <span class="pmeta">${pg.strokes.length}✎</span>
        </button>`).join("") || `<div class="lib-empty" style="padding:8px 10px">No pages yet.</div>`;
      return `<div class="nb${open ? " open" : ""}" data-nb="${esc(nb.id)}">
        <button class="nb-row${nb.id === state.notebookId ? " active" : ""}" data-nb="${esc(nb.id)}" title="${esc(nb.title)}" aria-expanded="${open}">
          <span class="nb-chip" style="background:${nbColor(nb.id)}">${esc((nb.title || "?").trim().slice(0, 1).toUpperCase())}</span>
          <span class="nb-info"><strong>${esc(nb.title)}</strong><span>${esc(nb.subject || `${nb.pages.length} page${nb.pages.length === 1 ? "" : "s"}`)}</span></span>
          <span class="count">${nb.pages.length}</span>
        </button>
        <div class="pages">${pages}</div>
      </div>`;
    }).join("");
    updateEmptyState();
  }

  function updateEmptyState() {
    const hasPage = !!currentPage();
    pageFrame.style.display = hasPage ? "" : "none";
    $("stageEmpty").hidden = hasPage;
    $("stageHint").style.display = hasPage ? "" : "none";
    $("addPageBtn").disabled = !currentNotebook();
    $("deletePageBtn").disabled = !hasPage;
    $("deleteNotebookBtn").disabled = !currentNotebook();
    $("clearImagesBtn").disabled = !(hasPage && currentPage().elements.some((e) => e.kind === "image"));
    $("undoBtn").disabled = state.undo.length === 0;
    $("redoBtn").disabled = state.redo.length === 0;
    $("exportPngBtn").disabled = !hasPage;
    $("pageTitle").disabled = !hasPage;
    if (!hasPage) { $("pageTitle").value = ""; $("docCrumb").textContent = ""; }
  }

  function renderStatus() {
    const nb = currentNotebook();
    const pg = currentPage();
    if (pg) {
      const words = pg.elements.filter((e) => e.kind === "text").reduce((n, e) => n + String(e.label || "").split(/\s+/).filter(Boolean).length, 0);
      $("statusPage").textContent = `Page · ${pg.strokes.length} strokes · ${pg.elements.length} elements${words ? ` · ${words} words` : ""}`;
      $("docCrumb").textContent = nb ? `/ ${nb.title}` : "";
    } else {
      $("statusPage").textContent = "No page open";
      $("docCrumb").textContent = "";
    }
    const nbs = state.library ? state.library.notebooks.length : 0;
    const pgs = state.library ? state.library.notebooks.reduce((n, b) => n + b.pages.length, 0) : 0;
    $("statusLib").textContent = `${nbs} notebook${nbs === 1 ? "" : "s"} · ${pgs} page${pgs === 1 ? "" : "s"}`;
  }

  // ------------------------------------------------------------------ rendering: canvas
  function layoutCanvas() {
    const page = currentPage();
    if (!page) { updateEmptyState(); return; }
    const availW = Math.max(280, desk.clientWidth - 56);
    const availH = Math.max(300, desk.clientHeight - 64);
    const cssW = Math.max(280, Math.min(availW, availH * (PAGE_W / PAGE_H), 880));
    const cssH = cssW * (PAGE_H / PAGE_W);
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    canvas.width = Math.round(cssW * dpr);
    canvas.height = Math.round(cssH * dpr);
    canvas.style.width = `${cssW}px`;
    canvas.style.height = `${cssH}px`;
    pageFrame.style.width = `${cssW}px`;
    pageFrame.style.height = `${cssH}px`;
    state.canvasSize = { w: canvas.width, h: canvas.height };
    updateEmptyState();
    render();
  }

  function render() {
    const page = currentPage();
    if (!page || !canvas.width) return;
    ctx.setTransform(1, 0, 0, 1, 0, 0);
    ctx.clearRect(0, 0, canvas.width, canvas.height);
    ctx.setTransform(canvas.width / PAGE_W, 0, 0, canvas.height / PAGE_H, 0, 0);
    paintPage(ctx, page, state.liveStroke);
  }

  function paintPage(c, page, liveStroke) {
    const s = settings();
    const theme = s.theme || {};
    const pageCss = parseArgb(theme.pageArgb, "#ffffff");
    const paperHex = typeof pageCss === "string" ? pageCss : pageCss.css;
    const light = relativeLuminance(paperHex) > 0.5;

    c.save();
    c.fillStyle = paperHex;
    c.fillRect(0, 0, PAGE_W, PAGE_H);
    drawGuides(c, s.paperStyle || "dots", paperHex, light);

    const under = page.elements.filter((e) => e.layer === 1);
    const over = page.elements.filter((e) => e.layer !== 1);
    under.forEach((e) => drawElement(c, e, light, paperHex));
    drawStrokes(c, page.strokes);
    if (liveStroke) drawStrokes(c, [liveStroke]);
    over.forEach((e) => drawElement(c, e, light, paperHex));
    c.restore();
  }

  function drawGuides(c, style, paperHex, light) {
    if (style === "dots") {
      const color = mixHex(paperHex, light ? "#000000" : "#ffffff", 0.16);
      c.fillStyle = color;
      const margin = 31, spacing = 31;
      const cols = Math.floor((PAGE_W - margin * 2) / spacing);
      const rows = Math.floor((PAGE_H - margin * 2) / spacing);
      const r = 1.9;
      for (let row = 0; row <= rows; row++) {
        for (let col = 0; col <= cols; col++) {
          const x = margin + col * spacing, y = margin + row * spacing;
          c.beginPath();
          c.arc(x, y, r, 0, Math.PI * 2);
          c.fill();
        }
      }
    } else if (style === "ruled") {
      const ruleColor = mixHex(paperHex, light ? "#000000" : "#ffffff", 0.13);
      const marginColor = mixHex(paperHex, "#e5bdb1", 0.55);
      c.lineWidth = 1.6;
      c.strokeStyle = ruleColor;
      for (let y = 96; y < PAGE_H - 40; y += 58) {
        c.beginPath(); c.moveTo(74, y); c.lineTo(PAGE_W - 74, y); c.stroke();
      }
      c.lineWidth = 1.4;
      c.strokeStyle = marginColor;
      c.beginPath(); c.moveTo(74, 48); c.lineTo(74, PAGE_H - 48); c.stroke();
    }
  }

  function drawStrokes(c, strokes) {
    c.save();
    c.lineCap = "round";
    c.lineJoin = "round";
    for (const stroke of strokes) {
      const pts = stroke.points || [];
      if (!pts.length) continue;
      const marker = stroke.tool === "marker";
      const pencil = stroke.tool === "pencil";
      const rgba = parseArgb(stroke.colorArgb, "#221f19");
      const hex = typeof rgba === "string" ? rgba : rgba.css;
      const alpha = (typeof rgba === "string" ? 1 : rgba.alpha) * (marker ? 78 / 255 : pencil ? 165 / 255 : 1);
      const width = Number(stroke.width) || 4;
      if (pts.length === 1) {
        c.fillStyle = hexToRgba(hex, alpha);
        c.beginPath();
        c.arc(pts[0].x, pts[0].y, width / 2, 0, Math.PI * 2);
        c.fill();
        continue;
      }
      c.strokeStyle = hexToRgba(hex, alpha);
      c.lineWidth = width;
      traceSmoothPath(c, pts);
      c.stroke();
      if (pencil) {
        c.save();
        c.translate(0.9, 1.1);
        c.strokeStyle = hexToRgba(hex, alpha * (90 / 165));
        c.lineWidth = width * 0.72;
        traceSmoothPath(c, pts);
        c.stroke();
        c.restore();
      }
    }
    c.restore();
  }

  function traceSmoothPath(c, pts) {
    c.beginPath();
    c.moveTo(pts[0].x, pts[0].y);
    if (pts.length === 2) {
      c.lineTo(pts[1].x, pts[1].y);
      return;
    }
    for (let i = 1; i < pts.length; i++) {
      const prev = pts[i - 1], cur = pts[i];
      const midX = (prev.x + cur.x) / 2, midY = (prev.y + cur.y) / 2;
      c.quadraticCurveTo(prev.x, prev.y, midX, midY);
    }
    const last = pts[pts.length - 1];
    c.lineTo(last.x, last.y);
  }

  function roundRectPath(c, x, y, w, h, r) {
    const rr = Math.min(r, w / 2, h / 2);
    c.beginPath();
    c.moveTo(x + rr, y);
    c.arcTo(x + w, y, x + w, y + h, rr);
    c.arcTo(x + w, y + h, x, y + h, rr);
    c.arcTo(x, y + h, x, y, rr);
    c.arcTo(x, y, x + w, y, rr);
    c.closePath();
  }

  function drawElement(c, el, light, paperHex) {
    const kind = el.kind || "link";
    const x = Number(el.x) || 0, y = Number(el.y) || 0;
    const w = Math.max(20, Number(el.width) || 200), h = Math.max(20, Number(el.height) || 80);
    if (kind === "image") { drawImageElement(c, el, x, y, w, h, light); return; }
    const ink = light ? "#221f19" : "#eef0f7";
    if (kind === "text") {
      c.save();
      roundRectPath(c, x, y, w, h, 20);
      c.fillStyle = light ? "rgba(255,253,248,.78)" : "rgba(255,255,255,.07)";
      c.fill();
      c.strokeStyle = light ? "rgba(34,31,25,.12)" : "rgba(255,255,255,.15)";
      c.lineWidth = 2;
      c.stroke();
      c.fillStyle = ink;
      drawWrappedText(c, String(el.label || ""), x + 26, y + 26, w - 52, h - 44, 34, 46, "600", 5);
      c.restore();
      return;
    }
    // link and audio chips
    const glyph = kind === "audio" ? "▶" : kind === "link" ? "↗" : "▤";
    const rgb = parseArgb(el.label ? argbFromHex("#6b4bff") : null, "#6b4bff");
    const accent = light ? "#6b4bff" : "#b9a6ff";
    c.save();
    roundRectPath(c, x, y, w, h, 20);
    c.fillStyle = light ? "rgba(107,75,255,.09)" : "rgba(167,139,250,.13)";
    c.fill();
    c.strokeStyle = light ? "rgba(107,75,255,.28)" : "rgba(167,139,250,.32)";
    c.lineWidth = 2;
    c.stroke();
    // glyph circle
    const cy = y + h / 2, cx = x + 40;
    c.fillStyle = accent;
    c.font = `700 ${Math.min(30, h * 0.42)}px Inter, system-ui, sans-serif`;
    c.textAlign = "center";
    c.textBaseline = "middle";
    c.fillText(glyph, cx, cy + 1);
    c.textAlign = "left";
    let label = String(el.label || el.target || (kind === "audio" ? "Audio clip" : "Link"));
    if (kind === "audio" && Number(el.durationMs) > 0) {
      const secs = Math.round(Number(el.durationMs) / 1000);
      label += `  ·  ${String(Math.floor(secs / 60))}:${String(secs % 60).padStart(2, "0")}`;
    }
    const fontSize = Math.min(30, Math.max(18, h * 0.36));
    c.fillStyle = ink;
    c.font = `600 ${fontSize}px Inter, system-ui, sans-serif`;
    c.textBaseline = "middle";
    const maxW = w - 94;
    c.fillText(fitText(c, label, maxW), x + 66, cy + 1);
    c.restore();
  }

  function fitText(c, text, maxWidth) {
    if (c.measureText(text).width <= maxWidth) return text;
    let t = text;
    while (t.length > 1 && c.measureText(t + "…").width > maxWidth) t = t.slice(0, -1);
    return t + "…";
  }

  function drawWrappedText(c, text, x, y, maxW, maxH, fontSize, lineHeight, weight, maxLines) {
    if (!text) return;
    c.textBaseline = "top";
    let size = fontSize;
    for (let attempt = 0; attempt < 4; attempt++) {
      c.font = `${weight} ${size}px Inter, system-ui, "Segoe UI", sans-serif`;
      const lines = wrapLines(c, text, maxW);
      const shown = lines.slice(0, Math.max(1, Math.floor(maxH / (size * 1.18)) || maxLines));
      if (lines.length <= shown.length || attempt === 3) {
        let last = "";
        for (let i = 0; i < shown.length; i++) {
          let line = shown[i];
          if (i === shown.length - 1 && lines.length > shown.length) line = fitText(c, line + " …", maxW);
          else if (lines.length > shown.length && i === shown.length - 1) line = fitText(c, line + "…", maxW);
          c.fillText(line, x, y + i * (size * 1.2));
          last = line;
        }
        return;
      }
      size -= 3;
    }
  }
  function wrapLines(c, text, maxW) {
    const words = String(text).split(/\s+/);
    const lines = [];
    let line = "";
    for (const word of words) {
      const test = line ? line + " " + word : word;
      if (c.measureText(test).width <= maxW || !line) line = test;
      else { lines.push(line); line = word; }
    }
    if (line) lines.push(line);
    return lines;
  }

  // ------------------------------------------------------------------ images from the bridge
  function mediaUrl(target) {
    if (!target) return null;
    const raw = String(target).trim();
    if (!raw) return null;
    if (/^(data:|blob:|https?:)/i.test(raw)) return raw;
    // Bridge file references (absolute /api/files/<id>, or a bare id) win over name lookup.
    const apiMatch = raw.match(/\/api\/files\/([A-Za-z0-9_-]+)/);
    if (apiMatch) {
      const byId = state.files.find((f) => f.id === apiMatch[1]);
      if (byId) return bridgeBase() + byId.url;
      return bridgeBase() + raw.slice(raw.indexOf("/api/files/"));
    }
    const byId = state.files.find((f) => f.id === raw);
    if (byId) return bridgeBase() + byId.url;
    const base = baseName(raw).toLowerCase();
    const images = state.files.filter((f) => f.kind === "image");
    const file =
      images.find((f) => String(f.name || "").toLowerCase() === base) ||
      images.find((f) => baseName(f.name || "").toLowerCase() === base) ||
      images.find((f) => decodeURIComponent(String(f.name || "")).toLowerCase() === base);
    if (file) return bridgeBase() + file.url;
    return null;
  }

  function ensureImage(url) {
    let entry = imageCache.get(url);
    if (entry) return entry;
    entry = { status: "loading", bitmap: null };
    imageCache.set(url, entry);
    fetch(url)
      .then((res) => { if (!res.ok) throw new Error("HTTP " + res.status); return res.blob(); })
      .then((blob) => createImageBitmap(blob))
      .then((bitmap) => { entry.status = "ready"; entry.bitmap = bitmap; render(); })
      .catch(() => { entry.status = "error"; render(); });
    return entry;
  }

  function ensureImagesLoaded(page) {
    const pending = [];
    for (const el of page.elements) {
      if (el.kind !== "image") continue;
      const url = mediaUrl(el.target);
      if (!url) continue;
      const entry = ensureImage(url);
      if (entry.status === "loading") {
        pending.push(new Promise((resolve) => {
          const started = Date.now();
          const check = () => {
            if (entry.status !== "loading" || Date.now() - started > 5000) resolve();
            else setTimeout(check, 60);
          };
          check();
        }));
      }
    }
    return Promise.all(pending);
  }

  function drawImageElement(c, el, x, y, w, h, light) {
    const url = mediaUrl(el.target);
    const entry = url ? ensureImage(url) : null;
    c.save();
    c.translate(x + w / 2, y + h / 2);
    c.rotate(((Number(el.rotation) || 0) * Math.PI) / 180);
    c.translate(-w / 2, -h / 2);
    if (entry && entry.status === "ready" && entry.bitmap) {
      const img = entry.bitmap;
      const left = clamp(Number(el.cropLeft) || 0, 0, 0.94);
      const top = clamp(Number(el.cropTop) || 0, 0, 0.94);
      const right = clamp(Number(el.cropRight) || 0, 0, 0.94);
      const bottom = clamp(Number(el.cropBottom) || 0, 0, 0.94);
      const sx = left * img.width, sy = top * img.height;
      const sw = Math.max(1, img.width * (1 - left - right));
      const sh = Math.max(1, img.height * (1 - top - bottom));
      c.save();
      roundRectPath(c, 0, 0, w, h, 18);
      c.clip();
      try { c.drawImage(img, sx, sy, sw, sh, 0, 0, w, h); } catch (_) {}
      c.restore();
    } else {
      roundRectPath(c, 0, 0, w, h, 18);
      c.fillStyle = light ? "rgba(34,31,25,.05)" : "rgba(255,255,255,.07)";
      c.fill();
      c.strokeStyle = light ? "rgba(34,31,25,.16)" : "rgba(255,255,255,.18)";
      c.setLineDash([10, 10]);
      c.lineWidth = 3;
      c.stroke();
      c.setLineDash([]);
      c.fillStyle = light ? "rgba(34,31,25,.5)" : "rgba(255,255,255,.55)";
      c.font = "600 26px Inter, system-ui, sans-serif";
      c.textAlign = "center";
      c.textBaseline = "middle";
      const note = entry && entry.status === "error" ? "Image unavailable" : entry ? "Loading image…" : "Image not on bridge";
      c.fillText(note, w / 2, h / 2 - 12);
      c.font = "500 20px Inter, system-ui, sans-serif";
      c.fillText(fitText(c, baseName(el.target) || el.label || "media", w - 40), w / 2, h / 2 + 24);
    }
    c.restore();
  }

  // ------------------------------------------------------------------ pointer drawing
  function evtPoint(ev) {
    const rect = canvas.getBoundingClientRect();
    return {
      x: clamp(((ev.clientX - rect.left) / rect.width) * PAGE_W, 0, PAGE_W),
      y: clamp(((ev.clientY - rect.top) / rect.height) * PAGE_H, 0, PAGE_H),
    };
  }

  function strokeColorFor(tool) {
    return tool === "highlighter" ? state.colorByTool.highlighter : state.colorByTool.pen;
  }
  function currentTool() {
    return state.tool;
  }

  function recordHistory() {
    const page = currentPage();
    if (!page) return;
    state.undo.push({ pageId: page.id, strokes: JSON.parse(JSON.stringify(page.strokes)), elements: JSON.parse(JSON.stringify(page.elements)) });
    if (state.undo.length > 48) state.undo.shift();
    state.redo = [];
    updateEmptyState();
  }

  function undo() {
    const page = currentPage();
    if (!page || state.undo.length === 0) return;
    const prev = state.undo.pop();
    const target = findPage(prev.pageId) || page;
    state.redo.push({ pageId: target.id, strokes: JSON.parse(JSON.stringify(target.strokes)), elements: JSON.parse(JSON.stringify(target.elements)) });
    target.strokes = prev.strokes;
    target.elements = prev.elements;
    touchPage(target);
    render();
    updateEmptyState();
    renderLibrary();
  }
  function redo() {
    const page = currentPage();
    if (!page || state.redo.length === 0) return;
    const next = state.redo.pop();
    const target = findPage(next.pageId) || page;
    state.undo.push({ pageId: target.id, strokes: JSON.parse(JSON.stringify(target.strokes)), elements: JSON.parse(JSON.stringify(target.elements)) });
    target.strokes = next.strokes;
    target.elements = next.elements;
    touchPage(target);
    render();
    updateEmptyState();
    renderLibrary();
  }
  function findPage(pageId) {
    for (const nb of state.library.notebooks) {
      const pg = nb.pages.find((p) => p.id === pageId);
      if (pg) return pg;
    }
    return null;
  }

  function dist2ToSegment(px, py, ax, ay, bx, by) {
    const dx = bx - ax, dy = by - ay;
    const len2 = dx * dx + dy * dy;
    let t = len2 === 0 ? 0 : ((px - ax) * dx + (py - ay) * dy) / len2;
    t = clamp(t, 0, 1);
    const cx = ax + t * dx, cy = ay + t * dy;
    return (px - cx) ** 2 + (py - cy) ** 2;
  }
  function strokeHits(stroke, x, y, radius) {
    const reach = radius + (Number(stroke.width) || 4) / 2;
    const r2 = reach * reach;
    const pts = stroke.points;
    if (!pts.length) return false;
    if (pts.length === 1) return (pts[0].x - x) ** 2 + (pts[0].y - y) ** 2 <= r2;
    for (let i = 0; i < pts.length - 1; i++) {
      if (dist2ToSegment(x, y, pts[i].x, pts[i].y, pts[i + 1].x, pts[i + 1].y) <= r2) return true;
    }
    return false;
  }

  function eraseAt(x, y) {
    const page = currentPage();
    if (!page) return;
    const radius = state.sizeByTool.eraser;
    const before = page.strokes.length;
    const hits = page.strokes.filter((s) => strokeHits(s, x, y, radius)).map((s) => s.id);
    if (!hits.length) return;
    if (!state.erasing) {
      // Record once per eraser gesture, then remove strokes accumulated under the pointer.
      state.erasing = true;
      recordHistory();
    }
    page.strokes = page.strokes.filter((s) => !hits.includes(s.id));
    state.eraserDirty = true;
    render();
  }

  canvas.addEventListener("pointerdown", (ev) => {
    if (ev.button !== undefined && ev.button !== 0) return;
    const page = currentPage();
    if (!page) return;
    ev.preventDefault();
    canvas.setPointerCapture(ev.pointerId);
    const pt = evtPoint(ev);
    if (state.tool === "eraser") {
      state.drawing = true;
      state.erasing = false;
      state.eraserDirty = false;
      eraseAt(pt.x, pt.y);
      return;
    }
    state.drawing = true;
    state.erasing = false;
    state.liveStroke = {
      id: uid("st"),
      tool: state.tool === "highlighter" ? "marker" : "pen",
      colorArgb: state.tool === "highlighter" ? argbFromHex(strokeColorFor("highlighter")) : argbFromHex(strokeColorFor("pen")),
      width: state.sizeByTool[state.tool],
      points: [pt],
    };
    render();
  });

  canvas.addEventListener("pointermove", (ev) => {
    if (!state.drawing) return;
    const page = currentPage();
    if (!page) return;
    const pt = evtPoint(ev);
    if (state.tool === "eraser") { eraseAt(pt.x, pt.y); return; }
    const live = state.liveStroke;
    if (!live) return;
    const last = live.points[live.points.length - 1];
    if ((pt.x - last.x) ** 2 + (pt.y - last.y) ** 2 < 1.2) return;
    live.points.push(pt);
    render();
  });

  function endStroke(ev) {
    if (!state.drawing) return;
    state.drawing = false;
    try { if (ev && ev.pointerId !== undefined) canvas.releasePointerCapture(ev.pointerId); } catch (_) {}
    const page = currentPage();
    if (!page) return;
    if (state.tool === "eraser") {
      if (state.eraserDirty) { touchPage(page); renderLibrary(); }
      state.erasing = false;
      return;
    }
    if (state.liveStroke) {
      const stroke = state.liveStroke;
      state.liveStroke = null;
      if (stroke.points.length >= 1) {
        recordHistory();
        page.strokes.push(stroke);
        touchPage(page);
        renderLibrary();
      }
    }
    render();
  }
  canvas.addEventListener("pointerup", endStroke);
  canvas.addEventListener("pointercancel", endStroke);
  canvas.addEventListener("lostpointercapture", () => { if (state.drawing) endStroke(); });

  // ------------------------------------------------------------------ tool UI
  function syncToolUi() {
    const tool = state.tool;
    document.querySelectorAll(".tool[data-tool]").forEach((b) => b.classList.toggle("active", b.dataset.tool === tool));
    pageFrame.classList.toggle("tool-pen", tool === "pen");
    pageFrame.classList.toggle("tool-highlighter", tool === "highlighter");
    pageFrame.classList.toggle("eraser", tool === "eraser");
    const isEraser = tool === "eraser";
    $("sizeRange").value = String(isEraser ? Math.min(42, state.sizeByTool.eraser) : state.sizeByTool[tool]);
    $("sizeRange").min = isEraser ? "8" : tool === "highlighter" ? "4" : "1.5";
    $("sizeRange").max = isEraser ? "72" : tool === "highlighter" ? "56" : "32";
    $("sizeVal").textContent = isEraser ? String(Math.round(state.sizeByTool.eraser)) : Number(state.sizeByTool[tool]).toFixed(1);
    const activeColor = tool === "eraser" ? null : tool === "highlighter" ? state.colorByTool.highlighter : state.colorByTool.pen;
    document.querySelectorAll(".swatch").forEach((s) => s.classList.toggle("active", s.dataset.color === activeColor));
    if (!isEraser) $("customColor").value = activeColor;
  }

  function selectTool(tool) {
    if (!["pen", "highlighter", "eraser"].includes(tool)) return;
    state.tool = tool;
    syncToolUi();
  }
  function setToolColor(hex) {
    if (state.tool === "eraser") state.tool = "pen";
    if (state.tool === "highlighter") state.colorByTool.highlighter = hex;
    else state.colorByTool.pen = hex;
    syncToolUi();
  }

  function buildSwatches() {
    $("swatches").innerHTML = SWATCHES.map((hex) => `<button class="swatch" data-color="${hex}" style="background:${hex}" title="Ink ${hex}" aria-label="Ink colour ${hex}"></button>`).join("");
  }

  document.querySelectorAll(".tool[data-tool]").forEach((btn) => btn.addEventListener("click", () => selectTool(btn.dataset.tool)));
  $("swatches").addEventListener("click", (ev) => {
    const sw = ev.target.closest(".swatch");
    if (sw) setToolColor(sw.dataset.color);
  });
  $("customColor").addEventListener("input", (ev) => setToolColor(ev.target.value));
  $("sizeRange").addEventListener("input", (ev) => {
    const val = Number(ev.target.value);
    state.sizeByTool[state.tool] = val;
    if (state.tool !== "eraser") state.width = val;
    $("sizeVal").textContent = state.tool === "eraser" ? String(Math.round(val)) : val.toFixed(1);
  });
  $("undoBtn").addEventListener("click", undo);
  $("redoBtn").addEventListener("click", redo);

  // ------------------------------------------------------------------ library actions
  treeEl.addEventListener("click", (ev) => {
    const pageBtn = ev.target.closest(".page-row");
    if (pageBtn) {
      state.notebookId = pageBtn.dataset.nb;
      state.pageId = pageBtn.dataset.pg;
      state.openNotebooks.add(state.notebookId);
      state.undo = []; state.redo = []; state.liveStroke = null; state.drawing = false;
      const pg = currentPage();
      if (pg) {
        const nb = currentNotebook();
        state.library.lastNotebookId = nb.id;
        state.library.lastPageId = pg.id;
        scheduleSave();
      }
      syncPageChrome();
      layoutCanvas();
      renderLibrary();
      renderStatus();
      if (window.innerWidth <= 860) document.body.classList.remove("show-library");
      return;
    }
    const nbBtn = ev.target.closest(".nb-row");
    if (nbBtn) {
      const nb = state.library.notebooks.find((n) => n.id === nbBtn.dataset.nb);
      if (!nb) return;
      const wasActive = nb.id === state.notebookId;
      if (wasActive) {
        if (state.openNotebooks.has(nb.id)) state.openNotebooks.delete(nb.id);
        else state.openNotebooks.add(nb.id);
      } else {
        state.notebookId = nb.id;
        state.pageId = (nb.pages[0] || {}).id || null;
        state.openNotebooks.add(nb.id);
        state.undo = []; state.redo = [];
        syncPageChrome();
        layoutCanvas();
        renderStatus();
      }
      renderLibrary();
    }
  });

  treeEl.addEventListener("dblclick", (ev) => {
    const nbBtn = ev.target.closest(".nb-row");
    if (!nbBtn) return;
    const nb = state.library.notebooks.find((n) => n.id === nbBtn.dataset.nb);
    if (!nb) return;
    const name = window.prompt("Rename notebook", nb.title);
    if (name && name.trim()) { nb.title = name.trim(); nb.updatedAt = now(); scheduleSave(); renderLibrary(); renderStatus(); }
  });

  function syncPageChrome() {
    const pg = currentPage();
    const nb = currentNotebook();
    $("pageTitle").value = pg ? pg.title : "";
    $("docCrumb").textContent = nb ? `/ ${nb.title}` : "";
    $("bridgeToggle").classList.remove("is-new");
  }

  $("pageTitle").addEventListener("input", (ev) => {
    const page = currentPage();
    if (!page) return;
    page.title = ev.target.value;
    touchPage(page);
    renderLibrary();
  });

  function createNotebook(title) {
    const lib = state.library || emptyLibrary();
    const nb = makeNotebook(title);
    lib.notebooks.unshift(nb);
    state.library = lib;
    state.notebookId = nb.id;
    state.pageId = nb.pages[0].id;
    state.openNotebooks.add(nb.id);
    state.undo = []; state.redo = [];
    syncPageChrome();
    layoutCanvas();
    renderLibrary();
    renderStatus();
    scheduleSave();
    $("pageTitle").focus();
    $("pageTitle").select();
  }

  function addPage() {
    const nb = currentNotebook();
    if (!nb) { createNotebook("Untitled notebook"); return; }
    const pg = makePage(`Page ${nb.pages.length + 1}`);
    nb.pages.push(pg);
    nb.updatedAt = now();
    state.pageId = pg.id;
    state.undo = []; state.redo = [];
    syncPageChrome();
    layoutCanvas();
    renderLibrary();
    renderStatus();
    scheduleSave();
    toast(`Added “${pg.title}”. Rename it in the title bar.`);
  }

  function deletePage() {
    const page = currentPage();
    const nb = currentNotebook();
    if (!page || !nb) return;
    if (!window.confirm(`Delete “${page.title}” from “${nb.title}”? This cannot be undone after you leave the page.`)) return;
    const removedAt = Math.max(0, nb.pages.findIndex((p) => p.id === page.id));
    nb.pages = nb.pages.filter((p) => p.id !== page.id);
    nb.updatedAt = now();
    if (nb.pages.length === 0) {
      state.library.notebooks = state.library.notebooks.filter((n) => n.id !== nb.id);
      state.notebookId = null; state.pageId = null;
      ensureSelection();
    } else {
      state.pageId = nb.pages[Math.min(removedAt, nb.pages.length - 1)].id;
    }
    state.undo = []; state.redo = [];
    syncPageChrome();
    layoutCanvas();
    renderLibrary();
    renderStatus();
    scheduleSave();
  }

  $("addNotebookBtn").addEventListener("click", () => {
    const title = window.prompt("New notebook", "Untitled notebook");
    if (title === null) return;
    createNotebook(title.trim() || "Untitled notebook");
  });
  $("emptyCreateBtn").addEventListener("click", () => {
    const title = window.prompt("New notebook", "Untitled notebook");
    if (title !== null) createNotebook(title.trim() || "Untitled notebook");
  });
  $("addPageBtn").addEventListener("click", addPage);
  $("deletePageBtn").addEventListener("click", deletePage);

  function deleteNotebook() {
    const nb = currentNotebook();
    if (!nb) return;
    const pages = nb.pages.length;
    if (!window.confirm(`Delete the notebook “${nb.title}” and its ${pages} page${pages === 1 ? "" : "s"}? This cannot be undone after you leave the page.`)) return;
    state.library.notebooks = state.library.notebooks.filter((n) => n.id !== nb.id);
    state.openNotebooks.delete(nb.id);
    state.notebookId = null;
    state.pageId = null;
    state.undo = []; state.redo = [];
    ensureSelection();
    syncPageChrome();
    layoutCanvas();
    renderLibrary();
    renderStatus();
    scheduleSave();
    toast(`Deleted notebook “${nb.title}”.`);
  }
  $("deleteNotebookBtn").addEventListener("click", deleteNotebook);

  function clearPageImages() {
    const page = currentPage();
    if (!page) return;
    const images = page.elements.filter((e) => e.kind === "image");
    if (!images.length) { toast("No placed images on this page.", true); return; }
    if (!window.confirm(`Remove ${images.length} placed image${images.length === 1 ? "" : "s"} from “${page.title}”? The files stay on the bridge.`)) return;
    recordHistory();
    page.elements = page.elements.filter((e) => e.kind !== "image");
    touchPage(page);
    render();
    updateEmptyState();
    renderLibrary();
    renderStatus();
    toast(`Removed ${images.length} image${images.length === 1 ? "" : "s"} from this page.`);
  }
  $("clearImagesBtn").addEventListener("click", clearPageImages);

  $("newLocalBtn").addEventListener("click", () => {
    if (state.hadLocalLibrary && state.library && state.library.notebooks.length > 0) {
      if (!window.confirm("Start a new empty library? This replaces the library saved in this browser. Upload or export it first if you want to keep it.")) return;
    }
    try { localStorage.removeItem(LS_LIBRARY); localStorage.removeItem(LS_IMPORTED); } catch (_) {}
    state.hadLocalLibrary = false;
    setLibrary(emptyLibrary(), { remember: false });
    toast("Empty library started.");
  });

  function downloadBlob(name, blob) {
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url; a.download = name;
    document.body.appendChild(a); a.click(); a.remove();
    setTimeout(() => URL.revokeObjectURL(url), 4000);
  }

  function downloadLibraryFile() {
    saveNow();
    downloadBlob("library.json", new Blob([JSON.stringify(state.library, null, 2)], { type: "application/json" }));
    toast("library.json downloaded.");
  }
  $("saveBtn").addEventListener("click", downloadLibraryFile);

  $("importLibBtn").addEventListener("click", () => $("importLibInput").click());
  $("importLibInput").addEventListener("change", async (ev) => {
    const file = ev.target.files[0];
    ev.target.value = "";
    if (!file) return;
    try {
      const raw = JSON.parse(await file.text());
      if (state.library && state.library.notebooks.length && state.hadLocalLibrary) {
        if (!window.confirm("Replace the library in this browser with the imported file?")) return;
      }
      setLibrary(raw, { toastMessage: `Imported ${file.name}.` });
    } catch (err) {
      toast(err.message || "That file is not a TileNote library.", true);
    }
  });

  $("exportPngBtn").addEventListener("click", async () => {
    const page = currentPage();
    if (!page) return;
    await ensureImagesLoaded(page);
    const out = document.createElement("canvas");
    out.width = PAGE_W; out.height = PAGE_H;
    paintPage(out.getContext("2d"), page, null);
    out.toBlob((blob) => {
      if (!blob) { toast("Could not render the PNG.", true); return; }
      const safe = (page.title || "page").replace(/[^\w\-]+/g, "-").toLowerCase() || "page";
      downloadBlob(`tilenote-${safe}.png`, blob);
      toast("Page exported as PNG.");
    }, "image/png");
  });

  // ------------------------------------------------------------------ bridge
  function bridgeBase() {
    return (state.bridgeUrl || "").replace(/\/+$/, "");
  }
  function defaultBridgeUrl() {
    if (location.protocol === "http:" || location.protocol === "https:") return location.origin;
    return "http://localhost:8787";
  }
  function savedBridgeUrl() {
    return localStorage.getItem(LS_BRIDGE) || defaultBridgeUrl();
  }
  async function apiFetch(path, options = {}) {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), options.timeout || 6000);
    try {
      const res = await fetch(bridgeBase() + path, { ...options, signal: controller.signal });
      return res;
    } finally {
      clearTimeout(timer);
    }
  }
  function setBridgeStatus(connected, label) {
    state.connected = connected;
    const pill = $("connPill");
    pill.classList.toggle("on", connected);
    pill.classList.toggle("off", !connected);
    pill.querySelector("span").textContent = label || (connected ? "Bridge live" : "Bridge offline");
    const side = $("sidePill");
    side.classList.toggle("on", connected);
    side.classList.toggle("off", !connected);
    side.innerHTML = `<i></i>${connected ? "connected" : "offline"}`;
  }

  async function connectBridge({ quiet = false } = {}) {
    const input = $("bridgeUrl");
    const url = (input.value || "").trim().replace(/\/+$/, "");
    if (!/^https?:\/\//i.test(url)) { toast("Enter a bridge URL like http://192.168.1.20:8787", true); return false; }
    state.bridgeUrl = url;
    localStorage.setItem(LS_BRIDGE, url);
    setBridgeStatus(false, "Connecting…");
    try {
      const res = await apiFetch("/api/health", { timeout: 4500 });
      if (!res.ok) throw new Error("HTTP " + res.status);
      const health = await res.json();
      if (!health.ok) throw new Error("Not a bridge");
      setBridgeStatus(true, `Bridge ${health.version || ""}`.trim());
      await registerDevice();
      await loadFiles();
      await maybeAutoImport();
      if (!quiet) toast("Connected to the TileNote Bridge.");
      render();
      return true;
    } catch (err) {
      setBridgeStatus(false, "Bridge offline");
      if (!quiet) toast(`Could not reach ${url}. Is bridge/server.py running and on the same network?`, true);
      render();
      return false;
    }
  }

  async function registerDevice() {
    const deviceId = localStorage.getItem(LS_DEVICE) || state.deviceId || `desk-${uid("dev")}`.slice(0, 24);
    state.deviceId = deviceId;
    localStorage.setItem(LS_DEVICE, deviceId);
    const platform = navigator.userAgentData?.platform || navigator.platform || "computer";
    try {
      const res = await apiFetch("/api/devices/register", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ name: `Desktop (${platform})`, kind: "laptop", deviceId }),
      });
      if (res.ok) {
        const data = await res.json();
        if (data.device && data.device.id && data.device.id !== deviceId) {
          state.deviceId = data.device.id;
          localStorage.setItem(LS_DEVICE, state.deviceId);
        }
      }
    } catch (_) {}
    $("deviceLine").textContent = state.deviceId ? `device ${state.deviceId.slice(0, 12)} · ${platform}` : "";
  }

  async function loadFiles() {
    if (!state.connected) return;
    try {
      const res = await apiFetch("/api/files?limit=200");
      if (!res.ok) throw new Error("HTTP " + res.status);
      const data = await res.json();
      state.files = data.files || [];
      imageCache.clear();
      renderFiles();
      render();
    } catch (err) {
      toast("Could not load bridge files.", true);
    }
  }

  async function maybeAutoImport() {
    if (state.hadLocalLibrary) return;
    if (localStorage.getItem(LS_IMPORTED)) return;
    if (state.library && state.library.notebooks.length) return;
    const latest = state.files.find((f) => f.kind === "library");
    if (!latest) return;
    try {
      const res = await apiFetch(latest.url, { timeout: 12000 });
      if (!res.ok) return;
      const raw = JSON.parse(await res.text());
      normalizeLibrary(raw);
      localStorage.setItem(LS_IMPORTED, "1");
      setLibrary(raw, { toastMessage: "Imported the latest library from your bridge." });
      history.replaceState(null, "", location.pathname);
    } catch (_) {}
  }

  function inferKind(name, type = "") {
    const lower = name.toLowerCase();
    if (lower.endsWith(".json")) return "library";
    if (/^image\//.test(type) || /\.(png|jpe?g|webp|gif|bmp|heic)$/.test(lower)) return "image";
    if (/^audio\//.test(type) || /\.(m4a|mp3|ogg|wav|aac|flac)$/.test(lower)) return "audio";
    if (type === "application/pdf" || /\.(pdf|svg)$/.test(lower)) return "export";
    return "other";
  }

  async function uploadBlob(name, blob, kind, contentType) {
    const qs = new URLSearchParams({ name, kind, deviceId: state.deviceId || "" });
    if (contentType) qs.set("contentType", contentType);
    const res = await apiFetch(`/api/files?${qs.toString()}`, {
      method: "POST",
      headers: { "Content-Type": contentType || blob.type || "application/octet-stream" },
      body: blob,
      timeout: 30000,
    });
    if (!res.ok) {
      let msg = "HTTP " + res.status;
      try { msg = (await res.json()).error || msg; } catch (_) {}
      throw new Error(msg);
    }
    return res.json();
  }

  async function uploadLibrary() {
    if (!state.library) return;
    if (!state.connected) { toast("Connect to the bridge first.", true); return; }
    saveNow();
    try {
      const blob = new Blob([JSON.stringify(state.library, null, 2)], { type: "application/json" });
      const result = await uploadBlob("library.json", blob, "library", "application/json");
      await loadFiles();
      toast(result.created ? "Library uploaded — the tablet can pull it now." : "Bridge already has this exact library.");
    } catch (err) {
      toast(`Upload failed: ${err.message}`, true);
    }
  }

  async function pullLatestLibrary() {
    if (!state.connected) { toast("Connect to the bridge first.", true); return; }
    try {
      const res = await apiFetch("/api/files?kind=library&limit=1");
      const data = await res.json();
      const latest = (data.files || [])[0];
      if (!latest) { toast("No library on the bridge yet. Upload one from the tablet or from this desk first.", true); return; }
      const fileRes = await apiFetch(latest.url, { timeout: 15000 });
      if (!fileRes.ok) throw new Error("HTTP " + fileRes.status);
      const raw = JSON.parse(await fileRes.text());
      if (state.hadLocalLibrary && state.library && state.library.notebooks.length) {
        if (!window.confirm("Replace the library in this browser with the latest one from the bridge?")) return;
      }
      setLibrary(raw, { toastMessage: `Pulled library.json (${fmtBytes(latest.size)}).` });
      saveNow();
    } catch (err) {
      toast(`Pull failed: ${err.message || "not a valid library"}`, true);
    }
  }

  async function uploadUserFiles(fileList) {
    if (!state.connected) { toast("Connect to the bridge first.", true); return; }
    const files = Array.from(fileList || []);
    if (!files.length) return;
    let uploaded = 0, dupe = 0, failed = 0;
    for (const file of files) {
      try {
        const result = await uploadBlob(file.name, file, inferKind(file.name, file.type), file.type || "application/octet-stream");
        if (result.created) uploaded++; else dupe++;
      } catch (err) {
        failed++;
      }
    }
    await loadFiles();
    const parts = [];
    if (uploaded) parts.push(`${uploaded} uploaded`);
    if (dupe) parts.push(`${dupe} already on bridge`);
    if (failed) parts.push(`${failed} failed`);
    toast(`Bridge files: ${parts.join(", ")}.`, failed > 0 && uploaded === 0);
  }

  function renderFiles() {
    const list = state.files.filter((f) => !state.fileFilter || f.kind === state.fileFilter);
    const total = state.files.length;
    $("fileCount").textContent = total ? `${list.length} of ${total}` : "";
    document.querySelectorAll(".fchip").forEach((c) => c.classList.toggle("active", c.dataset.kind === state.fileFilter));
    if (!state.connected) {
      fileListEl.innerHTML = `<div class="files-empty">Not connected. Enter the bridge address above and press <strong>Connect</strong> to see shared files.</div>`;
      return;
    }
    if (!list.length) {
      fileListEl.innerHTML = `<div class="files-empty">${total ? "No files of this kind yet." : "No files on the bridge yet. Upload the library or drop a file above."}</div>`;
      return;
    }
    fileListEl.innerHTML = list.map((f) => {
      const url = bridgeBase() + f.url;
      const kind = ["library", "image", "audio", "export"].includes(f.kind) ? f.kind : "other";
      const icon = { library: "LIB", image: "IMG", audio: "AUD", export: "EXP", other: "FILE" }[kind];
      const canPlace = f.kind === "image" && !!currentPage();
      return `<div class="file-item" data-id="${esc(f.id)}">
        <span class="file-icon ${kind}">${icon}</span>
        <span class="file-info"><strong title="${esc(f.name)}">${esc(f.name)}</strong><span>${fmtBytes(f.size)} · ${fmtAgo(f.createdAt)}</span></span>
        <span class="file-actions">
          ${canPlace ? `<button data-action="place" title="Place this image on the current page" aria-label="Place ${esc(f.name)} on page"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M12 5v14M5 12h14"/></svg></button>` : ""}
          <a href="${esc(url)}?download=1" download="${esc(f.name)}" title="Download ${esc(f.name)}" aria-label="Download ${esc(f.name)}"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M12 4v12M8 12l4 4 4-4M4 17v2a1 1 0 001 1h14a1 1 0 001-1v-2"/></svg></a>
          <button data-action="delete" title="Delete from bridge" aria-label="Delete ${esc(f.name)} from bridge"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13M10 11v6M14 11v6"/></svg></button>
        </span>
      </div>`;
    }).join("");
  }

  fileListEl.addEventListener("click", async (ev) => {
    const btn = ev.target.closest("button[data-action]");
    if (!btn) return;
    const row = btn.closest(".file-item");
    const file = state.files.find((f) => f.id === row.dataset.id);
    if (!file) return;
    if (btn.dataset.action === "delete") {
      if (!window.confirm(`Delete “${file.name}” from the bridge? Devices that still have it keep their copy.`)) return;
      try {
        const res = await apiFetch(file.url, { method: "DELETE" });
        if (!res.ok && res.status !== 404) throw new Error("HTTP " + res.status);
        imageCache.clear();
        await loadFiles();
        toast(`Deleted ${file.name} from the bridge.`);
      } catch (err) {
        toast(`Delete failed: ${err.message}`, true);
      }
      return;
    }
    if (btn.dataset.action === "place") {
      const page = currentPage();
      if (!page) return;
      recordHistory();
      page.elements.push({
        id: uid("el"), kind: "image", x: 170, y: 240, width: 720, height: 480,
        label: file.name, target: file.name, durationMs: 0, rotation: 0,
        cropLeft: 0, cropTop: 0, cropRight: 0, cropBottom: 0, layer: 0,
      });
      touchPage(page);
      render();
      updateEmptyState();
      renderLibrary();
      renderStatus();
      toast(`Placed ${file.name} on “${page.title}”.`);
    }
  });

  $("connectBtn").addEventListener("click", () => connectBridge());
  $("bridgeUrl").addEventListener("keydown", (ev) => { if (ev.key === "Enter") connectBridge(); });
  $("uploadLibBtn").addEventListener("click", uploadLibrary);
  $("downloadLibBtn").addEventListener("click", pullLatestLibrary);
  $("fileInput").addEventListener("change", (ev) => { uploadUserFiles(ev.target.files); ev.target.value = ""; });
  $("filesFilter").addEventListener("click", (ev) => {
    const chip = ev.target.closest(".fchip");
    if (!chip) return;
    state.fileFilter = chip.dataset.kind;
    renderFiles();
  });
  const drop = $("uploadDrop");
  ["dragenter", "dragover"].forEach((evt) => drop.addEventListener(evt, (ev) => { ev.preventDefault(); drop.classList.add("drag"); }));
  ["dragleave", "drop"].forEach((evt) => drop.addEventListener(evt, (ev) => { ev.preventDefault(); drop.classList.remove("drag"); }));
  drop.addEventListener("drop", (ev) => uploadUserFiles(ev.dataTransfer.files));
  window.addEventListener("dragover", (ev) => ev.preventDefault());
  window.addEventListener("drop", (ev) => ev.preventDefault());
  $("connPill").addEventListener("click", () => {
    const pill = $("connPill");
    if (!state.connected) connectBridge();
    else toast("Bridge connected. Use the right panel to exchange files.");
  });

  // ------------------------------------------------------------------ chrome, shortcuts, resize
  $("libToggle").addEventListener("click", () => document.body.classList.toggle("show-library"));
  $("bridgeToggle").addEventListener("click", () => document.body.classList.toggle("show-bridge"));
  document.addEventListener("click", (ev) => {
    if (window.innerWidth > 1180) return;
    if (!document.body.classList.contains("show-bridge")) return;
    if (ev.target.closest(".panel.right") || ev.target.closest("#bridgeToggle")) return;
    document.body.classList.remove("show-bridge");
  });
  document.addEventListener("click", (ev) => {
    if (window.innerWidth > 860) return;
    if (!document.body.classList.contains("show-library")) return;
    if (ev.target.closest(".panel.left") || ev.target.closest("#libToggle")) return;
    document.body.classList.remove("show-library");
  });

  document.addEventListener("keydown", (ev) => {
    if (ev.key === "Escape" && !$("helpModal").hidden) { ev.preventDefault(); closeHelp(); return; }
    const typing = ev.target && (ev.target.tagName === "INPUT" || ev.target.tagName === "TEXTAREA" || ev.target.isContentEditable);
    const mod = ev.ctrlKey || ev.metaKey;
    if (mod && ev.key.toLowerCase() === "z") {
      if (typing) return;
      ev.preventDefault();
      if (ev.shiftKey) redo(); else undo();
      return;
    }
    if (mod && ev.key.toLowerCase() === "y") { if (typing) return; ev.preventDefault(); redo(); return; }
    if (mod && ev.key.toLowerCase() === "s") { ev.preventDefault(); saveNow(); toast("Saved in this browser. Use Save .json to download a copy."); return; }
    if (typing || mod || ev.altKey) return;
    const key = ev.key.toLowerCase();
    if (key === "p") selectTool("pen");
    else if (key === "h") selectTool("highlighter");
    else if (key === "e") selectTool("eraser");
    else if (key === "escape") { state.liveStroke = null; state.drawing = false; render(); }
  });

  let resizeTimer = null;
  window.addEventListener("resize", () => {
    clearTimeout(resizeTimer);
    resizeTimer = setTimeout(layoutCanvas, 140);
  });
  desk.addEventListener("scroll", () => {}, { passive: true });
  if (window.ResizeObserver) {
    new ResizeObserver(() => {
      if (!state.library) return;
      clearTimeout(resizeTimer);
      resizeTimer = setTimeout(layoutCanvas, 120);
    }).observe(desk);
  }
  setInterval(() => { if (state.connected) renderFiles(); }, 30000);

  // ------------------------------------------------------------------ PWA install
  let installPrompt = null;
  window.addEventListener("beforeinstallprompt", (ev) => {
    ev.preventDefault();
    installPrompt = ev;
    if (document.getElementById("installBtn")) return;
    const btn = document.createElement("button");
    btn.id = "installBtn";
    btn.className = "btn primary hide-sm";
    btn.textContent = "Install app";
    btn.title = "Install TileNote Desktop as an app";
    btn.addEventListener("click", async () => {
      if (!installPrompt) return;
      installPrompt.prompt();
      try { await installPrompt.userChoice; } catch (_) {}
      installPrompt = null;
      btn.remove();
    });
    document.querySelector(".top-actions").prepend(btn);
  });
  window.addEventListener("appinstalled", () => { const b = document.getElementById("installBtn"); if (b) b.remove(); });

  if ("serviceWorker" in navigator && /^https?:$/.test(location.protocol)) {
    window.addEventListener("load", () => {
      navigator.serviceWorker.register("./sw.js").catch(() => {});
    });
  }

  // ------------------------------------------------------------------ theme, help & tooltips
  function applyTheme(mode) {
    const glass = mode !== "paper";
    document.body.classList.toggle("theme-glass", glass);
    document.body.classList.toggle("theme-paper", !glass);
    const btn = $("themeBtn");
    if (btn) btn.textContent = glass ? "Glass" : "Paper";
    try { localStorage.setItem(LS_THEME, glass ? "glass" : "paper"); } catch (_) {}
  }
  applyTheme(localStorage.getItem(LS_THEME) || "glass");
  $("themeBtn").addEventListener("click", () => {
    const glass = !document.body.classList.contains("theme-glass");
    applyTheme(glass ? "glass" : "paper");
    toast(glass ? "Glass dark theme on." : "Paper light theme on.");
  });

  const helpModal = $("helpModal");
  function openHelp() { helpModal.hidden = false; $("helpDone").focus(); }
  function closeHelp() {
    helpModal.hidden = true;
    try { localStorage.setItem(LS_HELP, "1"); } catch (_) {}
  }
  $("helpBtn").addEventListener("click", openHelp);
  $("helpClose").addEventListener("click", closeHelp);
  $("helpDone").addEventListener("click", closeHelp);
  helpModal.addEventListener("click", (ev) => { if (ev.target === helpModal) closeHelp(); });

  const tipBubble = $("tipBubble");
  let tipFor = null;
  function placeTip(el) {
    const r = el.getBoundingClientRect();
    tipBubble.hidden = false;
    const tw = tipBubble.offsetWidth, th = tipBubble.offsetHeight;
    let top = r.bottom + 8;
    if (top + th > window.innerHeight - 8) top = Math.max(8, r.top - th - 8);
    let left = r.left + r.width / 2 - tw / 2;
    left = Math.max(8, Math.min(left, window.innerWidth - tw - 8));
    tipBubble.style.top = `${top}px`;
    tipBubble.style.left = `${left}px`;
  }
  function showTip(el) {
    const text = el && el.getAttribute("data-tip");
    if (!text) { hideTip(); return; }
    tipFor = el;
    tipBubble.textContent = text;
    placeTip(el);
  }
  function hideTip() { tipFor = null; tipBubble.hidden = true; }
  document.addEventListener("mouseover", (ev) => {
    const el = ev.target.closest && ev.target.closest("[data-tip]");
    if (el) showTip(el);
  });
  document.addEventListener("mouseout", (ev) => {
    if (!tipFor) return;
    if (ev.relatedTarget && tipFor.contains(ev.relatedTarget)) return;
    hideTip();
  });
  document.addEventListener("focusin", (ev) => {
    const el = ev.target.closest && ev.target.closest("[data-tip]");
    if (el) showTip(el);
  });
  document.addEventListener("focusout", hideTip);
  window.addEventListener("scroll", hideTip, true);

  // ------------------------------------------------------------------ boot
  function boot() {
    buildSwatches();
    state.tool = "pen";
    state.bridgeUrl = savedBridgeUrl();
    $("bridgeUrl").value = state.bridgeUrl;

    let stored = null;
    let corruptBackup = false;
    try { stored = JSON.parse(localStorage.getItem(LS_LIBRARY) || "null"); } catch (_) { corruptBackup = true; }
    if (stored) {
      try {
        state.library = normalizeLibrary(stored);
        state.hadLocalLibrary = true;
      } catch (err) {
        corruptBackup = true;
      }
    }
    if (corruptBackup) {
      // Never silently discard a library this browser could not parse: keep the raw
      // payload under a backup key first, then fall back to a usable layout.
      try {
        const raw = localStorage.getItem(LS_LIBRARY);
        if (raw) localStorage.setItem(LS_CORRUPT, raw);
      } catch (_) {}
      state.library = starterLibrary();
      state.hadLocalLibrary = false;
      setTimeout(() => toast("Saved library could not be read — a backup copy was kept in browser storage.", true), 300);
    } else if (!stored) {
      state.library = starterLibrary();
      state.hadLocalLibrary = false;
    }
    ensureSelection();
    syncToolUi();
    syncPageChrome();
    layoutCanvas();
    renderLibrary();
    renderStatus();
    renderFiles();
    if (typeof ResizeObserver !== "undefined") setTimeout(layoutCanvas, 60);
    if (state.hadLocalLibrary) setSavedState("Saved locally", "saved");
    setBridgeStatus(false, "Bridge offline");
    if (navigator.onLine !== false) {
      connectBridge({ quiet: true });
    }
    if (!localStorage.getItem(LS_HELP) || location.hash === "#help") setTimeout(openHelp, 450);
  }

  boot();
})();
