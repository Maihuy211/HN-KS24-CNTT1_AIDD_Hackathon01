import { useState } from "react";

export default function RescheduleModal({ appointment, slotTimes, onSubmit, onClose }) {
  const [newDate, setNewDate] = useState(appointment.appointmentDate || "");
  const [newStartTime, setNewStartTime] = useState(appointment.startTime || slotTimes[0]);

  function handleSubmit(event) {
    event.preventDefault();
    onSubmit(appointment.id, { newDate, newStartTime });
  }

  return (
    <div className="modal-backdrop">
      <div className="modal-card">
        <h3>Đổi lịch khám #{appointment.id}</h3>
        <p className="meta">
          Bệnh nhân: <strong>{appointment.patientName}</strong> · Bác sĩ:{" "}
          <strong>{appointment.doctor?.name}</strong> · Hiện tại: {appointment.appointmentDate}{" "}
          {appointment.startTime} (Đã đổi: {appointment.rescheduleCount}/2)
        </p>
        <form onSubmit={handleSubmit} className="modal-form">
          <label>
            Ngày mới
            <input
              type="date"
              value={newDate}
              onChange={(e) => setNewDate(e.target.value)}
              required
            />
          </label>
          <label>
            Giờ mới
            <select value={newStartTime} onChange={(e) => setNewStartTime(e.target.value)}>
              {slotTimes.map((time) => (
                <option key={time} value={time}>
                  {time}
                </option>
              ))}
            </select>
          </label>
          <div className="modal-actions">
            <button type="button" className="secondary" onClick={onClose}>
              Huỷ
            </button>
            <button type="submit">Xác nhận đổi lịch</button>
          </div>
        </form>
      </div>
    </div>
  );
}
