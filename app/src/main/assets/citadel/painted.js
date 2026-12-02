/*
 * Crownfall painted citadel.
 *
 * The estate (part 85): a 3072x3072 world. The hand-painted walled town (assets/painted/inner.webp,
 * the old 2048x2048 bg.jpg with a soft edge) sits in the middle at (512, 512); around it the estate
 * ring (assets/painted/estate.jpg, drawn at 3072) holds the extra plots: Gold Mines north, Sawmills
 * east, Farms south, Quarries west, Hospital camp south-west, Drill yard south-east.
 * Building pictures are placed on top. Buildings that have their own pictures swap them as they
 * level up (4 stages); buildings without pictures yet use a tap zone on the painted
 * background. Speaks the same API as the old 3D diorama so the Kotlin side is unchanged:
 *   window.CrownfallDiorama.updateState / zoomIn / zoomOut / recenter / showHarvestPopup
 *   window.CrownfallBridge.onBuildingAction(key, INFO|UPGRADE|SPEEDUP|RECRUIT) / onHarvestTapped / onDioramaReady
 */
(function () {
  "use strict";

  var ASSET = "https://citadel.crownfall.local/assets/painted/";
  var W = 3072, H = 3072;
  var OFF = 512;          // where the painted town (2048x2048) sits in the world
  var TOWN = 2048;

  // World coordinates are background pixels. `x, y` is the ground point under the
  // building (bottom-centre of its picture); `w` is the picture width per stage.
  var BUILDINGS = {
    KEEP: { label: "Castle", x: 1313, y: 895, sprites: ["castle_1.webp", "castle_2.webp", "castle_3.webp", "castle_4.webp"], w: [705, 705, 705, 705], flames: [[0.142, 0.739], [0.284, 0.84], [0.652, 0.739], [0.582, 0.655]],
      scaffold: [1295, 760, 720] },
    ALLIANCE_HALL: { label: "Hall of War", x: 470, y: 1040, sprites: ["hall_1.webp", "hall_2.webp", "hall_3.webp", "hall_4.webp"], w: [190, 210, 225, 240] },
    BARRACKS: { label: "Barracks", x: 1430, y: 1270, sprites: ["barracks_1.webp", "barracks_2.webp", "barracks_3.webp", "barracks_4.webp"], w: [200, 220, 235, 250] },
    ARCHERY: { label: "Archery Range", x: 545, y: 1285, sprites: ["archery_1.webp", "archery_2.webp", "archery_3.webp", "archery_4.webp"], w: [180, 200, 210, 220] },
    SIEGE: { label: "Siege Workshop", x: 830, y: 1262, sprites: ["siege_1.webp", "siege_2.webp", "siege_3.webp", "siege_4.webp"], w: [175, 190, 205, 215],
      smoke: [[[0.48, 0.03]], [[0.52, 0.02]], [[0.59, 0.03], [0.61, 0.15], [0.74, 0.15]], [[0.59, 0.03], [0.61, 0.15], [0.74, 0.15]]] },
    STABLES: { label: "Stables", x: 1325, y: 1468, sprites: ["stables_1.webp", "stables_2.webp", "stables_3.webp", "stables_4.webp"], w: [210, 215, 225, 235] },
    FARM: { label: "Farm", x: 1748, y: 1548, sprites: ["farm_1.webp", "farm_2.webp", "farm_3.webp", "farm_4.webp"], w: [240, 240, 250, 260], resource: "FOOD" },
    LUMBER: { label: "Sawmill", x: 1525, y: 1592, sprites: ["lumber_1.webp", "lumber_2.webp", "lumber_3.webp", "lumber_4.webp"], w: [200, 215, 230, 245], resource: "TIMBER" },
    QUARRY: { label: "Quarry", x: 1760, y: 1250, sprites: ["quarry_1.webp", "quarry_2.webp", "quarry_3.webp", "quarry_4.webp"], w: [200, 210, 220, 230], resource: "STONE" },
    // Placeholder art (recoloured barracks) until the painted Drill Grounds arrive.
    // The round plaza in front of the Keep (around x 970, y 940) is kept clear for the courtyard.
    DRILL: { label: "Drill Grounds", x: 655, y: 1165, sprites: ["drill_1.webp", "drill_2.webp", "drill_3.webp", "drill_4.webp"], w: [183, 191, 199, 207] },
    // On the grassy plot by the north wall, up and right of the Alliance Hall.
    ACADEMY: { label: "Academy", x: 610, y: 955, sprites: ["academy_1.webp", "academy_2.webp", "academy_3.webp", "academy_4.webp"], w: [195, 200, 205, 210] },
    // Painted into the map itself (the tall tower on the east wall): no sprite, just a tap area.
    WATCHTOWER: { label: "Watchtower", x: 1785, y: 852, r: 70, box: [1712, 600, 150, 255], scaffold: [1785, 866, 240] },
    // From Iron Crown. Painted in 4 stages, on the plot left of the Gold Mint.
    HOSPITAL: { label: "Field Hospital", x: 330, y: 1335, sprites: ["hospital_1.webp", "hospital_2.webp", "hospital_3.webp", "hospital_4.webp"], w: [173, 181, 189, 197] },
    // The big gatehouse painted into the south-west wall (below the Field Hospital): no sprite, just a tap area.
    WALL: { label: "City Wall", x: 430, y: 1680, r: 90, box: [318, 1400, 224, 290], scaffold: [430, 1690, 260] },
    // From Iron Crown. Painted in 4 stages, on the plot between the Hospital and the Farmstead.
    FORGE: { label: "Blacksmith Forge", x: 1205, y: 1212, sprites: ["forge_1.webp", "forge_2.webp", "forge_3.webp", "forge_4.webp"], w: [183, 191, 199, 207] },
    // From Iron Crown. Painted in 4 stages, on the west plot inside the gate.
    STOREHOUSE: { label: "Storehouse", x: 1010, y: 1360, sprites: ["storehouse_1.webp", "storehouse_2.webp", "storehouse_3.webp", "storehouse_4.webp"], w: [173, 181, 189, 197] },
    // Placeholder art (recoloured Academy / Hall) until painted ones arrive (part 56).
    MAGE_SPIRE: { label: "Mage Spire", x: 800, y: 1418, sprites: ["spire_1.webp", "spire_2.webp", "spire_3.webp", "spire_4.webp"], w: [175, 180, 185, 190] },
    EMBASSY: { label: "Embassy", x: 1588, y: 1062, sprites: ["embassy_1.webp", "embassy_2.webp", "embassy_3.webp", "embassy_4.webp"], w: [165, 175, 185, 195] },
    MINT: { label: "Gold Mine", x: 1590, y: 1360, sprites: ["mint_1.webp", "mint_2.webp", "mint_3.webp", "mint_4.webp"], w: [190, 200, 210, 220], resource: "GOLD" }
  };
  // The town's coordinates above are in painting pixels: move them into the world.
  Object.keys(BUILDINGS).forEach(function (k) {
    var b = BUILDINGS[k];
    b.x += OFF; b.y += OFF;
    if (b.box) { b.box[0] += OFF; b.box[1] += OFF; }
    if (b.scaffold) { b.scaffold[0] += OFF; b.scaffold[1] += OFF; }
  });

  // Extra plots 2-4 (part 75) on the estate ring, in world pixels. Same pictures as plot 1.
  var PLOT_SPOTS = {
    MINT:     [[1000, 420], [1560, 380], [2150, 420]],
    LUMBER:   [[2820, 1050], [2840, 1400], [2820, 2140]],
    FARM:     [[880, 2900], [1240, 2960], [2010, 2900]],
    QUARRY:   [[260, 1000], [240, 1390], [270, 1780]],
    HOSPITAL: [[200, 2700], [430, 2790], [240, 2980]],
    DRILL:    [[2690, 2720], [2930, 2800], [2770, 2990]]
  };
  var PLOT_NAMES = { MINT: "Gold Mine", LUMBER: "Sawmill", FARM: "Farm", QUARRY: "Quarry", HOSPITAL: "Field Hospital", DRILL: "Drill Grounds" };
  var PLOT_UNLOCK = [0, 0, 10, 15, 20];
  Object.keys(PLOT_SPOTS).forEach(function (kind) {
    var src = BUILDINGS[kind];
    PLOT_SPOTS[kind].forEach(function (p, i) {
      var n = i + 2;
      BUILDINGS[kind + n] = { label: PLOT_NAMES[kind] + " " + n, x: p[0], y: p[1], sprites: src.sprites, w: src.w,
        plot: { kind: kind, n: n } };
    });
  });
  var DISTRICTS = [["Gold Mines", 1560, 150], ["Lumber Woods", 2830, 760], ["Farmlands", 1440, 2640],
                   ["Quarries", 250, 760], ["Field Camp", 300, 2560], ["Drill Yard", 2810, 2560]];
  var KEYS = Object.keys(BUILDINGS);
  var DOT = { FOOD: "#e8b04a", TIMBER: "#6fae5c", STONE: "#b8b6ae", GOLD: "#ffd95c" };

  var viewport = document.getElementById("viewport");
  var world = document.getElementById("world");
  var bg = document.getElementById("bg");
  var inner = document.getElementById("inner");
  var spriteLayer = document.getElementById("sprites");
  var fxLayer = document.getElementById("fx");
  var labelLayer = document.getElementById("labels");
  var loader = document.getElementById("loader");

  world.style.width = W + "px";
  world.style.height = H + "px";
  bg.style.width = W + "px";
  bg.style.height = H + "px";
  if (inner) {
    inner.style.left = OFF + "px"; inner.style.top = OFF + "px";
    inner.style.width = TOWN + "px"; inner.style.height = TOWN + "px";
  }

  // ------------------------------------------------------------------ bridge

  var dragged = false;
  function tapBuilding(key) {
    if (dragged) return;
    var b = BUILDINGS[key];
    if (b && b.plot && !plotBuilt(key)) { tapEmptyPlot(key); return; }
    if (menuKey === key) { hideMenu(); return; }
    showMenu(key);
  }
  function sendAction(key, action) {
    var bridge = window.CrownfallBridge;
    if (bridge && typeof bridge.onBuildingAction === "function") {
      bridge.onBuildingAction(String(key), String(action));
    } else if (bridge && typeof bridge.onBuildingTapped === "function") {
      bridge.onBuildingTapped(String(key));   // older app: just open the panel
    }
  }

  // ------------------------------------------------------------------ action bubbles
  // Tapping a building pops bubbles above it: Info, Upgrade, Speed Up, and Recruit for troop buildings.

  var ICONS = {
    // rolled parchment with a red wax seal
    INFO: '<svg viewBox="0 0 40 40"><path d="M9 6h20a3 3 0 0 1 3 3v22a3 3 0 0 1-3 3H11a3 3 0 0 1-3-3V9" fill="#efe0b8" stroke="#8a6a35" stroke-width="1.5"/>' +
          '<path d="M13 12h14M13 16h14M13 20h10" stroke="#9a7c4a" stroke-width="1.6"/><circle cx="26" cy="27" r="5" fill="#b3261e" stroke="#6e1410" stroke-width="1.2"/>' +
          '<path d="M24 25l4 4M28 25l-4 4" stroke="#e8a59c" stroke-width="1"/></svg>',
    // war hammer
    UPGRADE: '<svg viewBox="0 0 40 40"><rect x="17.5" y="15" width="5" height="21" rx="1.5" fill="#8a5a2b" stroke="#4a2e12" stroke-width="1"/>' +
             '<rect x="8" y="6" width="24" height="11" rx="2" fill="#c8ccd2" stroke="#5c6168" stroke-width="1.4"/><rect x="8" y="6" width="24" height="4" fill="#eef0f3"/></svg>',
    // lightning bolt
    SPEEDUP: '<svg viewBox="0 0 40 40"><path d="M23 3L9 22h9l-3 15 16-21h-9z" fill="#ffd34d" stroke="#8a5a00" stroke-width="1.5" stroke-linejoin="round"/></svg>',
    // three soldiers
    RECRUIT: '<svg viewBox="0 0 40 40"><g stroke="#2b1a0b" stroke-width="1">' +
             '<circle cx="11" cy="16" r="4" fill="#e7b98f"/><path d="M5 34c0-7 3-11 6-11s6 4 6 11z" fill="#5f6f8c"/><path d="M6 13h10l-1.5-4h-7z" fill="#3a2a18"/>' +
             '<circle cx="29" cy="16" r="4" fill="#e7b98f"/><path d="M23 34c0-7 3-11 6-11s6 4 6 11z" fill="#5f6f8c"/><path d="M24 13h10l-1.5-4h-7z" fill="#3a2a18"/>' +
             '<circle cx="20" cy="14" r="4.6" fill="#f0c49a"/><path d="M13 36c0-8 3.5-12 7-12s7 4 7 12z" fill="#2f5aa8"/><path d="M14 11h12l-2-5h-8z" fill="#2a1d10"/></g></svg>'
  };
  ICONS.REPORTS = '<svg viewBox="0 0 40 40"><g transform="rotate(-35 20 20)">' +
    '<rect x="3" y="16" width="12" height="8" rx="1.5" fill="#8a5a2b" stroke="#3a210c" stroke-width="1.2"/>' +
    '<rect x="14" y="14.5" width="12" height="11" rx="1.5" fill="#c99a3d" stroke="#3a210c" stroke-width="1.2"/>' +
    '<rect x="25" y="13" width="11" height="14" rx="2" fill="#e6c25a" stroke="#3a210c" stroke-width="1.2"/>' +
    '<ellipse cx="36" cy="20" rx="1.8" ry="6" fill="#9fd7ff" stroke="#3a210c" stroke-width="1"/></g></svg>';
  ICONS.RESEARCH = '<svg viewBox="0 0 40 40"><path d="M6 9c5-2 10-2 14 1v24c-4-3-9-3-14-1z" fill="#6b2a2a" stroke="#2b0f0f" stroke-width="1.2"/>' +
    '<path d="M34 9c-5-2-10-2-14 1v24c4-3 9-3 14-1z" fill="#7d3232" stroke="#2b0f0f" stroke-width="1.2"/>' +
    '<path d="M8 11c4-1.5 8-1.5 11 .8v20c-3-2-7-2.3-11-1z" fill="#f2e3bf"/><path d="M32 11c-4-1.5-8-1.5-11 .8v20c3-2 7-2.3 11-1z" fill="#efdcb0"/>' +
    '<path d="M11 16h6M11 20h6M23 16h6M23 20h6" stroke="#9a7c4a" stroke-width="1.2"/><circle cx="31" cy="7" r="3.5" fill="#ffd34d" stroke="#8a5a00"/></svg>';
  ICONS.HEAL = '<svg viewBox="0 0 40 40"><path d="M6 30 L20 8 L34 30 Z" fill="#e8dcc0" stroke="#5a3a1a" stroke-width="1.4" stroke-linejoin="round"/>' +
    '<path d="M20 8 L20 30" stroke="#5a3a1a" stroke-width="1"/><path d="M15 30 L20 20 L25 30 Z" fill="#6b4422"/>' +
    '<rect x="25" y="5" width="12" height="12" rx="2.5" fill="#fff" stroke="#8a1c1c" stroke-width="1"/>' +
    '<path d="M31 7.5v7M27.5 11h7" stroke="#d22a2a" stroke-width="2.6" stroke-linecap="round"/></svg>';
  var lastData = {};
  var stateSeen = false;   // the first update only sets things up; bursts play on later changes
  var menuKey = null;
  var menuAnchor = null, menuEl = null;

  function menuButtons(key) {
    var d = lastData[key] || {};
    var list = [{ action: "INFO", label: "Info", cls: "blue" }];
    list.push({ action: "UPGRADE", label: d.isUpgrading ? "Upgrading" : "Upgrade", cls: d.canUpgrade && !d.isUpgrading ? "green" : "", off: !!d.isUpgrading });
    var busy = d.isUpgrading || d.isTraining || d.isResearching || d.isHealing;
    list.push({ action: "SPEEDUP", label: "Speed Up", cls: busy ? "" : "", off: !busy });
    if (d.trains) list.push({ action: "RECRUIT", label: d.isTraining ? "Training" : "Recruit", cls: "red" });
    if (d.scouts) list.push({ action: "REPORTS", label: "Reports", cls: "" });
    if (d.heals) list.push({ action: "HEAL", label: d.isHealing ? "Healing" : "Heal", cls: "red" });
    if (d.researches) list.push({ action: "RESEARCH", label: d.isResearching ? "Researching" : "Research", cls: "" });
    return list;
  }

  function renderMenu() {
    if (!menuEl || !menuKey) return;
    var key = menuKey;
    menuEl.innerHTML = "";
    var list = menuButtons(key), mid = (list.length - 1) / 2;
    list.forEach(function (bt, i) { bt.dip = Math.round((mid - Math.abs(i - mid)) * 14); });   // gentle arc, lowest in the middle
    list.forEach(function (bt) {
      var el = document.createElement("div");
      el.className = "action-btn " + (bt.cls || "") + (bt.off ? " off" : "");
      var badge = bt.action === "UPGRADE" && !bt.off ? '<div class="badge up">&#8679;</div>'
                : bt.action === "RECRUIT" ? '<div class="badge plus">+</div>' : '';
      el.innerHTML = '<div class="orb">' + ICONS[bt.action] + badge + '</div><div class="cap">' + bt.label + '</div>';
      el.style.marginTop = bt.dip + "px";
      el.addEventListener("click", function (ev) {
        ev.stopPropagation();
        if (dragged || bt.off) return;
        hideMenu();
        sendAction(key, bt.action);
      });
      menuEl.appendChild(el);
    });
  }

  function showMenu(key) {
    var b = BUILDINGS[key], n = nodes[key];
    if (!b || !n) return;
    if (!menuAnchor) {
      menuAnchor = document.createElement("div");
      menuAnchor.className = "anchor";
      labelLayer.appendChild(menuAnchor);
      menuEl = document.createElement("div");
      menuEl.className = "action-menu";
      menuAnchor.appendChild(menuEl);
      scaledEls.push({ el: menuEl, base: "translate(-50%, 0)", origin: "50% 0" });
    }
    if (menuKey && nodes[menuKey]) (nodes[menuKey].sprite || nodes[menuKey].hit).classList.remove("selected");
    menuKey = key;
    // the bubbles open just below the building, over its name label
    menuAnchor.style.left = b.x + "px";
    menuAnchor.style.top = (b.y - 6) + "px";
    menuAnchor.style.display = "block";
    (n.sprite || n.hit).classList.add("selected");
    KEYS.forEach(function (k) { if (nodes[k] && nodes[k].pill) nodes[k].pill.classList.toggle("menu-open", k === key); });
    renderMenu();
    applyCam();
  }

  function hideMenu() {
    if (menuKey && nodes[menuKey]) (nodes[menuKey].sprite || nodes[menuKey].hit).classList.remove("selected");
    menuKey = null;
    KEYS.forEach(function (k) { if (nodes[k] && nodes[k].pill) nodes[k].pill.classList.remove("menu-open"); });
    if (menuAnchor) menuAnchor.style.display = "none";
  }
  function tapHarvest(res) {
    if (dragged) return;
    if (window.CrownfallBridge && typeof window.CrownfallBridge.onHarvestTapped === "function") {
      window.CrownfallBridge.onHarvestTapped(String(res));
    }
  }

  // ------------------------------------------------------------------ buildings

  var nodes = {};
  var scaledEls = []; // labels that keep a constant on-screen size

  function anchorAt(x, y) {
    var a = document.createElement("div");
    a.className = "anchor";
    a.style.left = x + "px";
    a.style.top = y + "px";
    labelLayer.appendChild(a);
    return a;
  }

  KEYS.forEach(function (key) {
    var b = BUILDINGS[key];
    var node = { key: key, stage: 0, sprite: null, img: null, hit: null };

    if (b.sprites) {
      var sp = document.createElement("div");
      sp.className = "sprite";
      var img = document.createElement("img");
      img.alt = "";
      img.draggable = false;
      sp.appendChild(img);
      sp.addEventListener("click", function (ev) { ev.stopPropagation(); tapBuilding(key); });
      spriteLayer.appendChild(sp);
      node.sprite = sp;
      node.img = img;
    } else {
      var hit = document.createElement("div");
      hit.className = "hit";
      var hb = b.box || [b.x - b.r, b.y - b.r * 1.3, b.r * 2, b.r * 1.6];
      hit.style.left = hb[0] + "px";
      hit.style.top = hb[1] + "px";
      hit.style.width = hb[2] + "px";
      hit.style.height = hb[3] + "px";
      if (b.box) hit.style.borderRadius = "18px";
      hit.addEventListener("click", function (ev) { ev.stopPropagation(); tapBuilding(key); });
      spriteLayer.appendChild(hit);
      node.hit = hit;
    }

    // name pill under the building
    var pa = anchorAt(b.x, b.y + 4);
    var pill = document.createElement("div");
    pill.className = "building-pill";
    var nm = document.createElement("span"); nm.className = "pill-name"; nm.textContent = b.label;
    var lv = document.createElement("span"); lv.className = "pill-level"; lv.textContent = "Lv.1";
    var up = document.createElement("span"); up.className = "pill-up-arrow"; up.textContent = "↑"; up.style.display = "none";
    var bd = document.createElement("span"); bd.className = "pill-build-icon"; bd.textContent = "⚒"; bd.style.display = "none";
    pill.appendChild(nm); pill.appendChild(lv); pill.appendChild(up); pill.appendChild(bd);
    pill.addEventListener("click", function (ev) { ev.stopPropagation(); tapBuilding(key); });
    pa.appendChild(pill);
    scaledEls.push({ el: pill, base: "translate(-50%, 0)", origin: "50% 0" });
    node.pill = pill; node.levelSpan = lv; node.upSpan = up; node.buildSpan = bd;

    // floating task bubble over the building ("Healing… 337" with a countdown)
    var topY = b.box ? b.box[1] : b.y - (b.w ? b.w[0] * 0.78 : 140);
    var ta = anchorAt(b.x, topY);
    var task = document.createElement("div");
    task.className = "task-bubble";
    task.style.display = "none";
    task.innerHTML = '<div class="task-icon"></div><div class="task-body"><div class="task-text"></div><div class="task-time"></div></div>';
    task.addEventListener("click", function (ev) {
      ev.stopPropagation();
      var d = lastData[key] || {};
      if (!dragged && d.taskAction) sendAction(key, d.taskAction);
    });
    ta.appendChild(task);
    scaledEls.push({ el: task, base: "translate(-50%, -100%)", origin: "50% 100%" });
    node.task = task;
    node.taskIcon = task.querySelector(".task-icon");
    node.taskText = task.querySelector(".task-text");
    node.taskTime = task.querySelector(".task-time");

    // resources bank themselves now, so no ready-to-collect bubbles
    if (b.plot) {
      var pa2 = anchorAt(b.x, b.y - 10);
      var pad = document.createElement("div");
      pad.className = "plot-pad locked";
      pad.innerHTML = '<div class="seal"></div><div class="cap"></div>';
      pad.addEventListener("click", function (ev) { ev.stopPropagation(); tapBuilding(key); });
      pa2.appendChild(pad);
      scaledEls.push({ el: pad, base: "translate(-50%, -100%)", origin: "50% 100%" });
      node.pad = pad;
      node.padSeal = pad.querySelector(".seal");
      node.padCap = pad.querySelector(".cap");
      if (node.sprite) node.sprite.style.display = "none";
      pill.style.display = "none";
    }
    nodes[key] = node;
  });

  // ------------------------------------------------------------------ estate plots

  var LOCK_SVG = '<svg viewBox="0 0 40 40"><path d="M13 18v-5a7 7 0 0 1 14 0v5" fill="none" stroke="#c9c2b4" stroke-width="3.2"/>' +
    '<rect x="9" y="17" width="22" height="17" rx="3" fill="#b89458" stroke="#4a2e12" stroke-width="1.5"/>' +
    '<circle cx="20" cy="24.5" r="2.6" fill="#3b2508"/><path d="M20 26v4" stroke="#3b2508" stroke-width="2.2"/></svg>';

  function plotBuilt(key) {
    var d = lastData[key] || {};
    return (Number(d.level) || 0) >= 1 || Boolean(d.isUpgrading);
  }

  function setPad(key, d) {
    var pad = (nodes[key] || {}).pad;
    if (!pad) return;
    var seal = pad.querySelector(".seal"), cap = pad.querySelector(".cap");
    var locked = Boolean(d.locked);
    pad.classList.toggle("locked", locked);
    pad.classList.toggle("open", !locked && Boolean(d.canUpgrade));
    pad.classList.toggle("poor", !locked && !d.canUpgrade);
    var icon = locked ? "LOCK" : "UPGRADE";
    if (seal.dataset.icon !== icon) { seal.innerHTML = locked ? LOCK_SVG : ICONS.UPGRADE; seal.dataset.icon = icon; }
    cap.innerHTML = locked ? "Castle <b>" + (Number(d.unlockAt) || "?") + "</b>" : "Build <b>" + BUILDINGS[key].label + "</b>";
  }

  function toast(x, y, text) {
    var a = anchorAt(x, y);
    var t = document.createElement("div");
    t.className = "toast";
    t.textContent = text;
    t.style.transformOrigin = "50% 100%";
    t.style.transform = "translate(-50%, -100%) scale(" + (1 / cam.z).toFixed(4) + ")";
    a.appendChild(t);
    setTimeout(function () { if (a.parentNode) a.parentNode.removeChild(a); }, 1900);
  }

  function tapEmptyPlot(key) {
    var b = BUILDINGS[key], d = lastData[key] || {};
    hideMenu();
    if (d.locked || !lastData[key]) {
      toast(b.x, b.y - 70, b.label + " opens at Castle Lv " + (d.unlockAt || PLOT_UNLOCK[b.plot.n]));
      return;
    }
    if (!d.canUpgrade && d.blocker) toast(b.x, b.y - 70, d.blocker);
    sendAction(key, d.canUpgrade ? "UPGRADE" : "INFO");
  }

  function setStage(key, stage) {
    var b = BUILDINGS[key], n = nodes[key];
    if (!b.sprites || n.stage === stage) return;
    var idx = Math.max(0, Math.min(b.sprites.length - 1, stage - 1));
    var w = b.w[idx];
    n.img.onload = function () {
      var h = w * (n.img.naturalHeight / n.img.naturalWidth);
      n.sprite.style.left = (b.x - w / 2) + "px";
      n.sprite.style.top = (b.y - h) + "px";
      n.sprite.style.width = w + "px";
      n.peakY = b.y - h;
      (n.smokeEls || []).forEach(function (el) { if (el.parentNode) el.parentNode.removeChild(el); });
      n.smokeEls = [];
      var sm = b.smoke && b.smoke[idx];
      if (sm) sm.forEach(function (f, si) {
        for (var k = 0; k < 3; k++) {
          n.smokeEls.push(fx("smoke chimney", b.x - w / 2 + f[0] * w - 12, b.y - h + f[1] * h - 14,
            { "animation-delay": (-(k * 2.3 + si * 0.8)) + "s" }));
        }
      });
      if (n.buildFx) { setConstruction(key, false); setConstruction(key, true); }   // resize scaffolding to the new picture
    };
    n.img.src = ASSET + b.sprites[idx];
    n.stage = stage;
  }

  function stageFor(level) {
    var l = Math.max(1, Number(level) || 1);
    if (l >= 15) return 4;
    if (l >= 10) return 3;
    if (l >= 5) return 2;
    return 1;
  }

  KEYS.forEach(function (k) { setStage(k, 1); });
  KEYS.forEach(function (k) { var b = BUILDINGS[k]; if (b.plot) setPad(k, { locked: true, unlockAt: PLOT_UNLOCK[b.plot.n] }); });

  // ------------------------------------------------------------------ construction
  // While a building upgrades: animated scaffolding with billowing dust; when it finishes, a dust burst.

  // The scaffold animation: a 512x288 clip whose scaffold spans 19%..79% across and stands on 92% down.
  function scaffoldBox(key, b, n) {
    var w = parseFloat(n.sprite && n.sprite.style.width) || (b.r || 80) * 2;
    var cx = b.x, base = b.y, sw = w * 1.08;
    if (b.scaffold) { cx = b.scaffold[0]; base = b.scaffold[1]; sw = b.scaffold[2]; }
    var fw = sw / 0.6, fh = fw * 288 / 512;
    return { left: cx - fw * 0.49, top: base + sw * 0.04 - fh * 0.924, w: fw, h: fh };
  }

  function placeBox(el, box) {
    el.style.left = box.left + "px";
    el.style.top = box.top + "px";
    el.style.width = box.w + "px";
    el.style.height = box.h + "px";
  }

  function setConstruction(key, on) {
    var b = BUILDINGS[key], n = nodes[key];
    if (!n) return;
    if (!on) {
      (n.buildFx || []).forEach(function (el) { if (el.parentNode) el.parentNode.removeChild(el); });
      n.buildFx = null;
      return;
    }
    if (n.buildFx) return;
    var sc = document.createElement("img");
    sc.className = "scaffold";
    sc.alt = "";
    sc.src = ASSET + "scaffold_loop.webp";
    placeBox(sc, scaffoldBox(key, b, n));
    fxLayer.appendChild(sc);
    n.buildFx = [sc];
  }

  // Upgrade finished: the scaffold shakes apart in a burst of dust and the new building shows through.
  function playBuildBurst(key) {
    var b = BUILDINGS[key], n = nodes[key];
    if (!n) return;
    var box = scaffoldBox(key, b, n);
    setConstruction(key, false);
    var burst = document.createElement("img");
    burst.className = "scaffold";
    burst.alt = "";
    burst.src = ASSET + "scaffold_burst.webp?t=" + Date.now();   // fresh copy so the clip plays from the start
    placeBox(burst, box);
    fxLayer.appendChild(burst);
    setTimeout(function () { burst.classList.add("fade-out"); }, 1700);
    setTimeout(function () { if (burst.parentNode) burst.parentNode.removeChild(burst); }, 2450);
  }


  // ------------------------------------------------------------------ ambient life

  function fx(cls, x, y, style) {
    var d = document.createElement("div");
    d.className = cls;
    d.style.left = x + "px";
    d.style.top = y + "px";
    if (style) Object.keys(style).forEach(function (k) { d.style.setProperty(k, style[k]); });
    fxLayer.appendChild(d);
    return d;
  }

  // town effects are placed in painting pixels
  function fxt(cls, x, y, style) { return fx(cls, x + OFF, y + OFF, style); }

  // lava glow: west lava field, the north-east river and the volcano craters
  [[120, 940, 220], [260, 800, 200], [420, 720, 180], [80, 1060, 160], [500, 640, 150], [180, 680, 160],
   [1120, 400, 170], [1300, 300, 170], [1480, 200, 160], [1640, 90, 150], [980, 470, 150],
   [260, 330, 120], [430, 190, 110], [1010, 110, 110], [1150, 120, 90]].forEach(function (p, i) {
    fxt("glow", p[0] - p[2] / 2, p[1] - p[2] / 2, {
      width: p[2] + "px", height: p[2] + "px", "animation-delay": (i * 0.37) + "s"
    });
  });
  // embers drifting up from the lava
  for (var e = 0; e < 40; e++) {
    var lavaPts = [[120, 940], [260, 800], [420, 720], [500, 640], [1120, 400], [1300, 300], [1480, 200]];
    var lp = lavaPts[e % lavaPts.length];
    fxt("ember", lp[0] + Math.sin(e * 3.1) * 70, lp[1] + Math.cos(e * 2.3) * 40, {
      "--dx": (Math.sin(e) * 24).toFixed(0) + "px",
      "animation-duration": (2.2 + (e % 5) * 0.5) + "s",
      "animation-delay": (-(e * 0.41) % 3) + "s"
    });
  }
  // volcano smoke
  [[260, 320], [430, 180], [1010, 100], [1150, 110], [130, 600]].forEach(function (v, vi) {
    for (var s2 = 0; s2 < 4; s2++) {
      fxt("smoke", v[0] - 17, v[1] - 13, { "animation-delay": (-(s2 * 1.75 + vi * 0.9)) + "s" });
    }
  });
  // a few village hearths
  [[330, 1380], [1700, 1050], [560, 1640]].forEach(function (v, vi) {
    for (var k = 0; k < 3; k++) fxt("smoke chimney", v[0] - 12, v[1] - 14, { "animation-delay": (-(k * 2.3 + vi)) + "s" });
  });
  // drifting cloud wisps around the sky palace
  [[620, 300, 260, 80], [860, 380, 220, 70], [700, 160, 200, 60]].forEach(function (c, i) {
    fxt("wisp", c[0], c[1], { width: c[2] + "px", height: c[3] + "px", "animation-delay": (-i * 7) + "s" });
  });
  // sparkles on the rivers and lakes
  [[1760, 500], [1900, 470], [1930, 1120], [160, 1700], [300, 1760], [1700, 1780], [1820, 1860], [1100, 1990]].forEach(function (p, i) {
    fxt("sparkle", p[0], p[1], { "animation-delay": (i * 0.53) + "s" });
  });
  // a flock of birds crossing now and then
  for (var b2 = 0; b2 < 5; b2++) {
    fx("bird", -60 - b2 * 22, 1500 + b2 * 12, { "animation-duration": "30s", "animation-delay": (-(b2 * 0.6)) + "s" });
  }
  // estate ring: sparkles on the rivers, smoke from the camp fires and the drill yard
  [[1590, 2700], [1620, 2880], [2700, 1745], [2900, 1720], [380, 2170], [180, 2210]].forEach(function (p, i) {
    fx("sparkle", p[0], p[1], { "animation-delay": (i * 0.61) + "s" });
  });
  [[150, 2620], [420, 2980], [2650, 2950]].forEach(function (v, vi) {
    for (var k = 0; k < 3; k++) fx("smoke chimney", v[0] - 12, v[1] - 14, { "animation-delay": (-(k * 2.3 + vi * 1.3)) + "s" });
  });
  // district banners
  DISTRICTS.forEach(function (dd) {
    var a = anchorAt(dd[1], dd[2]);
    var el = document.createElement("div");
    el.className = "district";
    el.textContent = dd[0];
    a.appendChild(el);
    scaledEls.push({ el: el, base: "translate(-50%, -50%)", origin: "50% 50%" });
  });

  // flickering fire on the keep's summit braziers (shown at its final stage)
  var keepFlames = [];
  function updateKeepFlames(stage) {
    keepFlames.forEach(function (f) { if (f.parentNode) f.parentNode.removeChild(f); });
    keepFlames = [];
    if (stage < 4) return;
    var b = BUILDINGS.KEEP, n = nodes.KEEP;
    var w = b.w[3];
    var ratio = n.img.naturalWidth ? n.img.naturalHeight / n.img.naturalWidth : 0.99;
    var h = w * ratio;
    b.flames.forEach(function (f, i) {
      keepFlames.push(fx("flame-glow", b.x - w / 2 + f[0] * w - 8, b.y - h + f[1] * h - 8, { "animation-delay": (i * 0.07) + "s" }));
    });
  }

  // ------------------------------------------------------------------ camera (pan / pinch / zoom)

  var cam = { z: 1, tx: 0, ty: 0 };
  var minZ = 1, maxZ = 3;
  var target = null; // smooth zoom target
  var DEFAULT_FOCUS = { x: 1000 + OFF, y: 920 + OFF };

  function screenSize() { return { w: viewport.clientWidth || window.innerWidth, h: viewport.clientHeight || window.innerHeight }; }

  function clampCam() {
    var s = screenSize();
    var ww = W * cam.z, hh = H * cam.z;
    cam.tx = ww <= s.w ? (s.w - ww) / 2 : Math.min(0, Math.max(s.w - ww, cam.tx));
    cam.ty = hh <= s.h ? (s.h - hh) / 2 : Math.min(0, Math.max(s.h - hh, cam.ty));
  }

  function applyCam() {
    clampCam();
    world.style.transform = "translate(" + cam.tx.toFixed(2) + "px," + cam.ty.toFixed(2) + "px) scale(" + cam.z.toFixed(4) + ")";
    var inv = 1 / cam.z;
    for (var i = 0; i < scaledEls.length; i++) {
      var s = scaledEls[i];
      s.el.style.transformOrigin = s.origin;
      s.el.style.transform = s.base + " scale(" + inv.toFixed(4) + ")";
    }
  }

  function zoomAround(newZ, sx, sy) {
    newZ = Math.max(minZ, Math.min(maxZ, newZ));
    var wx = (sx - cam.tx) / cam.z, wy = (sy - cam.ty) / cam.z;
    cam.z = newZ;
    cam.tx = sx - wx * cam.z;
    cam.ty = sy - wy * cam.z;
    applyCam();
  }

  function focusOn(x, y, z) {
    var s = screenSize();
    cam.z = z;
    cam.tx = s.w / 2 - x * z;
    cam.ty = s.h / 2 - y * z;
    applyCam();
  }

  function resetLimits() {
    var s = screenSize();
    minZ = Math.max(s.w / W, s.h / H);
    maxZ = Math.max(s.w / TOWN, s.h / TOWN) * 4;   // same close-up as before the estate grew
  }

  function recenter() {
    resetLimits();
    var s = screenSize();
    focusOn(DEFAULT_FOCUS.x, DEFAULT_FOCUS.y, Math.max(s.w / TOWN, s.h / TOWN) * 1.25);   // opens on the town
  }

  var pointers = {};
  var lastPinch = null;
  var vel = { x: 0, y: 0 };
  var downAt = null;

  viewport.addEventListener("pointerdown", function (ev) {
    pointers[ev.pointerId] = { x: ev.clientX, y: ev.clientY };
    if (Object.keys(pointers).length === 1) {
      downAt = { x: ev.clientX, y: ev.clientY };
      dragged = false;
      vel.x = vel.y = 0;
    }
    target = null;
  });

  viewport.addEventListener("pointermove", function (ev) {
    var p = pointers[ev.pointerId];
    if (!p) return;
    var ids = Object.keys(pointers);
    if (ids.length === 1) {
      var dx = ev.clientX - p.x, dy = ev.clientY - p.y;
      if (downAt && Math.abs(ev.clientX - downAt.x) + Math.abs(ev.clientY - downAt.y) > 8) dragged = true;
      cam.tx += dx;
      cam.ty += dy;
      vel.x = dx; vel.y = dy;
      applyCam();
    } else if (ids.length >= 2) {
      dragged = true;
      p.x = ev.clientX; p.y = ev.clientY;
      var a = pointers[ids[0]], b = pointers[ids[1]];
      var dist = Math.hypot(a.x - b.x, a.y - b.y);
      var mx = (a.x + b.x) / 2, my = (a.y + b.y) / 2;
      if (lastPinch) {
        cam.tx += mx - lastPinch.mx;
        cam.ty += my - lastPinch.my;
        zoomAround(cam.z * (dist / lastPinch.dist), mx, my);
      }
      lastPinch = { dist: dist, mx: mx, my: my };
      return;
    }
    p.x = ev.clientX; p.y = ev.clientY;
  });

  function endPointer(ev) {
    delete pointers[ev.pointerId];
    if (Object.keys(pointers).length < 2) lastPinch = null;
    // keep `dragged` set until the click that follows a drag has been ignored
    if (dragged) setTimeout(function () { dragged = false; }, 60);
  }
  viewport.addEventListener("pointerup", endPointer);
  viewport.addEventListener("click", function () { if (!dragged) hideMenu(); });
  viewport.addEventListener("pointercancel", endPointer);
  viewport.addEventListener("wheel", function (ev) {
    ev.preventDefault();
    zoomAround(cam.z * (ev.deltaY < 0 ? 1.12 : 0.89), ev.clientX, ev.clientY);
  }, { passive: false });

  function tick() {
    if (!Object.keys(pointers).length) {
      if (Math.abs(vel.x) + Math.abs(vel.y) > 0.2) {
        cam.tx += vel.x; cam.ty += vel.y;
        vel.x *= 0.9; vel.y *= 0.9;
        applyCam();
      }
      if (target) {
        var s = screenSize();
        var nz = cam.z + (target.z - cam.z) * 0.2;
        zoomAround(nz, s.w / 2, s.h / 2);
        if (Math.abs(target.z - cam.z) < 0.001) target = null;
      }
    }
    requestAnimationFrame(tick);
  }

  window.addEventListener("resize", function () { resetLimits(); applyCam(); });

  // ------------------------------------------------------------------ Kotlin API

  window.CrownfallDiorama = {
    updateState: function (state) {
      if (!state || typeof state !== "object") return;
      var selected = typeof state.selectedBuilding === "string" ? state.selectedBuilding : "";
      var bmap = state.buildings || {};
      KEYS.forEach(function (key) {
        var n = nodes[key], data = bmap[key];
        if (!n || !data) return;
        lastData[key] = data;
        if (BUILDINGS[key].plot) {
          var built = plotBuilt(key);
          if (n.sprite) n.sprite.style.display = built ? "" : "none";
          n.pill.style.display = built ? "" : "none";
          n.pad.style.display = built ? "none" : "";
          if (!built) { setPad(key, data); if (n.task) n.task.style.display = "none"; return; }
        }
        var isSel = selected === key || menuKey === key;
        var upg = Boolean(data.isUpgrading);
        var can = Boolean(data.canUpgrade);
        n.pill.classList.toggle("selected", isSel);
        n.pill.classList.toggle("upgrading", upg);
        n.pill.classList.toggle("upgradeable", !upg && can);
        if (upg && typeof data.countdown === "string" && data.countdown.length) {
          n.levelSpan.textContent = data.countdown;
          n.buildSpan.style.display = "inline";
          n.upSpan.style.display = "none";
        } else {
          n.levelSpan.textContent = "Lv." + (Number(data.level) || 1);
          n.buildSpan.style.display = "none";
          n.upSpan.style.display = can ? "inline-flex" : "none";
        }
        if (n.wasUpgrading && !upg && stateSeen) playBuildBurst(key);
        n.wasUpgrading = upg;
        if (upg && n.sprite && !n.img.complete) {
          n.img.addEventListener("load", function () { setConstruction(key, Boolean((lastData[key] || {}).isUpgrading)); }, { once: true });
        } else {
          setConstruction(key, upg);
        }
        if (n.sprite) {
          n.sprite.classList.toggle("selected", isSel);
          n.sprite.classList.toggle("upgrading", upg);
          var st = stageFor(data.level);
          if (st !== n.stage) {
            setStage(key, st);
            if (key === "KEEP") { if (n.img.complete) updateKeepFlames(st); else n.img.addEventListener("load", function () { updateKeepFlames(st); }, { once: true }); }
          }
        }
        if (n.hit) n.hit.classList.toggle("selected", isSel);
        if (n.task) {
          var showTask = typeof data.task === "string" && data.task.length > 0 && menuKey !== key;
          n.task.style.display = showTask ? "flex" : "none";
          if (showTask) {
            if (n.taskIcon.dataset.icon !== data.taskIcon) { n.taskIcon.innerHTML = ICONS[data.taskIcon] || ""; n.taskIcon.dataset.icon = data.taskIcon || ""; }
            n.taskText.textContent = data.task;
            n.taskTime.textContent = data.taskCountdown || "";
          }
        }
        if (n.bubble) {
          var pending = Number(data.pendingAmount) || 0;
          if (pending >= 10 && typeof data.pendingFormatted === "string") {
            n.bubbleText.textContent = "+" + data.pendingFormatted;
            n.bubble.style.display = "inline-flex";
          } else {
            n.bubble.style.display = "none";
          }
        }
      });
      if (menuKey) renderMenu();
      stateSeen = true;
    },
    hideMenu: function () { hideMenu(); },
    zoomIn: function () { target = { z: Math.min(maxZ, cam.z * 1.25) }; },
    zoomOut: function () { target = { z: Math.max(minZ, cam.z * 0.8) }; },
    recenter: function () { vel.x = vel.y = 0; target = null; recenter(); },
    showHarvestPopup: function (resourceKey, text) {
      var key = null;
      KEYS.forEach(function (k) { if (BUILDINGS[k].resource === resourceKey) key = k; });
      if (!key) return;
      var b = BUILDINGS[key];
      var a = anchorAt(b.x, b.y);
      var pop = document.createElement("div");
      pop.className = "harvest-popup";
      pop.textContent = String(text || "+0");
      pop.style.transformOrigin = "50% 100%";
      pop.style.transform = "translate(-50%, -100%) scale(" + (1 / cam.z).toFixed(4) + ")";
      a.appendChild(pop);
      setTimeout(function () { if (a.parentNode) a.parentNode.removeChild(a); }, 1300);
    }
  };

  function ready() {
    resetLimits();
    recenter();
    loader.style.opacity = "0";
    setTimeout(function () { loader.style.display = "none"; }, 450);
    requestAnimationFrame(tick);
    if (window.CrownfallBridge && typeof window.CrownfallBridge.onDioramaReady === "function") {
      window.CrownfallBridge.onDioramaReady();
    }
  }
  if (bg.complete && bg.naturalWidth) ready();
  else {
    bg.addEventListener("load", ready);
    bg.addEventListener("error", ready);
  }
})();
