const state = {
    token: localStorage.getItem("rideflow_token") || null,
    user: null,
    rides: [],
    bookings: [],
    stats: null,
    currentFilters: {}
};

const dom = {
    userPill: document.getElementById("userPill"),
    logoutBtn: document.getElementById("logoutBtn"),
    authNotice: document.getElementById("authNotice"),
    loginTab: document.getElementById("loginTab"),
    signupTab: document.getElementById("signupTab"),
    loginForm: document.getElementById("loginForm"),
    signupForm: document.getElementById("signupForm"),
    createRideForm: document.getElementById("createRideForm"),
    searchForm: document.getElementById("searchForm"),
    resetSearchBtn: document.getElementById("resetSearchBtn"),
    ridesContainer: document.getElementById("ridesContainer"),
    bookingsContainer: document.getElementById("bookingsContainer"),
    toast: document.getElementById("toast"),
    statsGrid: document.getElementById("statsGrid")
};

let toastTimer = null;

document.addEventListener("DOMContentLoaded", () => {
    wireEvents();
    bootstrap().catch((error) => showToast(error.message || "Unable to initialize app.", true));
});

async function bootstrap() {
    switchAuthForm("login");
    await restoreSession();
    await Promise.all([loadStats(), loadRides()]);
    if (state.user) {
        await loadBookings();
    } else {
        renderBookings();
    }
}

function wireEvents() {
    dom.loginTab.addEventListener("click", () => switchAuthForm("login"));
    dom.signupTab.addEventListener("click", () => switchAuthForm("signup"));

    dom.loginForm.addEventListener("submit", async (event) => {
        event.preventDefault();
        const formData = new FormData(dom.loginForm);
        await login({
            email: String(formData.get("email") || "").trim(),
            password: String(formData.get("password") || "").trim()
        });
    });

    dom.signupForm.addEventListener("submit", async (event) => {
        event.preventDefault();
        const formData = new FormData(dom.signupForm);
        await signup({
            name: String(formData.get("name") || "").trim(),
            email: String(formData.get("email") || "").trim(),
            password: String(formData.get("password") || "").trim()
        });
    });

    dom.logoutBtn.addEventListener("click", async () => {
        await logout();
    });

    dom.createRideForm.addEventListener("submit", async (event) => {
        event.preventDefault();
        if (!state.user) {
            showToast("Please login first to publish a ride.", true);
            return;
        }

        const formData = new FormData(dom.createRideForm);
        const payload = {
            source: String(formData.get("source") || "").trim(),
            destination: String(formData.get("destination") || "").trim(),
            totalSeats: Number(formData.get("totalSeats")),
            fare: Number(formData.get("fare")),
            departureTime: String(formData.get("departureTime") || "").trim() || null
        };

        try {
            await api("/api/rides", {
                method: "POST",
                body: JSON.stringify(payload)
            }, true);

            dom.createRideForm.reset();
            showToast("Ride published successfully.");
            await Promise.all([loadRides(state.currentFilters), loadStats()]);
        } catch (error) {
            showToast(error.message, true);
        }
    });

    dom.searchForm.addEventListener("submit", async (event) => {
        event.preventDefault();
        const formData = new FormData(dom.searchForm);
        const filters = {
            source: String(formData.get("source") || "").trim(),
            destination: String(formData.get("destination") || "").trim(),
            seats: String(formData.get("seats") || "").trim()
        };
        await loadRides(filters);
    });

    dom.resetSearchBtn.addEventListener("click", async () => {
        dom.searchForm.reset();
        await loadRides({});
    });

    dom.ridesContainer.addEventListener("click", async (event) => {
        const target = event.target;
        if (!(target instanceof HTMLElement)) {
            return;
        }

        if (target.matches("[data-book-ride]")) {
            const rideId = Number(target.getAttribute("data-book-ride"));
            const seatInput = document.getElementById(`seat-input-${rideId}`);
            const seats = Number(seatInput ? seatInput.value : 1);
            await bookRide(rideId, seats);
        }
    });

    dom.bookingsContainer.addEventListener("click", async (event) => {
        const target = event.target;
        if (!(target instanceof HTMLElement)) {
            return;
        }

        if (target.matches("[data-cancel-booking]")) {
            const bookingId = Number(target.getAttribute("data-cancel-booking"));
            await cancelBooking(bookingId);
        }
    });
}

async function restoreSession() {
    if (!state.token) {
        setGuestMode();
        return;
    }

    try {
        const user = await api("/api/auth/me", { method: "GET" }, true);
        state.user = user;
        setLoggedInMode();
    } catch (error) {
        clearToken();
        setGuestMode();
    }
}

async function signup(payload) {
    try {
        const data = await api("/api/auth/signup", {
            method: "POST",
            body: JSON.stringify(payload)
        });

        state.user = data.user;
        setToken(data.token);
        setLoggedInMode();
        dom.signupForm.reset();
        showToast("Welcome! Account created successfully.");
        await Promise.all([loadStats(), loadRides(state.currentFilters), loadBookings()]);
    } catch (error) {
        showToast(error.message, true);
    }
}

async function login(payload) {
    try {
        const data = await api("/api/auth/login", {
            method: "POST",
            body: JSON.stringify(payload)
        });

        state.user = data.user;
        setToken(data.token);
        setLoggedInMode();
        dom.loginForm.reset();
        showToast(`Welcome back, ${state.user.name}.`);
        await Promise.all([loadStats(), loadRides(state.currentFilters), loadBookings()]);
    } catch (error) {
        showToast(error.message, true);
    }
}

async function logout() {
    try {
        if (state.token) {
            await api("/api/auth/logout", { method: "POST" }, true);
        }
    } catch (error) {
        showToast(error.message, true);
    } finally {
        clearToken();
        state.user = null;
        state.bookings = [];
        setGuestMode();
        renderBookings();
        showToast("You have been logged out.");
    }
}

async function loadStats() {
    try {
        const stats = await api("/api/stats", { method: "GET" });
        state.stats = stats;
        renderStats();
    } catch (error) {
        showToast(error.message, true);
    }
}

function renderStats() {
    const stats = state.stats || { users: 0, rides: 0, activeBookings: 0, availableSeats: 0 };
    dom.statsGrid.innerHTML = "";

    const cards = [
        { label: "Users", value: stats.users },
        { label: "Live Rides", value: stats.rides },
        { label: "Active Bookings", value: stats.activeBookings },
        { label: "Open Seats", value: stats.availableSeats }
    ];

    cards.forEach((card) => {
        const block = document.createElement("div");
        block.className = "stat-card";
        block.innerHTML = `<p class="stat-label">${card.label}</p><p class="stat-value">${card.value}</p>`;
        dom.statsGrid.appendChild(block);
    });
}

async function loadRides(filters = {}) {
    state.currentFilters = {
        source: (filters.source || "").trim(),
        destination: (filters.destination || "").trim(),
        seats: (filters.seats || "").trim()
    };

    const params = new URLSearchParams();
    if (state.currentFilters.source) {
        params.set("source", state.currentFilters.source);
    }
    if (state.currentFilters.destination) {
        params.set("destination", state.currentFilters.destination);
    }
    if (state.currentFilters.seats) {
        params.set("seats", state.currentFilters.seats);
    }

    const query = params.toString();

    try {
        const data = await api(`/api/rides${query ? `?${query}` : ""}`, { method: "GET" });
        state.rides = data.rides || [];
        renderRides();
    } catch (error) {
        showToast(error.message, true);
    }
}

function renderRides() {
    dom.ridesContainer.innerHTML = "";

    if (!state.rides.length) {
        dom.ridesContainer.innerHTML = "<div class='placeholder'>No rides found. Try changing filters or publish a new ride.</div>";
        return;
    }

    state.rides.forEach((ride) => {
        const isOwner = state.user && Number(state.user.id) === Number(ride.ownerId);
        const canBook = ride.availableSeats > 0 && !isOwner;
        const departure = ride.departureTime ? new Date(ride.departureTime).toLocaleString() : "Flexible";

        const card = document.createElement("article");
        card.className = "ride-card";
        card.innerHTML = `
            <div class="route-line">
                <span>${escapeHtml(ride.source)}</span>
                <span aria-hidden="true">to</span>
                <span>${escapeHtml(ride.destination)}</span>
            </div>
            <div class="meta-row"><span>Driver</span><strong>${escapeHtml(ride.ownerName || "Unknown")}</strong></div>
            <div class="meta-row"><span>Departure</span><strong>${escapeHtml(departure)}</strong></div>
            <div class="meta-row"><span>Fare per seat</span><strong>INR ${Number(ride.fare).toFixed(2)}</strong></div>
            <div class="meta-row"><span>Availability</span><strong>${ride.availableSeats} / ${ride.totalSeats}</strong></div>
            <div class="book-controls">
                <input id="seat-input-${ride.id}" type="number" min="1" max="${ride.availableSeats}" value="1" ${canBook ? "" : "disabled"}>
                <button class="btn ${canBook ? "btn-primary" : "btn-outline"}" data-book-ride="${ride.id}" ${canBook ? "" : "disabled"}>
                    ${isOwner ? "Your Ride" : (ride.availableSeats > 0 ? "Book" : "Full")}
                </button>
            </div>
        `;

        dom.ridesContainer.appendChild(card);
    });
}

async function bookRide(rideId, seats) {
    if (!state.user) {
        showToast("Please login first to book a ride.", true);
        return;
    }
    if (!Number.isFinite(seats) || seats < 1) {
        showToast("Please select a valid seat count.", true);
        return;
    }

    try {
        await api(`/api/rides/${rideId}/book`, {
            method: "POST",
            body: JSON.stringify({ seats })
        }, true);

        showToast("Ride booked successfully.");
        await Promise.all([loadRides(state.currentFilters), loadBookings(), loadStats()]);
    } catch (error) {
        showToast(error.message, true);
    }
}

async function loadBookings() {
    if (!state.user) {
        state.bookings = [];
        renderBookings();
        return;
    }

    try {
        const data = await api("/api/bookings/me", { method: "GET" }, true);
        state.bookings = data.bookings || [];
        renderBookings();
    } catch (error) {
        showToast(error.message, true);
    }
}

function renderBookings() {
    dom.bookingsContainer.innerHTML = "";

    if (!state.user) {
        dom.bookingsContainer.innerHTML = "<div class='placeholder'>Login to view and manage your bookings.</div>";
        return;
    }

    if (!state.bookings.length) {
        dom.bookingsContainer.innerHTML = "<div class='placeholder'>No bookings yet. Find a ride and reserve your seat.</div>";
        return;
    }

    state.bookings.forEach((booking) => {
        const canCancel = String(booking.status).toUpperCase() === "CONFIRMED";
        const departure = booking.departureTime ? new Date(booking.departureTime).toLocaleString() : "Flexible";

        const card = document.createElement("article");
        card.className = "booking-card";
        card.innerHTML = `
            <div class="route-line">
                <span>${escapeHtml(booking.source)}</span>
                <span aria-hidden="true">to</span>
                <span>${escapeHtml(booking.destination)}</span>
            </div>
            <div class="meta-row"><span>Status</span><strong>${escapeHtml(booking.status)}</strong></div>
            <div class="meta-row"><span>Seats</span><strong>${booking.seatsBooked}</strong></div>
            <div class="meta-row"><span>Total Fare</span><strong>INR ${Number(booking.totalFare).toFixed(2)}</strong></div>
            <div class="meta-row"><span>Departure</span><strong>${escapeHtml(departure)}</strong></div>
            <button class="btn ${canCancel ? "btn-danger" : "btn-outline"}" data-cancel-booking="${booking.id}" ${canCancel ? "" : "disabled"}>
                ${canCancel ? "Cancel Booking" : "Already Cancelled"}
            </button>
        `;
        dom.bookingsContainer.appendChild(card);
    });
}

async function cancelBooking(bookingId) {
    const allow = window.confirm("Cancel this booking? Seats will be returned to the ride.");
    if (!allow) {
        return;
    }

    try {
        await api(`/api/bookings/${bookingId}`, { method: "DELETE" }, true);
        showToast("Booking cancelled.");
        await Promise.all([loadBookings(), loadRides(state.currentFilters), loadStats()]);
    } catch (error) {
        showToast(error.message, true);
    }
}

function setLoggedInMode() {
    dom.userPill.textContent = `Signed in as ${state.user.name}`;
    dom.logoutBtn.classList.remove("hidden");
    dom.authNotice.textContent = "You are logged in. You can now publish rides and book instantly.";
}

function setGuestMode() {
    dom.userPill.textContent = "Guest mode";
    dom.logoutBtn.classList.add("hidden");
    dom.authNotice.textContent = "Login or create an account to start booking.";
}

function switchAuthForm(mode) {
    const showLogin = mode === "login";
    dom.loginForm.classList.toggle("hidden", !showLogin);
    dom.signupForm.classList.toggle("hidden", showLogin);

    dom.loginTab.classList.toggle("active", showLogin);
    dom.signupTab.classList.toggle("active", !showLogin);
    dom.loginTab.setAttribute("aria-selected", String(showLogin));
    dom.signupTab.setAttribute("aria-selected", String(!showLogin));
}

function setToken(token) {
    state.token = token;
    localStorage.setItem("rideflow_token", token);
}

function clearToken() {
    state.token = null;
    localStorage.removeItem("rideflow_token");
}

async function api(path, options = {}, withAuth = false) {
    const headers = {
        "Content-Type": "application/json",
        ...(options.headers || {})
    };

    if (withAuth && state.token) {
        headers.Authorization = `Bearer ${state.token}`;
    }

    const response = await fetch(path, {
        ...options,
        headers
    });

    let data;
    const contentType = response.headers.get("content-type") || "";
    if (contentType.includes("application/json")) {
        data = await response.json();
    } else {
        data = { message: await response.text() };
    }

    if (!response.ok) {
        const message = data && data.message ? data.message : "Request failed.";
        throw new Error(message);
    }

    return data;
}

function showToast(message, isError = false) {
    dom.toast.textContent = message;
    dom.toast.style.background = isError ? "#8f3030" : "#12343f";
    dom.toast.classList.add("show");

    if (toastTimer) {
        window.clearTimeout(toastTimer);
    }

    toastTimer = window.setTimeout(() => {
        dom.toast.classList.remove("show");
    }, 2600);
}

function escapeHtml(input) {
    return String(input ?? "")
        .replaceAll("&", "&amp;")
        .replaceAll("<", "&lt;")
        .replaceAll(">", "&gt;")
        .replaceAll('"', "&quot;")
        .replaceAll("'", "&#39;");
}
