import { initializeApp } from "https://www.gstatic.com/firebasejs/11.6.0/firebase-app.js";
import {
  getAuth,
  onAuthStateChanged,
  signInWithEmailAndPassword,
  createUserWithEmailAndPassword,
  signOut
} from "https://www.gstatic.com/firebasejs/11.6.0/firebase-auth.js";
import {
  getFirestore,
  collection,
  doc,
  onSnapshot,
  setDoc,
  deleteDoc,
  updateDoc,
  query,
  orderBy,
  limit
} from "https://www.gstatic.com/firebasejs/11.6.0/firebase-firestore.js";

const firebaseConfig = {
  apiKey: "AIzaSyDF75wXSH3EMWAtp3rk3q3seekrP1FItaM",
  authDomain: "applock-7e785.firebaseapp.com",
  projectId: "applock-7e785",
  storageBucket: "applock-7e785.firebasestorage.app",
  messagingSenderId: "604097260233",
  appId: "1:604097260233:android:597fffdc224eac5e5a7b18"
};

const app = initializeApp(firebaseConfig);
const auth = getAuth(app);
const db = getFirestore(app);

const CHALLENGE_LABELS = {
  MATH: "Математика",
  MEMORY: "Мемо",
  WHAT_CHANGED: "Что изменилось?",
  MUSICAL_ANIMALS: "Музыкальные зверята",
  WHAT_SOUNDED: "Что звучало?"
};

const state = {
  user: null,
  devices: [],
  selectedDeviceId: null,
  profiles: [],
  sessions: [],
  commands: [],
  activeTab: "profiles",
  statsDays: 1,
  unsubDevices: null,
  unsubProfiles: null,
  unsubSessions: null,
  unsubCommands: null,
  editingProfile: null
};

// DOM refs
const authView = document.getElementById("auth-view");
const dashboardView = document.getElementById("dashboard-view");
const authForm = document.getElementById("auth-form");
const authEmail = document.getElementById("auth-email");
const authPassword = document.getElementById("auth-password");
const authError = document.getElementById("auth-error");
const btnSignup = document.getElementById("btn-signup");
const btnSignout = document.getElementById("btn-signout");
const userEmailEl = document.getElementById("user-email");

const devicesCountEl = document.getElementById("devices-count");
const devicesListEl = document.getElementById("devices-list");
const noDeviceStateEl = document.getElementById("no-device-state");
const devicePanelEl = document.getElementById("device-panel");

const selectedDeviceIconEl = document.getElementById("selected-device-icon");
const selectedDeviceNameEl = document.getElementById("selected-device-name");
const selectedDeviceIdEl = document.getElementById("selected-device-id");
const selectedDeviceTypeEl = document.getElementById("selected-device-type");
const btnRenameDevice = document.getElementById("btn-rename-device");

const toggleLockingEl = document.getElementById("toggle-locking");
const lockStatusLabelEl = document.getElementById("lock-status-label");
const profilesListEl = document.getElementById("profiles-list");
const btnNewProfile = document.getElementById("btn-new-profile");

// Modal refs
const profileModal = document.getElementById("profile-modal");
const modalTitle = document.getElementById("modal-title");
const profileForm = document.getElementById("profile-form");
const profName = document.getElementById("prof-name");
const profMode = document.getElementById("prof-mode");
const profResetType = document.getElementById("prof-reset-type");
const profResetParamWrap = document.getElementById("prof-reset-param-wrap");
const profResetParamLabel = document.getElementById("prof-reset-param-label");
const profResetParam = document.getElementById("prof-reset-param");
const profActivate = document.getElementById("prof-activate");
const stagesContainer = document.getElementById("stages-container");

function showAuthError(msg) {
  authError.textContent = msg;
  authError.classList.remove("hidden");
}

function clearAuthError() {
  authError.classList.add("hidden");
  authError.textContent = "";
}

authForm.addEventListener("submit", async (e) => {
  e.preventDefault();
  clearAuthError();
  try {
    await signInWithEmailAndPassword(auth, authEmail.value.trim(), authPassword.value);
  } catch (err) {
    showAuthError(err.message);
  }
});

btnSignup.addEventListener("click", async () => {
  clearAuthError();
  try {
    await createUserWithEmailAndPassword(auth, authEmail.value.trim(), authPassword.value);
  } catch (err) {
    showAuthError(err.message);
  }
});

btnSignout.addEventListener("click", () => signOut(auth));

onAuthStateChanged(auth, (user) => {
  state.user = user;
  if (state.unsubDevices) { state.unsubDevices(); state.unsubDevices = null; }
  if (state.unsubProfiles) { state.unsubProfiles(); state.unsubProfiles = null; }
  if (state.unsubSessions) { state.unsubSessions(); state.unsubSessions = null; }
  if (state.unsubCommands) { state.unsubCommands(); state.unsubCommands = null; }

  if (!user) {
    authView.classList.remove("hidden");
    dashboardView.classList.add("hidden");
    state.devices = [];
    state.selectedDeviceId = null;
    state.profiles = [];
    state.sessions = [];
    state.commands = [];
    return;
  }

  authView.classList.add("hidden");
  dashboardView.classList.remove("hidden");
  userEmailEl.textContent = user.email || user.uid;
  subscribeDevices(user.uid);
});

function subscribeDevices(uid) {
  const colRef = collection(db, "users", uid, "devices");
  state.unsubDevices = onSnapshot(colRef, (snapshot) => {
    state.devices = snapshot.docs.map((d) => ({ id: d.id, ...d.data() }));
    if (state.selectedDeviceId && !state.devices.some((d) => d.id === state.selectedDeviceId)) {
      state.selectedDeviceId = null;
    }
    if (!state.selectedDeviceId && state.devices.length > 0) {
      selectDevice(state.devices[0].id);
    }
    renderDevices();
    renderSelectedDevice();
  });
}

function selectDevice(deviceId) {
  if (state.selectedDeviceId === deviceId) return;
  state.selectedDeviceId = deviceId;
  if (state.unsubProfiles) { state.unsubProfiles(); state.unsubProfiles = null; }
  if (state.unsubSessions) { state.unsubSessions(); state.unsubSessions = null; }
  if (state.unsubCommands) { state.unsubCommands(); state.unsubCommands = null; }
  state.profiles = [];
  state.sessions = [];
  state.commands = [];

  if (state.user && deviceId) {
    const profCol = collection(db, "users", state.user.uid, "devices", deviceId, "profiles");
    state.unsubProfiles = onSnapshot(profCol, (snapshot) => {
      state.profiles = snapshot.docs.map((d) => ({ id: d.id, ...d.data() }));
      renderProfiles();
    });

    const sessQuery = query(
      collection(db, "users", state.user.uid, "devices", deviceId, "sessions"),
      orderBy("startedAt", "desc"),
      limit(200)
    );
    state.unsubSessions = onSnapshot(sessQuery, (snapshot) => {
      state.sessions = snapshot.docs.map((d) => ({ id: d.id, ...d.data() }));
      renderStats();
    });

    const cmdQuery = query(
      collection(db, "users", state.user.uid, "devices", deviceId, "commands"),
      orderBy("createdAt", "desc"),
      limit(15)
    );
    state.unsubCommands = onSnapshot(cmdQuery, (snapshot) => {
      state.commands = snapshot.docs.map((d) => ({ id: d.id, ...d.data() }));
      renderRemoteCommands();
    });
  }
  renderDevices();
  renderSelectedDevice();
}

function renderDevices() {
  devicesCountEl.textContent = String(state.devices.length);
  devicesListEl.innerHTML = "";
  state.devices.forEach((dev) => {
    const item = document.createElement("div");
    item.className = `device-item ${dev.id === state.selectedDeviceId ? "selected" : ""}`;
    const icon = dev.deviceType === "tablet" ? "📲" : "📱";
    const lockOn = dev.lockingEnabled !== false;
    item.innerHTML = `
      <div class="row center gap-sm" style="min-width:0;">
        <span>${icon}</span>
        <div style="min-width:0;">
          <div style="font-weight:600; white-space:nowrap; overflow:hidden; text-overflow:ellipsis;">
            ${escapeHtml(dev.deviceName || dev.id)}
          </div>
          <div class="muted small">${dev.deviceType === "tablet" ? "Планшет" : "Телефон"}</div>
        </div>
      </div>
      <span class="status-dot ${lockOn ? "on" : "off"}" title="${lockOn ? "Блокировка включена" : "Блокировка выключена"}"></span>
    `;
    item.addEventListener("click", () => selectDevice(dev.id));
    devicesListEl.appendChild(item);
  });
}

function renderSelectedDevice() {
  const dev = state.devices.find((d) => d.id === state.selectedDeviceId);
  if (!dev) {
    noDeviceStateEl.classList.remove("hidden");
    devicePanelEl.classList.add("hidden");
    return;
  }
  noDeviceStateEl.classList.add("hidden");
  devicePanelEl.classList.remove("hidden");

  selectedDeviceIconEl.textContent = dev.deviceType === "tablet" ? "📲" : "📱";
  selectedDeviceNameEl.textContent = dev.deviceName || dev.id;
  selectedDeviceIdEl.textContent = dev.id;
  selectedDeviceTypeEl.textContent = dev.deviceType === "tablet" ? "Планшет" : "Телефон";

  const lockOn = dev.lockingEnabled !== false;
  toggleLockingEl.checked = lockOn;
  lockStatusLabelEl.textContent = lockOn ? "Блокировка включена" : "Блокировка выключена";
  lockStatusLabelEl.style.color = lockOn ? "var(--success)" : "var(--danger)";

  renderProfiles();
}

toggleLockingEl.addEventListener("change", async () => {
  if (!state.user || !state.selectedDeviceId) return;
  const enabled = toggleLockingEl.checked;
  await updateDoc(doc(db, "users", state.user.uid, "devices", state.selectedDeviceId), {
    lockingEnabled: enabled,
    updatedAt: Date.now(),
    updatedBy: "web"
  });
});

btnRenameDevice.addEventListener("click", async () => {
  const dev = state.devices.find((d) => d.id === state.selectedDeviceId);
  if (!dev || !state.user) return;
  const next = prompt("Новое имя устройства:", dev.deviceName || dev.id);
  if (!next || !next.trim()) return;
  await updateDoc(doc(db, "users", state.user.uid, "devices", dev.id), {
    deviceName: next.trim(),
    updatedAt: Date.now(),
    updatedBy: "web"
  });
});

function renderProfiles() {
  const dev = state.devices.find((d) => d.id === state.selectedDeviceId);
  const activeId = dev?.activeProfileId;
  profilesListEl.innerHTML = "";

  const sorted = [...state.profiles].sort((a, b) => {
    if (a.id === activeId) return -1;
    if (b.id === activeId) return 1;
    return (b.updatedAtMillis || 0) - (a.updatedAtMillis || 0);
  });

  sorted.forEach((profile) => {
    const isActive = profile.id === activeId;
    const card = document.createElement("div");
    card.className = `profile-card ${isActive ? "active" : ""}`;

    const stagesHtml = (profile.stages || [])
      .slice()
      .sort((a, b) => (a.orderIndex || 0) - (b.orderIndex || 0))
      .map((s, idx) => {
        const rep = s.repeatCount < 0 ? "∞" : `${s.repeatCount}×`;
        const game = formatSelector(s.gameSelector);
        return `<div class="stage-pill">${idx + 1}. ${s.intervalMinutes} мин • ${rep} • ${escapeHtml(game)}</div>`;
      })
      .join("");

    card.innerHTML = `
      <div class="row between center gap-sm">
        <div>
          <strong>${escapeHtml(profile.name || "Профиль")}</strong>
          <div class="muted small">${profile.mode === "SCENARIO" ? "Сценарий" : "Простой"} • ${formatReset(profile.resetPolicy)}</div>
        </div>
        ${isActive ? '<span class="badge badge-active">Активный</span>' : ""}
      </div>
      <div class="stack" style="gap:6px;">${stagesHtml || '<span class="muted small">Нет шагов</span>'}</div>
      <div class="row gap-sm wrap" style="margin-top:auto;">
        ${!isActive ? `<button class="btn btn-primary btn-sm btn-activate">Сделать активным</button>` : ""}
        <button class="btn btn-secondary btn-sm btn-edit">Изменить</button>
        ${!isActive ? `<button class="btn btn-danger btn-sm btn-delete">Удалить</button>` : ""}
      </div>
    `;

    card.querySelector(".btn-edit").addEventListener("click", () => openProfileModal(profile));
    const activateBtn = card.querySelector(".btn-activate");
    if (activateBtn) {
      activateBtn.addEventListener("click", () => activateProfile(profile.id));
    }
    const deleteBtn = card.querySelector(".btn-delete");
    if (deleteBtn) {
      deleteBtn.addEventListener("click", () => deleteProfile(profile.id));
    }
    profilesListEl.appendChild(card);
  });
}

async function activateProfile(profileId) {
  if (!state.user || !state.selectedDeviceId) return;
  await updateDoc(doc(db, "users", state.user.uid, "devices", state.selectedDeviceId), {
    activeProfileId: profileId,
    updatedAt: Date.now(),
    updatedBy: "web"
  });
}

async function deleteProfile(profileId) {
  if (!state.user || !state.selectedDeviceId) return;
  if (!confirm("Удалить этот профиль?")) return;
  await deleteDoc(doc(db, "users", state.user.uid, "devices", state.selectedDeviceId, "profiles", profileId));
}

// Presets
document.querySelectorAll(".preset-btn").forEach((btn) => {
  btn.addEventListener("click", () => {
    const id = crypto.randomUUID();
    const now = Date.now();
    const key = btn.dataset.preset;
    let preset;
    if (key === "classic") {
      preset = {
        id,
        name: "Классический (15 мин)",
        mode: "SIMPLE",
        finalAction: "PARENT_LOCK",
        resetPolicy: { type: "daily", resetHour: 0 },
        stages: [{ id: `${id}_0`, orderIndex: 0, intervalMinutes: 15, repeatCount: -1, gameSelector: { type: "fixed", challengeType: "MATH" } }],
        createdAtMillis: now,
        updatedAtMillis: now
      };
    } else if (key === "softStart") {
      preset = {
        id,
        name: "Мягкий старт",
        mode: "SCENARIO",
        finalAction: "PARENT_LOCK",
        resetPolicy: { type: "daily", resetHour: 0 },
        stages: [
          { id: `${id}_0`, orderIndex: 0, intervalMinutes: 15, repeatCount: 1, gameSelector: { type: "fixed", challengeType: "MEMORY" } },
          { id: `${id}_1`, orderIndex: 1, intervalMinutes: 10, repeatCount: 1, gameSelector: { type: "weighted", weights: { MEMORY: 50, MATH: 50 } } },
          { id: `${id}_2`, orderIndex: 2, intervalMinutes: 3, repeatCount: 5, gameSelector: { type: "fixed", challengeType: "MATH" } }
        ],
        createdAtMillis: now,
        updatedAtMillis: now
      };
    } else {
      preset = {
        id,
        name: "Убывающий интервал",
        mode: "SCENARIO",
        finalAction: "PARENT_LOCK",
        resetPolicy: { type: "daily", resetHour: 0 },
        stages: [
          { id: `${id}_0`, orderIndex: 0, intervalMinutes: 10, repeatCount: 1, gameSelector: { type: "fixed", challengeType: "MEMORY" } },
          { id: `${id}_1`, orderIndex: 1, intervalMinutes: 7, repeatCount: 1, gameSelector: { type: "weighted", weights: { MEMORY: 50, MATH: 50 } } },
          { id: `${id}_2`, orderIndex: 2, intervalMinutes: 5, repeatCount: 2, gameSelector: { type: "fixed", challengeType: "MATH" } }
        ],
        createdAtMillis: now,
        updatedAtMillis: now
      };
    }
    openProfileModal(preset, true);
  });
});

btnNewProfile.addEventListener("click", () => {
  const id = crypto.randomUUID();
  const now = Date.now();
  openProfileModal({
    id,
    name: "Новый профиль",
    mode: "SIMPLE",
    finalAction: "PARENT_LOCK",
    resetPolicy: { type: "daily", resetHour: 0 },
    stages: [
      { id: `${id}_0`, orderIndex: 0, intervalMinutes: 15, repeatCount: -1, gameSelector: { type: "fixed", challengeType: "MATH" } }
    ],
    createdAtMillis: now,
    updatedAtMillis: now
  }, true);
});

// Modal Editor
function openProfileModal(profile, isNew = false) {
  const dev = state.devices.find((d) => d.id === state.selectedDeviceId);
  state.editingProfile = JSON.parse(JSON.stringify(profile));
  modalTitle.textContent = isNew ? "Новый профиль" : "Редактирование профиля";
  profName.value = state.editingProfile.name || "";
  profMode.value = state.editingProfile.mode || "SIMPLE";

  const rp = state.editingProfile.resetPolicy || { type: "daily", resetHour: 0 };
  profResetType.value = rp.type || "daily";
  updateResetParamVisibility(rp);
  profActivate.checked = !isNew && dev?.activeProfileId === profile.id;

  renderStagesEditor();
  profileModal.classList.remove("hidden");
}

function updateResetParamVisibility(rp) {
  const type = profResetType.value;
  if (type === "manual") {
    profResetParamWrap.classList.add("hidden");
  } else if (type === "cooldown") {
    profResetParamWrap.classList.remove("hidden");
    profResetParamLabel.textContent = "Перерыв (минут)";
    profResetParam.min = "1";
    profResetParam.max = "240";
    profResetParam.value = String(rp?.breakMinutes ?? 15);
  } else {
    profResetParamWrap.classList.remove("hidden");
    profResetParamLabel.textContent = "Час сброса (0–23)";
    profResetParam.min = "0";
    profResetParam.max = "23";
    profResetParam.value = String(rp?.resetHour ?? 0);
  }
}

profResetType.addEventListener("change", () => updateResetParamVisibility(null));

function renderStagesEditor() {
  stagesContainer.innerHTML = "";
  const stages = state.editingProfile.stages || [];
  stages.forEach((stage, idx) => {
    const card = document.createElement("div");
    card.className = "stage-editor-card";
    const selectorType = stage.gameSelector?.type === "weighted" ? "weighted" : "fixed";
    const fixedType = stage.gameSelector?.challengeType || "MATH";
    const weights = stage.gameSelector?.weights || { MATH: 50, MEMORY: 50 };

    const gameOptions = Object.entries(CHALLENGE_LABELS)
      .map(([k, label]) => `<option value="${k}" ${fixedType === k ? "selected" : ""}>${label}</option>`)
      .join("");

    const weightsHtml = Object.entries(CHALLENGE_LABELS)
      .map(([k, label]) => `
        <label class="field">
          <span class="small">${label} (%)</span>
          <input type="number" class="stage-weight" data-game="${k}" min="0" max="100" value="${weights[k] || 0}" />
        </label>
      `)
      .join("");

    card.innerHTML = `
      <div class="row between center">
        <strong>Шаг ${idx + 1}</strong>
        <button type="button" class="btn btn-danger btn-xs btn-remove-stage" ${stages.length <= 1 ? "disabled" : ""}>Удалить</button>
      </div>
      <div class="grid-2">
        <label class="field">
          <span>Интервал (мин, 1–120)</span>
          <input type="number" class="stage-interval" min="1" max="120" value="${stage.intervalMinutes || 15}" />
        </label>
        <label class="field">
          <span>Повторов (−1 = бесконечно)</span>
          <input type="number" class="stage-repeat" min="-1" max="50" value="${stage.repeatCount ?? 1}" />
        </label>
      </div>
      <div class="grid-2">
        <label class="field">
          <span>Выбор игры</span>
          <select class="stage-selector-type">
            <option value="fixed" ${selectorType === "fixed" ? "selected" : ""}>Одна игра</option>
            <option value="weighted" ${selectorType === "weighted" ? "selected" : ""}>Случайно с весами</option>
          </select>
        </label>
        <label class="field stage-fixed-wrap ${selectorType === "weighted" ? "hidden" : ""}">
          <span>Игра</span>
          <select class="stage-fixed-game">${gameOptions}</select>
        </label>
      </div>
      <div class="weights-grid stage-weights-wrap ${selectorType === "fixed" ? "hidden" : ""}">
        ${weightsHtml}
      </div>
    `;

    const selTypeEl = card.querySelector(".stage-selector-type");
    const fixedWrap = card.querySelector(".stage-fixed-wrap");
    const weightsWrap = card.querySelector(".stage-weights-wrap");
    selTypeEl.addEventListener("change", () => {
      if (selTypeEl.value === "weighted") {
        fixedWrap.classList.add("hidden");
        weightsWrap.classList.remove("hidden");
      } else {
        fixedWrap.classList.remove("hidden");
        weightsWrap.classList.add("hidden");
      }
    });

    card.querySelector(".btn-remove-stage").addEventListener("click", () => {
      syncStagesFromDom();
      state.editingProfile.stages.splice(idx, 1);
      renderStagesEditor();
    });

    stagesContainer.appendChild(card);
  });
}

function syncStagesFromDom() {
  const cards = [...stagesContainer.querySelectorAll(".stage-editor-card")];
  state.editingProfile.stages = cards.map((card, idx) => {
    const prev = state.editingProfile.stages[idx] || {};
    const interval = Math.min(120, Math.max(1, parseInt(card.querySelector(".stage-interval").value, 10) || 15));
    const rawRepeat = parseInt(card.querySelector(".stage-repeat").value, 10);
    const repeatCount = isNaN(rawRepeat) || rawRepeat <= 0 ? -1 : rawRepeat;
    const selectorType = card.querySelector(".stage-selector-type").value;
    let gameSelector;
    if (selectorType === "weighted") {
      const weights = {};
      card.querySelectorAll(".stage-weight").forEach((inp) => {
        const val = parseInt(inp.value, 10) || 0;
        if (val > 0) weights[inp.dataset.game] = val;
      });
      gameSelector = Object.keys(weights).length > 0
        ? { type: "weighted", weights }
        : { type: "fixed", challengeType: "MATH" };
    } else {
      gameSelector = { type: "fixed", challengeType: card.querySelector(".stage-fixed-game").value };
    }
    return {
      id: prev.id || `${state.editingProfile.id}_stage_${idx}`,
      orderIndex: idx,
      intervalMinutes: interval,
      repeatCount,
      gameSelector
    };
  });
}

document.getElementById("btn-add-stage").addEventListener("click", () => {
  syncStagesFromDom();
  const idx = state.editingProfile.stages.length;
  state.editingProfile.stages.push({
    id: `${state.editingProfile.id}_stage_${idx}_${Date.now()}`,
    orderIndex: idx,
    intervalMinutes: 10,
    repeatCount: 1,
    gameSelector: { type: "fixed", challengeType: "MATH" }
  });
  renderStagesEditor();
});

function closeModal() {
  profileModal.classList.add("hidden");
  state.editingProfile = null;
}

document.getElementById("btn-close-modal").addEventListener("click", closeModal);
document.getElementById("btn-cancel-modal").addEventListener("click", closeModal);
profileModal.querySelector(".modal-backdrop").addEventListener("click", closeModal);

profileForm.addEventListener("submit", async (e) => {
  e.preventDefault();
  if (!state.user || !state.selectedDeviceId || !state.editingProfile) return;

  syncStagesFromDom();
  const rpType = profResetType.value;
  let resetPolicy;
  if (rpType === "manual") {
    resetPolicy = { type: "manual" };
  } else if (rpType === "cooldown") {
    resetPolicy = { type: "cooldown", breakMinutes: Math.min(240, Math.max(1, parseInt(profResetParam.value, 10) || 15)) };
  } else {
    resetPolicy = { type: "daily", resetHour: Math.min(23, Math.max(0, parseInt(profResetParam.value, 10) || 0)) };
  }

  const now = Date.now();
  const payload = {
    id: state.editingProfile.id,
    name: profName.value.trim() || "Профиль",
    mode: profMode.value,
    finalAction: "PARENT_LOCK",
    resetPolicy,
    stages: state.editingProfile.stages,
    createdAtMillis: state.editingProfile.createdAtMillis || now,
    updatedAtMillis: now
  };

  await setDoc(
    doc(db, "users", state.user.uid, "devices", state.selectedDeviceId, "profiles", payload.id),
    payload
  );

  if (profActivate.checked) {
    await updateDoc(doc(db, "users", state.user.uid, "devices", state.selectedDeviceId), {
      activeProfileId: payload.id,
      updatedAt: now,
      updatedBy: "web"
    });
  }
  closeModal();
});

function formatSelector(sel) {
  if (!sel) return CHALLENGE_LABELS.MATH;
  if (sel.type === "weighted" && sel.weights) {
    return Object.entries(sel.weights)
      .map(([k, v]) => `${CHALLENGE_LABELS[k] || k} ${v}%`)
      .join(" / ");
  }
  return CHALLENGE_LABELS[sel.challengeType] || sel.challengeType || CHALLENGE_LABELS.MATH;
}

function formatReset(rp) {
  if (!rp) return "Сброс в 00:00";
  if (rp.type === "manual") return "Сброс вручную";
  if (rp.type === "cooldown") return `Перерыв ${rp.breakMinutes} мин`;
  return `Сброс в ${String(rp.resetHour ?? 0).padStart(2, "0")}:00`;
}

function escapeHtml(str) {
  return String(str)
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}

// Sub-tabs & Statistics
const tabProfilesEl = document.getElementById("tab-profiles");
const tabRemoteEl = document.getElementById("tab-remote");
const tabStatsEl = document.getElementById("tab-stats");

document.querySelectorAll(".tab-btn").forEach((btn) => {
  btn.addEventListener("click", () => {
    state.activeTab = btn.dataset.tab;
    document.querySelectorAll(".tab-btn").forEach((b) => b.classList.toggle("active", b === btn));
    tabProfilesEl.classList.toggle("hidden", state.activeTab !== "profiles");
    tabRemoteEl.classList.toggle("hidden", state.activeTab !== "remote");
    tabStatsEl.classList.toggle("hidden", state.activeTab !== "stats");
    if (state.activeTab === "stats") {
      renderStats();
    } else if (state.activeTab === "remote") {
      renderRemoteCommands();
    }
  });
});

document.querySelectorAll(".period-btn").forEach((btn) => {
  btn.addEventListener("click", () => {
    state.statsDays = parseInt(btn.dataset.days, 10) || 0;
    document.querySelectorAll(".period-btn").forEach((b) => b.classList.toggle("active", b === btn));
    renderStats();
  });
});

function renderStats() {
  const summaryEl = document.getElementById("stats-summary");
  const byGameEl = document.getElementById("stats-by-game");
  const byAppEl = document.getElementById("stats-by-app");
  const listEl = document.getElementById("stats-sessions-list");
  if (!summaryEl) return;

  const now = Date.now();
  const cutoff = state.statsDays > 0
    ? (state.statsDays === 1
      ? new Date().setHours(0, 0, 0, 0)
      : now - state.statsDays * 24 * 60 * 60 * 1000)
    : 0;

  const filtered = state.sessions.filter((s) => (s.startedAt || 0) >= cutoff);
  const total = filtered.length;
  const unlocked = filtered.filter((s) => s.isUnlocked !== false).length;
  const successRate = total > 0 ? Math.round((unlocked / total) * 100) : 0;
  const totalMs = filtered.reduce((acc, s) => acc + Math.max(0, s.durationMs || 0), 0);
  const mathSolved = filtered.reduce((acc, s) => acc + (s.mathSolvedCount || 0), 0);
  const mathErrors = filtered.reduce((acc, s) => acc + (s.mathErrorsCount || 0), 0);

  summaryEl.innerHTML = `
    <div class="stat-card">
      <div class="muted small">Всего заданий</div>
      <div class="stat-value">${total}</div>
    </div>
    <div class="stat-card">
      <div class="muted small">Разблокировано</div>
      <div class="stat-value" style="color:var(--success);">${unlocked} (${successRate}%)</div>
    </div>
    <div class="stat-card">
      <div class="muted small">Время в заданиях</div>
      <div class="stat-value">${formatDuration(totalMs)}</div>
    </div>
    <div class="stat-card">
      <div class="muted small">Математика (решено / ошибок)</div>
      <div class="stat-value">${mathSolved} / ${mathErrors}</div>
    </div>
  `;

  // By game
  const gameCounts = {};
  filtered.forEach((s) => {
    const key = s.challengeType || "MATH";
    gameCounts[key] = (gameCounts[key] || 0) + 1;
  });
  const gameEntries = Object.entries(gameCounts).sort((a, b) => b[1] - a[1]);
  byGameEl.innerHTML = gameEntries.length
    ? gameEntries.map(([g, count]) => `
        <div class="row between center stage-pill">
          <span>${escapeHtml(CHALLENGE_LABELS[g] || g)}</span>
          <strong>${count}</strong>
        </div>
      `).join("")
    : '<span class="muted small">Нет данных за выбранный период</span>';

  // By app
  const appCounts = {};
  filtered.forEach((s) => {
    const label = s.appLabel || s.packageName || "Приложение";
    appCounts[label] = (appCounts[label] || 0) + 1;
  });
  const appEntries = Object.entries(appCounts).sort((a, b) => b[1] - a[1]).slice(0, 8);
  byAppEl.innerHTML = appEntries.length
    ? appEntries.map(([name, count]) => `
        <div class="row between center stage-pill">
          <span>${escapeHtml(name)}</span>
          <strong>${count}</strong>
        </div>
      `).join("")
    : '<span class="muted small">Нет данных за выбранный период</span>';

  // Recent sessions
  listEl.innerHTML = filtered.length
    ? filtered.slice(0, 50).map((s) => {
        const dt = new Date(s.startedAt || 0).toLocaleString("ru-RU", {
          day: "2-digit", month: "2-digit", hour: "2-digit", minute: "2-digit"
        });
        const game = CHALLENGE_LABELS[s.challengeType] || s.challengeType || "Задание";
        const ok = s.isUnlocked !== false;
        const extra = s.challengeType === "MATH" && s.mathSolvedCount != null
          ? ` • примеров: ${s.mathSolvedCount}, ошибок: ${s.mathErrorsCount || 0}`
          : (s.challengeType === "MEMORY" && s.memoryFlipsCount != null
            ? ` • ходов: ${s.memoryFlipsCount}`
            : "");
        return `
          <div class="session-row">
            <div>
              <strong>${escapeHtml(s.appLabel || s.packageName || "Приложение")}</strong>
              <span class="muted small"> • ${escapeHtml(game)} • ${formatDuration(s.durationMs || 0)}${extra}</span>
              <div class="muted small">${dt}</div>
            </div>
            <span class="badge ${ok ? "badge-active" : "badge-danger"}">${ok ? "Успешно" : "Отменено"}</span>
          </div>
        `;
      }).join("")
    : '<span class="muted small">Сессий пока нет</span>';
}

function formatDuration(ms) {
  const sec = Math.max(0, Math.round(ms / 1000));
  const m = Math.floor(sec / 60);
  const s = sec % 60;
  return m > 0 ? `${m} мин ${s} с` : `${s} с`;
}

// Remote Actions (Messages & Games)
const remoteMsgForm = document.getElementById("remote-message-form");
const remoteMsgText = document.getElementById("remote-msg-text");
const remoteMsgDuration = document.getElementById("remote-msg-duration");
const remoteGameForm = document.getElementById("remote-game-form");
const remoteGameType = document.getElementById("remote-game-type");
const remoteGameConfigFields = document.getElementById("remote-game-config-fields");
const remoteCommandsList = document.getElementById("remote-commands-list");

document.querySelectorAll(".msg-duration-preset").forEach((btn) => {
  btn.addEventListener("click", () => {
    remoteMsgDuration.value = btn.dataset.sec || "15";
  });
});

async function sendRemoteCommand(payload) {
  if (!state.user || !state.selectedDeviceId) return;
  const id = crypto.randomUUID();
  const cmdDoc = {
    id,
    status: "pending",
    createdAt: Date.now(),
    ...payload
  };
  await setDoc(
    doc(db, "users", state.user.uid, "devices", state.selectedDeviceId, "commands", id),
    cmdDoc
  );
}

remoteMsgForm.addEventListener("submit", async (e) => {
  e.preventDefault();
  const text = remoteMsgText.value.trim();
  if (!text) return;
  const durationSeconds = Math.min(300, Math.max(3, parseInt(remoteMsgDuration.value, 10) || 15));
  await sendRemoteCommand({
    type: "SHOW_MESSAGE",
    text: text.slice(0, 500),
    durationSeconds
  });
  remoteMsgText.value = "";
});

function renderRemoteGameConfigFields() {
  const game = remoteGameType.value;
  if (game === "MEMORY") {
    remoteGameConfigFields.innerHTML = `
      <div class="row gap-sm wrap">
        <span class="muted small" style="align-self:center;">Размер:</span>
        <button type="button" class="btn btn-secondary btn-sm mem-size-preset" data-cols="3" data-rows="3">3×3</button>
        <button type="button" class="btn btn-secondary btn-sm mem-size-preset" data-cols="4" data-rows="4">4×4</button>
        <button type="button" class="btn btn-secondary btn-sm mem-size-preset" data-cols="5" data-rows="6">5×6</button>
      </div>
      <div class="grid-2">
        <label class="field">
          <span>Колонок (2–8)</span>
          <input type="number" id="cfg-mem-cols" min="2" max="8" value="3" required />
        </label>
        <label class="field">
          <span>Строк (2–8)</span>
          <input type="number" id="cfg-mem-rows" min="2" max="8" value="3" required />
        </label>
      </div>
      <label class="field">
        <span>Предпросмотр (сек, 0–10)</span>
        <input type="number" id="cfg-mem-preview" min="0" max="10" value="0" />
      </label>
    `;
    remoteGameConfigFields.querySelectorAll(".mem-size-preset").forEach((btn) => {
      btn.addEventListener("click", () => {
        document.getElementById("cfg-mem-cols").value = btn.dataset.cols;
        document.getElementById("cfg-mem-rows").value = btn.dataset.rows;
      });
    });
  } else if (game === "WHAT_SOUNDED") {
    remoteGameConfigFields.innerHTML = `
      <div class="grid-2">
        <label class="field">
          <span>Звёзд до снятия (1–10)</span>
          <input type="number" id="cfg-ws-stars" min="1" max="10" value="5" required />
        </label>
        <label class="field">
          <span>Количество звуков (1–3)</span>
          <input type="number" id="cfg-ws-sounds" min="1" max="3" value="3" required />
        </label>
      </div>
      <div class="grid-2">
        <label class="field">
          <span>Вариантов ответа (2–6)</span>
          <input type="number" id="cfg-ws-choices" min="2" max="6" value="4" required />
        </label>
        <label class="row center gap-sm" style="align-self:end; padding-bottom:10px;">
          <input type="checkbox" id="cfg-ws-same-group" />
          <span>Звуки из одной группы</span>
        </label>
      </div>
    `;
  } else if (game === "MATH") {
    remoteGameConfigFields.innerHTML = `
      <div class="grid-2">
        <label class="field">
          <span>Примеров до снятия (1–5)</span>
          <input type="number" id="cfg-math-count" min="1" max="5" value="3" required />
        </label>
        <label class="field">
          <span>Слагаемых (2–5)</span>
          <input type="number" id="cfg-math-addends" min="2" max="5" value="2" required />
        </label>
      </div>
      <label class="field">
        <span>Макс. число для удвоения (2–50)</span>
        <input type="number" id="cfg-math-doubling" min="2" max="50" value="7" required />
      </label>
      <div class="row gap wrap">
        <label class="row center gap-sm"><input type="checkbox" class="cfg-math-type" value="ADDITION" checked /><span>Сложение</span></label>
        <label class="row center gap-sm"><input type="checkbox" class="cfg-math-type" value="DOUBLING" /><span>Удвоение</span></label>
        <label class="row center gap-sm"><input type="checkbox" class="cfg-math-type" value="MISSING_ADDEND" /><span>Пропущенное</span></label>
      </div>
    `;
  } else if (game === "WHAT_CHANGED") {
    remoteGameConfigFields.innerHTML = `
      <div class="grid-2">
        <label class="field">
          <span>Звёзд до снятия (1–10)</span>
          <input type="number" id="cfg-wc-stars" min="1" max="10" value="3" required />
        </label>
        <label class="field">
          <span>Предметов (3–6)</span>
          <input type="number" id="cfg-wc-items" min="3" max="6" value="4" required />
        </label>
      </div>
      <label class="field">
        <span>Время запоминания (сек, 2–8)</span>
        <input type="number" id="cfg-wc-memorize" min="2" max="8" value="4" required />
      </label>
      <div class="row gap wrap">
        <label class="row center gap-sm"><input type="checkbox" class="cfg-wc-type" value="MISSING" checked /><span>Пропало</span></label>
        <label class="row center gap-sm"><input type="checkbox" class="cfg-wc-type" value="SWAPPED" /><span>Поменялись</span></label>
        <label class="row center gap-sm"><input type="checkbox" class="cfg-wc-type" value="REPLACED" /><span>Заменили</span></label>
      </div>
    `;
  } else if (game === "MUSICAL_ANIMALS") {
    remoteGameConfigFields.innerHTML = `
      <div class="grid-2">
        <label class="field">
          <span>Звёзд до снятия (1–10)</span>
          <input type="number" id="cfg-ma-stars" min="1" max="10" value="3" required />
        </label>
        <label class="field">
          <span>Длина серии (2–6)</span>
          <input type="number" id="cfg-ma-seq" min="2" max="6" value="3" required />
        </label>
      </div>
      <label class="field">
        <span>Зверят на экране (3–6)</span>
        <input type="number" id="cfg-ma-animals" min="3" max="6" value="4" required />
      </label>
    `;
  }
}

remoteGameType.addEventListener("change", renderRemoteGameConfigFields);
renderRemoteGameConfigFields();

remoteGameForm.addEventListener("submit", async (e) => {
  e.preventDefault();
  const game = remoteGameType.value;
  let gameConfig = {};

  if (game === "MEMORY") {
    gameConfig = {
      columns: Math.min(8, Math.max(2, parseInt(document.getElementById("cfg-mem-cols").value, 10) || 3)),
      rows: Math.min(8, Math.max(2, parseInt(document.getElementById("cfg-mem-rows").value, 10) || 3)),
      previewSeconds: Math.min(10, Math.max(0, parseInt(document.getElementById("cfg-mem-preview").value, 10) || 0))
    };
  } else if (game === "WHAT_SOUNDED") {
    const choiceCount = Math.min(6, Math.max(2, parseInt(document.getElementById("cfg-ws-choices").value, 10) || 4));
    const soundCount = Math.min(3, Math.min(choiceCount, Math.max(1, parseInt(document.getElementById("cfg-ws-sounds").value, 10) || 3)));
    gameConfig = {
      requiredStars: Math.min(10, Math.max(1, parseInt(document.getElementById("cfg-ws-stars").value, 10) || 5)),
      customSoundCount: soundCount,
      customChoiceCount: choiceCount,
      customSameGroup: Boolean(document.getElementById("cfg-ws-same-group").checked),
      autoDifficulty: false
    };
  } else if (game === "MATH") {
    const enabledTypes = [...remoteGameConfigFields.querySelectorAll(".cfg-math-type:checked")].map((el) => el.value);
    gameConfig = {
      requiredCount: Math.min(5, Math.max(1, parseInt(document.getElementById("cfg-math-count").value, 10) || 3)),
      additionAddendCount: Math.min(5, Math.max(2, parseInt(document.getElementById("cfg-math-addends").value, 10) || 2)),
      doublingMaxNumber: Math.min(50, Math.max(2, parseInt(document.getElementById("cfg-math-doubling").value, 10) || 7)),
      enabledTypes: enabledTypes.length > 0 ? enabledTypes : ["ADDITION"]
    };
  } else if (game === "WHAT_CHANGED") {
    const enabledTypes = [...remoteGameConfigFields.querySelectorAll(".cfg-wc-type:checked")].map((el) => el.value);
    gameConfig = {
      requiredStars: Math.min(10, Math.max(1, parseInt(document.getElementById("cfg-wc-stars").value, 10) || 3)),
      itemCount: Math.min(6, Math.max(3, parseInt(document.getElementById("cfg-wc-items").value, 10) || 4)),
      memorizeSeconds: Math.min(8, Math.max(2, parseInt(document.getElementById("cfg-wc-memorize").value, 10) || 4)),
      enabledTypes: enabledTypes.length > 0 ? enabledTypes : ["MISSING"]
    };
  } else if (game === "MUSICAL_ANIMALS") {
    gameConfig = {
      requiredStars: Math.min(10, Math.max(1, parseInt(document.getElementById("cfg-ma-stars").value, 10) || 3)),
      sequenceLength: Math.min(6, Math.max(2, parseInt(document.getElementById("cfg-ma-seq").value, 10) || 3)),
      animalCount: Math.min(6, Math.max(3, parseInt(document.getElementById("cfg-ma-animals").value, 10) || 4))
    };
  }

  await sendRemoteCommand({
    type: "LAUNCH_GAME",
    challengeType: game,
    gameConfig
  });
});

function formatRemoteCommandSummary(cmd) {
  if (cmd.type === "SHOW_MESSAGE") {
    return `💬 Сообщение (${cmd.durationSeconds || 10} с): «${cmd.text || ""}»`;
  }
  const gameName = CHALLENGE_LABELS[cmd.challengeType] || cmd.challengeType || "Игра";
  const cfg = cmd.gameConfig || {};
  const details = [];
  if (cmd.challengeType === "MEMORY" && cfg.columns && cfg.rows) {
    details.push(`${cfg.columns}×${cfg.rows}`);
  }
  if (cmd.challengeType === "WHAT_SOUNDED") {
    if (cfg.customSoundCount) details.push(`${cfg.customSoundCount} зв.`);
    if (cfg.requiredStars) details.push(`${cfg.requiredStars} ★`);
  }
  if (cmd.challengeType === "MATH" && cfg.requiredCount) {
    details.push(`${cfg.requiredCount} прим.`);
  }
  if ((cmd.challengeType === "WHAT_CHANGED" || cmd.challengeType === "MUSICAL_ANIMALS") && cfg.requiredStars) {
    details.push(`${cfg.requiredStars} ★`);
  }
  return `🎮 ${gameName}${details.length ? ` (${details.join(", ")})` : ""}`;
}

function renderRemoteCommands() {
  if (!remoteCommandsList) return;
  if (state.commands.length === 0) {
    remoteCommandsList.innerHTML = '<span class="muted small">Команды ещё не отправлялись</span>';
    return;
  }
  remoteCommandsList.innerHTML = state.commands.map((cmd) => {
    const dt = new Date(cmd.createdAt || 0).toLocaleString("ru-RU", {
      day: "2-digit", month: "2-digit", hour: "2-digit", minute: "2-digit", second: "2-digit"
    });
    const status = cmd.status || "pending";
    const badgeClass = status === "executed" ? "badge-active" : (status === "failed" ? "badge-danger" : "badge-info");
    const statusLabel = status === "executed" ? "Выполнено" : (status === "failed" ? "Ошибка" : "Ожидает");
    const errText = status === "failed" && cmd.error ? ` • ${escapeHtml(cmd.error)}` : "";
    return `
      <div class="session-row">
        <div>
          <strong>${escapeHtml(formatRemoteCommandSummary(cmd))}</strong>
          <div class="muted small">${dt}${errText}</div>
        </div>
        <span class="badge ${badgeClass}">${statusLabel}</span>
      </div>
    `;
  }).join("");
}
