import { useState } from "react";

export default function DoctorReportCard({ report, formatMoney, onLoadReport }) {
  const [from, setFrom] = useState("2026-12-01");
  const [to, setTo] = useState("2026-12-31");

  function handleSubmit(event) {
    event.preventDefault();
    onLoadReport({ from, to });
  }

  return (
    <div className="card">
      <h3>Báo cáo theo bác sĩ</h3>
      <form className="filter-row" onSubmit={handleSubmit}>
        <label>
          Từ ngày{" "}
          <input type="date" value={from} onChange={(e) => setFrom(e.target.value)} />
        </label>
        <label>
          Đến ngày{" "}
          <input type="date" value={to} onChange={(e) => setTo(e.target.value)} />
        </label>
        <button type="submit">Xem báo cáo</button>
      </form>

      {report && (
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>ID</th>
                <th>Bác sĩ</th>
                <th>Chuyên khoa</th>
                <th>Lượt khám xong</th>
                <th>Lịch bị huỷ</th>
                <th>Doanh thu</th>
              </tr>
            </thead>
            <tbody>
              {report.doctors.map((row) => (
                <tr key={row.doctorId}>
                  <td>{row.doctorId}</td>
                  <td>{row.doctorName}</td>
                  <td>{row.specialty}</td>
                  <td>{row.completedCount}</td>
                  <td>{row.cancelledCount}</td>
                  <td>{formatMoney(row.revenue)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
