import { useEffect, useState } from "react";
import {
  checkInAppointment,
  completeAppointment,
  createAppointment,
  fetchAppointmentHistory,
  fetchAppointments,
  fetchDoctorReport,
  fetchDoctors,
  fetchHealth,
  rescheduleAppointment,
} from "./api/appointmentsApi";
import AppointmentFilters from "./components/AppointmentFilters";
import AppointmentTable from "./components/AppointmentTable";
import CompleteModal from "./components/CompleteModal";
import DoctorReportCard from "./components/DoctorReportCard";
import HistoryPanel from "./components/HistoryPanel";
import RescheduleModal from "./components/RescheduleModal";

const SLOT_TIMES = [
  "08:00", "08:30", "09:00", "09:30", "10:00", "10:30", "11:00", "11:30",
  "13:30", "14:00", "14:30", "15:00", "15:30", "16:00", "16:30",
];

const INITIAL_FORM = {
  doctorId: "1",
  patientName: "",
  appointmentDate: "2026-12-28",
  startTime: "08:00",
};

const STATUS_LABELS = {
  BOOKED: "Đã đặt",
  CHECKED_IN: "Đã đến",
  COMPLETED: "Khám xong",
  CANCELLED: "Đã huỷ",
};

const money = (value) => `${Number(value || 0).toLocaleString("vi-VN")} VND`;

export default function App() {
  const [today, setToday] = useState("...");
  const [doctors, setDoctors] = useState([]);
  const [appointments, setAppointments] = useState([]);
  const [form, setForm] = useState(INITIAL_FORM);
  const [filters, setFilters] = useState({ status: "", specialty: "", patient: "" });
  const [arrivalTimes, setArrivalTimes] = useState({});
  const [rescheduleTarget, setRescheduleTarget] = useState(null);
  const [completeTarget, setCompleteTarget] = useState(null);
  const [historyView, setHistoryView] = useState(null);
  const [report, setReport] = useState(null);
  const [banner, setBanner] = useState(null);

  async function refreshList(nextFilters = filters) {
    try {
      const [healthData, listData] = await Promise.all([fetchHealth(), fetchAppointments(nextFilters)]);
      setToday(healthData.today);
      setAppointments(listData.appointments);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  useEffect(() => {
    refreshList();
    fetchDoctors()
      .then((data) => setDoctors(data.doctors))
      .catch((err) => setBanner({ type: "err", text: err.message }));
  }, []);

  async function handleCreate(event) {
    event.preventDefault();
    try {
      const data = await createAppointment({ ...form, doctorId: Number(form.doctorId) });
      setBanner({ type: "ok", text: `Đã đặt lịch #${data.appointment.id}` });
      setForm(INITIAL_FORM);
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleRescheduleSubmit(appointmentId, payload) {
    try {
      const data = await rescheduleAppointment(appointmentId, payload);
      setBanner({
        type: "ok",
        text: `Đã đổi lịch #${data.appointment.id} sang ${data.appointment.appointmentDate} ${data.appointment.startTime} · Phí đổi: ${money(data.fee)}`,
      });
      setRescheduleTarget(null);
      setHistoryView({ appointment: data.appointment, history: data.history });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleViewHistory(appointment) {
    try {
      const data = await fetchAppointmentHistory(appointment.id);
      setHistoryView({ appointment, history: data.history });
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleCompleteSubmit(appointmentId, payload) {
    try {
      const data = await completeAppointment(appointmentId, payload);
      const appt = data.appointment;
      setBanner({
        type: "ok",
        text: `Đã hoàn tất lịch #${appt.id} · Giảm giá: ${money(appt.discountAmount)} · Tổng thu: ${money(appt.totalAmount)}`,
      });
      setCompleteTarget(null);
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleLoadReport(range) {
    try {
      const data = await fetchDoctorReport(range);
      setReport(data);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function changeFilter(field, value) {
    const next = { ...filters, [field]: value };
    setFilters(next);
    refreshList(next);
  }

  function handleArrivalTimeChange(appointmentId, value) {
    setArrivalTimes((prev) => ({ ...prev, [appointmentId]: value }));
  }

  async function handleCheckIn(appointmentId) {
    const arrivalTime = (arrivalTimes[appointmentId] ?? "").trim();
    try {
      const data = await checkInAppointment(appointmentId, arrivalTime);
      setBanner({
        type: "ok",
        text: `Đã check-in lịch #${data.appointment.id} lúc ${data.appointment.arrivalTime}`,
      });
      setArrivalTimes((prev) => {
        const next = { ...prev };
        delete next[appointmentId];
        return next;
      });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleRescheduleSubmit(appointmentId, payload) {
    try {
      const data = await rescheduleAppointment(appointmentId, payload);
      setBanner({
        type: "ok",
        text: `Đã đổi lịch #${data.appointment.id} sang ${data.appointment.appointmentDate} ${data.appointment.startTime} · Phí đổi: ${money(data.fee)}`,
      });
      setRescheduleTarget(null);
      setHistoryView({ appointment: data.appointment, history: data.history });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleViewHistory(appointment) {
    try {
      const data = await fetchAppointmentHistory(appointment.id);
      setHistoryView({ appointment, history: data.history });
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleCompleteSubmit(appointmentId, payload) {
    try {
      const data = await completeAppointment(appointmentId, payload);
      const appt = data.appointment;
      setBanner({
        type: "ok",
        text: `Đã hoàn tất lịch #${appt.id} · Giảm giá: ${money(appt.discountAmount)} · Tổng thu: ${money(appt.totalAmount)}`,
      });
      setCompleteTarget(null);
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleLoadReport(range) {
    try {
      const data = await fetchDoctorReport(range);
      setReport(data);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  return (
    <div>
      <h1>ClinicQ</h1>
      <div className="meta">Quản lý lịch khám phòng khám · Ngày hệ thống: {today}</div>

      {banner && <div className={`banner ${banner.type}`}>{banner.text}</div>}

      <div className="card">
        <h3>Đặt lịch khám</h3>
        <form className="form-grid" onSubmit={handleCreate}>
          <select value={form.doctorId} onChange={(e) => setForm({ ...form, doctorId: e.target.value })}>
            {doctors.map((doctor) => (
              <option key={doctor.id} value={doctor.id}>
                {doctor.name} - {doctor.specialty} ({money(doctor.consultationFee)})
              </option>
            ))}
          </select>
          <input
            placeholder="Tên bệnh nhân"
            value={form.patientName}
            onChange={(e) => setForm({ ...form, patientName: e.target.value })}
          />
          <span />
          <label>
            Ngày hẹn{" "}
            <input type="date" value={form.appointmentDate} onChange={(e) => setForm({ ...form, appointmentDate: e.target.value })} />
          </label>
          <label>
            Giờ{" "}
            <select value={form.startTime} onChange={(e) => setForm({ ...form, startTime: e.target.value })}>
              {SLOT_TIMES.map((time) => (
                <option key={time} value={time}>{time}</option>
              ))}
            </select>
          </label>
          <button type="submit">Đặt lịch</button>
        </form>
      </div>

      <div className="card">
        <AppointmentFilters
          filters={filters}
          statusLabels={STATUS_LABELS}
          onChange={changeFilter}
        />
        <AppointmentTable
          appointments={appointments}
          statusLabels={STATUS_LABELS}
          formatMoney={money}
          arrivalTimes={arrivalTimes}
          onArrivalTimeChange={handleArrivalTimeChange}
          onCheckIn={handleCheckIn}
          onOpenReschedule={setRescheduleTarget}
          onViewHistory={handleViewHistory}
          onOpenComplete={setCompleteTarget}
        />
      </div>

      {historyView && (
        <HistoryPanel
          appointment={historyView.appointment}
          history={historyView.history}
          formatMoney={money}
          onClose={() => setHistoryView(null)}
        />
      )}

      <DoctorReportCard
        report={report}
        formatMoney={money}
        onLoadReport={handleLoadReport}
      />

      {rescheduleTarget && (
        <RescheduleModal
          appointment={rescheduleTarget}
          slotTimes={SLOT_TIMES}
          onSubmit={handleRescheduleSubmit}
          onClose={() => setRescheduleTarget(null)}
        />
      )}

      {completeTarget && (
        <CompleteModal
          appointment={completeTarget}
          formatMoney={money}
          onSubmit={handleCompleteSubmit}
          onClose={() => setCompleteTarget(null)}
        />
      )}
    </div>
  );
}
