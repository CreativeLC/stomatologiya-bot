const tg = window.Telegram ? window.Telegram.WebApp : null;

const state = {
    config: null,
    services: [],
    user: null,
    selectedService: null,
    selectedDate: null,
    selectedTime: null
};

if (tg) {
    tg.ready();
    tg.expand();
}

function haptic(type = "light") {
    try {
        if (!tg || !tg.HapticFeedback) return;
        if (type === "success" || type === "error" || type === "warning") {
            tg.HapticFeedback.notificationOccurred(type);
        } else {
            tg.HapticFeedback.impactOccurred(type);
        }
    } catch (_) {}
}

function showAlert(msg, isInfo = false) {
    const el = document.getElementById("alertBanner");
    el.textContent = msg;
    el.className = "alert" + (isInfo ? " info" : "");
    el.classList.remove("hidden");
    setTimeout(() => el.classList.add("hidden"), 5000);
}

function hideAlert() {
    document.getElementById("alertBanner").classList.add("hidden");
}

function escapeHtml(str) {
    if (str == null) return "";
    return String(str)
        .replace(/&/g, "&amp;")
        .replace(/</g, "&lt;")
        .replace(/>/g, "&gt;")
        .replace(/"/g, "&quot;");
}

function initDataHeader() {
    return tg && tg.initData ? tg.initData : "";
}

async function api(url, options = {}) {
    const headers = Object.assign({
        "Content-Type": "application/json",
        "X-Telegram-Init-Data": initDataHeader()
    }, options.headers || {});

    const res = await fetch(url, Object.assign({}, options, { headers }));
    let data = null;
    try {
        data = await res.json();
    } catch (_) {}

    if (!res.ok) {
        const message = (data && data.error) ? data.error : "Server bilan aloqa xatosi";
        throw new Error(message);
    }
    return data;
}

function switchTab(tabName) {
    haptic("light");
    hideAlert();
    document.querySelectorAll(".tab-panel").forEach(p => p.classList.remove("active"));
    document.querySelectorAll(".nav-item").forEach(b => b.classList.remove("active"));
    document.getElementById("tab-" + tabName).classList.add("active");
    document.querySelector(`.nav-item[data-tab="${tabName}"]`).classList.add("active");

    if (tabName === "bookings") {
        loadMyBookings();
    }
}

function goStep(stepNum) {
    hideAlert();
    document.querySelectorAll(".step-view").forEach(v => v.classList.remove("active"));
    document.getElementById(stepNum === "done" ? "step-done" : "step-" + stepNum).classList.add("active");

    const bar = document.getElementById("stepBar");
    bar.classList.toggle("hidden", stepNum === "done");
    if (typeof stepNum === "number") {
        bar.querySelectorAll(".step").forEach(s => {
            const n = Number(s.dataset.step);
            s.classList.toggle("active", n === stepNum);
            s.classList.toggle("done", n < stepNum);
        });
    }
}

async function loadInitialData() {
    try {
        const [config, services] = await Promise.all([
            api("/api/webapp/config"),
            api("/api/webapp/services")
        ]);
        state.config = config;
        state.services = services;

        document.getElementById("clinicName").textContent = config.clinicName;
        renderServices();
        renderDates();
        renderContact();

        if (initDataHeader()) {
            try {
                state.user = await api("/api/webapp/me");
                document.getElementById("userGreeting").textContent = "Assalomu alaykum, " + state.user.fullName + "!";
            } catch (e) {
                showAlert(e.message);
            }
        } else {
            showAlert("Navbatni tasdiqlash uchun ilovani Telegram bot ichidan oching.", true);
        }
    } catch (err) {
        showAlert(err.message);
    }
}

function renderServices() {
    const container = document.getElementById("servicesList");
    if (!state.services.length) {
        container.innerHTML = `<div class="empty-state"><div class="empty-emoji">😔</div><p>Hozircha faol xizmatlar mavjud emas.</p></div>`;
        return;
    }
    container.innerHTML = state.services.map(s => `
        <div class="service-card" onclick="selectService(${s.id})">
            <div>
                <div class="service-name">${escapeHtml(s.name)}</div>
                <div class="service-meta">⏱ ${s.durationMinutes} daqiqa</div>
            </div>
            <div class="service-price">${escapeHtml(s.formattedPrice)}</div>
        </div>
    `).join("");
}

function selectService(serviceId) {
    haptic("light");
    const svc = state.services.find(s => s.id === serviceId);
    if (!svc) return;
    state.selectedService = svc;
    state.selectedDate = null;
    state.selectedTime = null;
    document.getElementById("chipService").textContent = `🦷 ${svc.name} • ${svc.durationMinutes} daq • ${svc.formattedPrice}`;
    goStep(2);
}

function renderDates() {
    const grid = document.getElementById("datesGrid");
    if (!state.config || !state.config.dates) return;
    grid.innerHTML = state.config.dates.map(d => {
        const cls = d.dayOff ? "date-card off" : "date-card";
        const click = d.dayOff
            ? `showAlert('Bu kun dam olish kuni! Boshqa sanani tanlang.')`
            : `selectDate('${d.isoDate}', '${escapeHtml(d.shortLabel)}')`;
        return `
            <div class="${cls}" onclick="${click}">
                <div class="day-label">${escapeHtml(d.shortLabel)} ${d.dayOff ? "(dam)" : ""}</div>
                <div class="date-num">${d.dayOfMonth} ${escapeHtml(d.monthShort)}</div>
            </div>
        `;
    }).join("");
}

async function selectDate(isoDate, label) {
    haptic("light");
    state.selectedDate = { isoDate, label };
    state.selectedTime = null;
    document.getElementById("chipServiceDate").textContent =
        `🦷 ${state.selectedService.name}  •  📅 ${label}`;
    goStep(3);
    await loadSlots();
}

async function loadSlots() {
    const grid = document.getElementById("slotsGrid");
    const empty = document.getElementById("slotsEmpty");
    grid.innerHTML = `<div class="skeleton"></div><div class="skeleton"></div><div class="skeleton"></div>`;
    empty.classList.add("hidden");

    try {
        const slots = await api(`/api/webapp/slots?serviceId=${state.selectedService.id}&date=${state.selectedDate.isoDate}`);
        if (!slots.length) {
            grid.innerHTML = "";
            empty.classList.remove("hidden");
            return;
        }
        grid.innerHTML = slots.map(t =>
            `<button class="slot-btn" onclick="selectTime('${t}')">🕐 ${t}</button>`
        ).join("");
    } catch (err) {
        grid.innerHTML = "";
        showAlert(err.message);
    }
}

function addMinutes(timeStr, mins) {
    const [h, m] = timeStr.split(":").map(Number);
    const total = h * 60 + m + mins;
    const eh = String(Math.floor(total / 60) % 24).padStart(2, "0");
    const em = String(total % 60).padStart(2, "0");
    return `${eh}:${em}`;
}

function selectTime(timeStr) {
    haptic("light");
    state.selectedTime = timeStr;
    const svc = state.selectedService;
    const endTime = addMinutes(timeStr, svc.durationMinutes);

    document.getElementById("sumService").textContent = svc.name;
    document.getElementById("sumDate").textContent = state.selectedDate.label;
    document.getElementById("sumTime").textContent = `${timeStr} – ${endTime}`;
    document.getElementById("sumDuration").textContent = `${svc.durationMinutes} daqiqa`;
    document.getElementById("sumPrice").textContent = svc.formattedPrice;

    const phoneBox = document.getElementById("phoneBox");
    if (!state.user || !state.user.hasPhone) {
        phoneBox.classList.remove("hidden");
    } else {
        phoneBox.classList.add("hidden");
    }
    goStep(4);
}

async function submitBooking() {
    if (!initDataHeader()) {
        showAlert("Navbatni tasdiqlash uchun Mini App ni Telegram bot ichidan oching.");
        return;
    }

    const btn = document.getElementById("confirmBtn");
    btn.disabled = true;
    btn.textContent = "⏳ Saqlanmoqda...";

    try {
        if (!state.user || !state.user.hasPhone) {
            const phone = document.getElementById("phoneInput").value.trim();
            if (!phone) {
                throw new Error("Iltimos, telefon raqamingizni kiriting.");
            }
            state.user = await api("/api/webapp/phone", {
                method: "POST",
                body: JSON.stringify({ phoneNumber: phone })
            });
        }

        const booking = await api("/api/webapp/bookings", {
            method: "POST",
            body: JSON.stringify({
                serviceId: state.selectedService.id,
                date: state.selectedDate.isoDate,
                startTime: state.selectedTime
            })
        });

        haptic("success");
        document.getElementById("doneTicket").textContent = "#" + booking.id;
        document.getElementById("doneService").textContent = booking.serviceName;
        document.getElementById("doneDate").textContent = booking.formattedDate;
        document.getElementById("doneTime").textContent = `${booking.startTime} – ${booking.endTime}`;
        document.getElementById("doneStatus").textContent = booking.statusLabel;
        goStep("done");
    } catch (err) {
        haptic("error");
        showAlert(err.message);
        if (err.message.toLowerCase().includes("band qilindi")) {
            goStep(3);
            await loadSlots();
        }
    } finally {
        btn.disabled = false;
        btn.textContent = "✅ Navbatni tasdiqlash";
    }
}

function resetBookingFlow() {
    state.selectedService = null;
    state.selectedDate = null;
    state.selectedTime = null;
    goStep(1);
}

async function loadMyBookings() {
    const list = document.getElementById("bookingsList");
    if (!initDataHeader()) {
        list.innerHTML = `<div class="empty-state"><div class="empty-emoji">🔒</div><p>Navbatlaringizni ko'rish uchun ilovani Telegram bot ichidan oching.</p></div>`;
        return;
    }

    list.innerHTML = `<div class="skeleton"></div><div class="skeleton"></div>`;
    try {
        const bookings = await api("/api/webapp/bookings");
        if (!bookings.length) {
            list.innerHTML = `
                <div class="empty-state">
                    <div class="empty-emoji">📋</div>
                    <p>Hozircha faol navbatlaringiz yo'q.</p>
                    <button class="btn btn-primary" style="margin-top:12px" onclick="switchTab('book')">📅 Navbat olish</button>
                </div>`;
            return;
        }
        list.innerHTML = bookings.map(b => `
            <div class="booking-card">
                <div class="bk-top">
                    <span class="bk-id">🎫 Navbat #${b.id}</span>
                    <span class="bk-status ${escapeHtml(b.status)}">${escapeHtml(b.statusLabel)}</span>
                </div>
                <div class="bk-service">🦷 ${escapeHtml(b.serviceName)}</div>
                <div class="bk-meta">📅 ${escapeHtml(b.formattedDate)}</div>
                <div class="bk-meta">🕐 ${escapeHtml(b.startTime)} – ${escapeHtml(b.endTime)} • 💰 ${escapeHtml(b.formattedPrice)}</div>
                ${b.canCancel ? `<button class="btn btn-danger" onclick="cancelBooking(${b.id})">❌ Bekor qilish</button>` : ""}
            </div>
        `).join("");
    } catch (err) {
        list.innerHTML = "";
        showAlert(err.message);
    }
}

async function cancelBooking(id) {
    haptic("warning");
    if (!confirm(`Navbat #${id} ni bekor qilmoqchimisiz?`)) return;
    try {
        await api(`/api/webapp/bookings/${id}`, { method: "DELETE" });
        haptic("success");
        showAlert(`Navbat #${id} bekor qilindi.`, true);
        await loadMyBookings();
    } catch (err) {
        haptic("error");
        showAlert(err.message);
    }
}

function renderContact() {
    const c = state.config;
    if (!c) return;
    document.getElementById("clinicAddress").textContent = c.address;
    const phoneEl = document.getElementById("clinicPhone");
    phoneEl.textContent = c.phone;
    phoneEl.href = "tel:" + c.phone.replace(/[^\d+]/g, "");

    const tgRow = document.getElementById("clinicTgRow");
    if (c.telegram) {
        document.getElementById("clinicTelegram").textContent = c.telegram;
        tgRow.classList.remove("hidden");
    } else {
        tgRow.classList.add("hidden");
    }

    const mapBtn = document.getElementById("clinicMapBtn");
    if (c.mapUrl) {
        mapBtn.href = c.mapUrl;
        mapBtn.classList.remove("hidden");
    } else {
        mapBtn.classList.add("hidden");
    }

    const hoursCard = document.getElementById("hoursCard");
    hoursCard.innerHTML = c.workingHours.map(h => `
        <div class="hour-row">
            <strong>${escapeHtml(h.dayName)}</strong>
            <span class="${h.dayOff ? "off" : ""}">
                ${h.dayOff ? "Dam olish kuni" : `${h.openTime} – ${h.closeTime}`}
            </span>
        </div>
    `).join("");
}

loadInitialData();
