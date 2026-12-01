import { DEMO, OIDC } from "./config.js";
import {
  apiJson,
  availabilityPath,
  bookAppointment,
  cancelAppointment,
  listPath,
  rescheduleAppointment,
} from "./api.js";
import { clearSession, getAccessToken, getSessionUser, isSessionExpired, startLogin } from "./auth.js";

function formatInstant(iso) {
  if (!iso) {
    return "";
  }
  try {
    return new Date(iso).toLocaleString(undefined, { dateStyle: "medium", timeStyle: "short", timeZone: "UTC" }) + " UTC";
  } catch {
    return iso;
  }
}

function showFlash(message, type = "info") {
  const el = document.getElementById("flash");
  el.textContent = message;
  el.className = `flash flash-${type}`;
  el.hidden = false;
  window.clearTimeout(showFlash._timer);
  showFlash._timer = window.setTimeout(() => {
    el.hidden = true;
  }, 6000);
}

function activateTab(tabId) {
  document.querySelectorAll(".tabs button").forEach((b) => {
    b.classList.toggle("active", b.dataset.tab === tabId);
  });
  document.querySelectorAll(".panel").forEach((p) => {
    p.classList.toggle("active", p.id === `panel-${tabId}`);
  });
}

function setupTabs() {
  document.querySelectorAll(".tabs button").forEach((btn) => {
    btn.addEventListener("click", () => activateTab(btn.dataset.tab));
  });
  document.querySelectorAll("[data-goto]").forEach((btn) => {
    btn.addEventListener("click", () => activateTab(btn.dataset.goto));
  });
}

function vehiclesForSession() {
  const user = getSessionUser();
  if (!user?.customerId) {
    return DEMO.vehicles;
  }
  const owned = DEMO.vehicles.filter((v) => v.customerId === user.customerId);
  return owned.length ? owned : DEMO.vehicles;
}

function repopulateVehicleSelect() {
  const vehicleSel = document.getElementById("vehicleId");
  const current = vehicleSel.value;
  vehicleSel.innerHTML = "";
  vehiclesForSession().forEach((v) => {
    const opt = document.createElement("option");
    opt.value = v.id;
    opt.textContent = v.label;
    vehicleSel.appendChild(opt);
  });
  if ([...vehicleSel.options].some((o) => o.value === current)) {
    vehicleSel.value = current;
  }
}

function setupSelects() {
  repopulateVehicleSelect();
  const stSel = document.getElementById("serviceTypeId");
  DEMO.serviceTypes.forEach((s) => {
    const opt = document.createElement("option");
    opt.value = s.id;
    opt.textContent = s.label;
    stSel.appendChild(opt);
  });
  const guestCust = document.getElementById("guestCustomerId");
  const seen = new Map();
  DEMO.vehicles.forEach((v) => {
    if (!seen.has(v.customerId)) {
      seen.set(v.customerId, v.label.split("—")[0].trim());
    }
  });
  seen.forEach((label, id) => {
    const opt = document.createElement("option");
    opt.value = id;
    opt.textContent = label;
    guestCust.appendChild(opt);
  });
}

function selectedVehicle() {
  return DEMO.vehicles.find((v) => v.id === document.getElementById("vehicleId").value);
}

function listCustomerId() {
  const user = getSessionUser();
  if (user?.customerId) {
    return undefined;
  }
  return document.getElementById("guestCustomerId").value || selectedVehicle()?.customerId;
}

function updateAuthUi() {
  const token = getAccessToken();
  const guestBlock = document.getElementById("guestAuth");
  const signedBlock = document.getElementById("signedInAuth");
  const welcome = document.getElementById("welcomeBanner");
  const guestCustomerWrap = document.getElementById("guestCustomerWrap");
  const bookHint = document.getElementById("bookModeHint");
  const listHint = document.getElementById("listHint");

  if (token && isSessionExpired()) {
    clearSession();
    showFlash("Session expired — sign in again.", "warn");
  }

  const user = getSessionUser();
  if (user) {
    guestBlock.hidden = true;
    signedBlock.hidden = false;
    guestCustomerWrap.hidden = true;
    const initial = (user.displayName || user.username || "?").charAt(0).toUpperCase();
    document.getElementById("userAvatar").textContent = initial;
    document.getElementById("userGreeting").textContent = user.displayName || user.username;
    bookHint.textContent = "You are signed in — bookings use your account (JWT).";
    listHint.textContent = "Showing appointments for your customer account (from token).";
    welcome.hidden = false;
    document.getElementById("welcomeTitle").textContent = `Hi, ${user.displayName || user.username}`;
    document.getElementById("welcomeText").textContent =
      "Book a new service or review upcoming appointments. Cancel or reschedule from the list.";
  } else {
    guestBlock.hidden = false;
    signedBlock.hidden = true;
    welcome.hidden = true;
    guestCustomerWrap.hidden = false;
    bookHint.textContent = "Guest booking — no login required. Sign in to scope the list to your account.";
    listHint.textContent = "Guest: list uses the customer filter below (or the selected vehicle’s customer).";
  }
  repopulateVehicleSelect();
}

function isoDaysFromNow(days) {
  const start = new Date();
  start.setUTCDate(start.getUTCDate() + 1);
  start.setUTCHours(9, 0, 0, 0);
  const end = new Date(start);
  end.setUTCDate(end.getUTCDate() + days);
  return { from: start.toISOString().replace(/\.\d{3}Z$/, "Z"), to: end.toISOString().replace(/\.\d{3}Z$/, "Z") };
}

async function loadSlots() {
  const dealershipId = DEMO.dealershipId;
  const serviceTypeId = document.getElementById("serviceTypeId").value;
  const { from, to } = isoDaysFromNow(7);
  const data = await apiJson(availabilityPath(dealershipId, serviceTypeId, from, to));
  const slotSel = document.getElementById("startTime");
  slotSel.innerHTML = "";
  (data.slots ?? []).forEach((slot) => {
    const opt = document.createElement("option");
    opt.value = slot.startTime;
    opt.textContent = `${slot.startTime} → ${slot.endTime}`;
    slotSel.appendChild(opt);
  });
  if (!slotSel.options.length) {
    const opt = document.createElement("option");
    opt.value = "";
    opt.textContent = "(no slots — try another type or start API)";
    slotSel.appendChild(opt);
  }
  showFlash(`Loaded ${data.slots?.length ?? 0} slot(s).`, "info");
}

function showBookResult(payload, isError = false) {
  const el = document.getElementById("bookResult");
  el.hidden = false;
  el.classList.toggle("result-error", isError);
  el.textContent = typeof payload === "string" ? payload : JSON.stringify(payload, null, 2);
}

async function book() {
  const vehicle = selectedVehicle();
  const startTime = document.getElementById("startTime").value;
  if (!startTime) {
    throw new Error("Pick a start time");
  }
  const body = {
    vehicleId: vehicle.id,
    serviceTypeId: document.getElementById("serviceTypeId").value,
    dealershipId: DEMO.dealershipId,
    startTime,
  };
  const result = await bookAppointment(body);
  showBookResult(result);
  const id = result?.id ?? result?.appointmentId;
  showFlash(id ? `Booked — appointment ${id}` : "Booking confirmed.", "success");
}

async function loadSlotsForReschedule(serviceTypeId, slotSelect) {
  const { from, to } = isoDaysFromNow(14);
  const data = await apiJson(availabilityPath(DEMO.dealershipId, serviceTypeId, from, to));
  slotSelect.innerHTML = "";
  (data.slots ?? []).forEach((slot) => {
    const opt = document.createElement("option");
    opt.value = slot.startTime;
    opt.textContent = formatInstant(slot.startTime);
    slotSelect.appendChild(opt);
  });
}

function appointmentActions(appointment) {
  const wrap = document.createElement("div");
  wrap.className = "appt-actions";

  if (appointment.status !== "CANCELLED") {
    const cancel = document.createElement("button");
    cancel.type = "button";
    cancel.className = "btn-secondary btn-sm";
    cancel.textContent = "Cancel";
    cancel.addEventListener("click", async () => {
      try {
        await cancelAppointment(appointment.id);
        showFlash("Appointment cancelled.", "success");
        await refreshAppointments();
      } catch (e) {
        showFlash(String(e), "error");
      }
    });
    wrap.appendChild(cancel);
  }

  if (appointment.status === "CONFIRMED" && getAccessToken()) {
    const rescheduleBtn = document.createElement("button");
    rescheduleBtn.type = "button";
    rescheduleBtn.className = "btn-secondary btn-sm";
    rescheduleBtn.textContent = "Reschedule";
    const picker = document.createElement("div");
    picker.className = "reschedule-picker";
    picker.hidden = true;
    const slotSelect = document.createElement("select");
    const confirm = document.createElement("button");
    confirm.type = "button";
    confirm.className = "btn-primary btn-sm";
    confirm.textContent = "Save new time";
    rescheduleBtn.addEventListener("click", async () => {
      picker.hidden = !picker.hidden;
      if (!picker.hidden && !slotSelect.options.length) {
        try {
          await loadSlotsForReschedule(appointment.serviceTypeId, slotSelect);
        } catch (e) {
          showFlash(String(e), "error");
        }
      }
    });
    confirm.addEventListener("click", async () => {
      const start = slotSelect.value;
      if (!start) {
        return;
      }
      try {
        await rescheduleAppointment(appointment.id, start);
        showFlash("Appointment rescheduled.", "success");
        await refreshAppointments();
      } catch (e) {
        showFlash(String(e), "error");
      }
    });
    picker.append(slotSelect, confirm);
    wrap.append(rescheduleBtn, picker);
  }

  return wrap;
}

async function refreshAppointments() {
  const data = await apiJson(listPath(listCustomerId()));
  const list = document.getElementById("appointmentList");
  const empty = document.getElementById("listEmpty");
  list.innerHTML = "";
  const items = data.appointments ?? [];
  empty.hidden = items.length > 0;
  items.forEach((a) => {
    const li = document.createElement("li");
    li.className = "appt-card";
    const statusClass = `status-${String(a.status).toLowerCase()}`;
    li.innerHTML = `
      <div class="appt-head">
        <span class="status-badge ${statusClass}">${a.status}</span>
        <span class="appt-time">${formatInstant(a.startTime)}</span>
      </div>
      <p class="appt-meta"><code>${a.id}</code></p>
    `;
    li.appendChild(appointmentActions(a));
    list.appendChild(li);
  });
  if (items.length) {
    showFlash(`${items.length} appointment(s) loaded.`, "info");
  }
}

function handlePostLoginReturn() {
  const params = new URLSearchParams(window.location.search);
  if (params.get("signedIn") === "1" || getAccessToken()) {
    params.delete("signedIn");
    const qs = params.toString();
    const path = window.location.pathname + (qs ? `?${qs}` : "");
    window.history.replaceState({}, "", path);
    updateAuthUi();
    if (getSessionUser()) {
      showFlash("Sign-in successful.", "success");
      activateTab("book");
    }
  }
}

document.getElementById("loadSlots").addEventListener("click", () => {
  loadSlots().catch((e) => {
    showBookResult(String(e), true);
    showFlash("Could not load slots.", "error");
  });
});
document.getElementById("bookBtn").addEventListener("click", () => {
  book().catch((e) => {
    showBookResult(String(e), true);
    showFlash("Booking failed.", "error");
  });
});
document.getElementById("refreshList").addEventListener("click", () => {
  refreshAppointments().catch((e) => showFlash(String(e), "error"));
});
document.getElementById("loginBtn").addEventListener("click", () => startLogin(OIDC));
document.getElementById("logoutBtn").addEventListener("click", () => {
  clearSession();
  document.getElementById("welcomeBanner").hidden = true;
  document.getElementById("bookResult").hidden = true;
  updateAuthUi();
  showFlash("Signed out.", "info");
  activateTab("book");
});
document.getElementById("guestCustomerId")?.addEventListener("change", () => {
  if (!getAccessToken()) {
    refreshAppointments().catch(() => {});
  }
});

setupTabs();
setupSelects();
updateAuthUi();
handlePostLoginReturn();

if (sessionStorage.getItem("demo_post_login_refresh")) {
  sessionStorage.removeItem("demo_post_login_refresh");
  refreshAppointments().catch(() => {});
}