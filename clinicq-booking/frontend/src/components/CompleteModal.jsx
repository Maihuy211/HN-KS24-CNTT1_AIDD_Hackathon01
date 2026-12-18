import { useState } from "react";

export default function CompleteModal({ appointment, formatMoney, onSubmit, onClose }) {
  const [serviceFee, setServiceFee] = useState("0");
  const [discountCode, setDiscountCode] = useState("");

  function handleSubmit(event) {
    event.preventDefault();
    onSubmit(appointment.id, { serviceFee, discountCode });
  }

  return (
    <div className="modal-backdrop">
      <div className="modal-card">
        <h3>Hoàn tất khám #{appointment.id}</h3>
        <p className="meta">
          Bệnh nhân: <strong>{appointment.patientName}</strong> · Phí khám:{" "}
          <strong>{formatMoney(appointment.consultationFee)}</strong> · Phí đổi lịch:{" "}
          <strong>{formatMoney(appointment.rescheduleFee)}</strong>
        </p>
        <form onSubmit={handleSubmit} className="modal-form">
          <label>
            Phí dịch vụ thêm (VND)
            <input
              type="text"
              inputMode="numeric"
              value={serviceFee}
              onChange={(e) => setServiceFee(e.target.value)}
            />
          </label>
          <label>
            Mã giảm giá (tuỳ chọn, VD: HEALTH10)
            <input
              type="text"
              placeholder="HEALTH10"
              value={discountCode}
              onChange={(e) => setDiscountCode(e.target.value)}
            />
          </label>
          <div className="modal-actions">
            <button type="button" className="secondary" onClick={onClose}>
              Huỷ
            </button>
            <button type="submit">Xác nhận hoàn tất</button>
          </div>
        </form>
      </div>
    </div>
  );
}
