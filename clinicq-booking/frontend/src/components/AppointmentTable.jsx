export default function AppointmentTable({
  appointments,
  statusLabels,
  formatMoney,
  arrivalTimes,
  onArrivalTimeChange,
  onCheckIn,
  onOpenReschedule,
  onViewHistory,
  onOpenComplete,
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
            <th>Đổi lịch / Phí</th>
            <th>Giờ đến</th>
            <th>Tổng thu</th>
            <th>Trạng thái</th>
            <th>Thao tác</th>
          </tr>
        </thead>
        <tbody>
          {appointments.length === 0 ? (
            <tr>
              <td colSpan="12" className="empty-cell">Không có lịch khám phù hợp</td>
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
                <td>
                  {appointment.rescheduleCount > 0
                    ? `${appointment.rescheduleCount} lần (${formatMoney(appointment.rescheduleFee)})`
                    : "0"}
                </td>
                <td>{appointment.arrivalTime || "—"}</td>
                <td>
                  {appointment.status === "COMPLETED"
                    ? formatMoney(appointment.totalAmount)
                    : "—"}
                </td>
                <td>{statusLabels[appointment.status] || appointment.status}</td>
                <td>
                  <div className="actions-cell">
                    {appointment.status === "BOOKED" && (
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
                        <button
                          type="button"
                          className="secondary"
                          onClick={() => onOpenReschedule(appointment)}
                        >
                          Đổi lịch
                        </button>
                      </div>
                    )}
                    {appointment.status === "CHECKED_IN" && (
                      <button
                        type="button"
                        onClick={() => onOpenComplete(appointment)}
                      >
                        Hoàn tất
                      </button>
                    )}
                    <button
                      type="button"
                      className="secondary"
                      onClick={() => onViewHistory(appointment)}
                    >
                      Lịch sử
                    </button>
                  </div>
                </td>
              </tr>
            ))
          )}
        </tbody>
      </table>
    </div>
  );
}
