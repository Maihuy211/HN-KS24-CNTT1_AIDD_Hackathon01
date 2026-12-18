export default function AppointmentTable({
  appointments,
  statusLabels,
  formatMoney,
  arrivalTimes,
  onArrivalTimeChange,
  onCheckIn,
}) {
  return (
    <div className="table-wrap">
      <table>
        <thead>
          <tr>
            <th>ID</th>
            <th>Bác sĩ</th>
            <th>Chuyên khoa</th>
            <th>Bệnh nhân</th>
            <th>Ngày hẹn</th>
            <th>Giờ</th>
            <th>Phí khám</th>
            <th>Giờ đến</th>
            <th>Trạng thái</th>
            <th>Check-in</th>
          </tr>
        </thead>
        <tbody>
          {appointments.length === 0 ? (
            <tr>
              <td colSpan="10" className="empty-cell">Không có lịch khám phù hợp</td>
            </tr>
          ) : (
            appointments.map((appointment) => (
              <tr key={appointment.id}>
                <td>{appointment.id}</td>
                <td>{appointment.doctor?.name}</td>
                <td>{appointment.doctor?.specialty}</td>
                <td>{appointment.patientName}</td>
                <td>{appointment.appointmentDate}</td>
                <td>{appointment.startTime}</td>
                <td>{formatMoney(appointment.consultationFee)}</td>
                <td>{appointment.arrivalTime || "—"}</td>
                <td>{statusLabels[appointment.status] || appointment.status}</td>
                <td>
                  {appointment.status === "BOOKED" ? (
                    <div className="checkin-cell">
                      <input
                        type="text"
                        className="time-input"
                        placeholder="HH:mm"
                        maxLength={5}
                        aria-label={`Giờ đến lịch #${appointment.id}`}
                        value={arrivalTimes[appointment.id] ?? ""}
                        onChange={(e) => onArrivalTimeChange(appointment.id, e.target.value)}
                      />
                      <button
                        type="button"
                        onClick={() => onCheckIn(appointment.id)}
                      >
                        Check-in
                      </button>
                    </div>
                  ) : (
                    "—"
                  )}
                </td>
              </tr>
            ))
          )}
        </tbody>
      </table>
    </div>
  );
}
