async function parseResponse(res) {
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    throw new Error(data.error || `Request failed (${res.status})`);
  }
  return data;
}

export async function fetchHealth() {
  return parseResponse(await fetch("/api/health"));
}

export async function fetchDoctors() {
  return parseResponse(await fetch("/api/doctors"));
}

export async function fetchAppointments({ status = "", patient = "", specialty = "" } = {}) {
  const params = new URLSearchParams();
  if (status) params.set("status", status);
  if (patient !== "") params.set("patient", patient);
  if (specialty) params.set("specialty", specialty);
  const query = params.toString();
  return parseResponse(await fetch(`/api/appointments${query ? `?${query}` : ""}`));
}

export async function createAppointment(payload) {
  return parseResponse(
    await fetch("/api/appointments", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    })
  );
}

export async function checkInAppointment(id, arrivalTime) {
  return parseResponse(
    await fetch(`/api/appointments/${id}/check-in`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ arrivalTime }),
    })
  );
}

export async function rescheduleAppointment(id, payload) {
  return parseResponse(
    await fetch(`/api/appointments/${id}/reschedule`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    })
  );
}

export async function fetchAppointmentHistory(id) {
  return parseResponse(await fetch(`/api/appointments/${id}/history`));
}

export async function completeAppointment(id, { serviceFee, discountCode }) {
  let normalizedFee = null;
  if (serviceFee !== "" && serviceFee !== null && serviceFee !== undefined) {
    normalizedFee =
      typeof serviceFee === "string" && /^\d+$/.test(serviceFee)
        ? Number(serviceFee)
        : serviceFee;
  }
  return parseResponse(
    await fetch(`/api/appointments/${id}/complete`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ serviceFee: normalizedFee, discountCode }),
    })
  );
}

export async function fetchDoctorReport({ from, to }) {
  const params = new URLSearchParams();
  if (from) params.set("from", from);
  if (to) params.set("to", to);
  return parseResponse(await fetch(`/api/reports/doctors?${params.toString()}`));
}
