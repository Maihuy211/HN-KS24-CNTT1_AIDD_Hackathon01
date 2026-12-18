export default function HistoryPanel({ appointment, history, formatMoney, onClose }) {
  return (
    <div className="card">
      <div className="panel-header">
        <h3>
          Lịch sử đổi lịch #{appointment.id} — {appointment.patientName}
        </h3>
        <button type="button" className="secondary" onClick={onClose}>
          Đóng
        </button>
      </div>
      {history.length === 0 ? (
        <div className="empty-cell">Chưa có lịch sử đổi lịch nào cho lịch hẹn này.</div>
      ) : (
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Lần</th>
                <th>Ngày cũ</th>
                <th>Giờ cũ</th>
                <th>Ngày mới</th>
                <th>Giờ mới</th>
                <th>Phí đổi</th>
                <th>Ngày thực hiện</th>
              </tr>
            </thead>
            <tbody>
              {history.map((item, index) => (
                <tr key={item.id}>
                  <td>{index + 1}</td>
                  <td>{item.oldDate}</td>
                  <td>{item.oldStartTime}</td>
                  <td>{item.newDate}</td>
                  <td>{item.newStartTime}</td>
                  <td>{formatMoney(item.fee)}</td>
                  <td>{item.rescheduledDate}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
