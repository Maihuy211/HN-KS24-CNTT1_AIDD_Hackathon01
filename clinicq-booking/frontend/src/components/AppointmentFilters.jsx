export const SPECIALTY_OPTIONS = [
  { value: "GENERAL", label: "GENERAL - Nội tổng quát" },
  { value: "PEDIATRICS", label: "PEDIATRICS - Nhi khoa" },
  { value: "DERMATOLOGY", label: "DERMATOLOGY - Da liễu" },
];

export default function AppointmentFilters({ filters, statusLabels, onChange }) {
  return (
    <div className="filter-row">
      <select
        aria-label="Lọc theo trạng thái"
        value={filters.status}
        onChange={(e) => onChange("status", e.target.value)}
      >
        <option value="">Tất cả trạng thái</option>
        {Object.entries(statusLabels).map(([value, label]) => (
          <option key={value} value={value}>{label}</option>
        ))}
      </select>

      <select
        aria-label="Lọc theo chuyên khoa"
        value={filters.specialty}
        onChange={(e) => onChange("specialty", e.target.value)}
      >
        <option value="">Tất cả chuyên khoa</option>
        {SPECIALTY_OPTIONS.map((item) => (
          <option key={item.value} value={item.value}>{item.label}</option>
        ))}
      </select>

      <input
        aria-label="Tìm tên bệnh nhân"
        placeholder="Tìm tên bệnh nhân"
        value={filters.patient}
        onChange={(e) => onChange("patient", e.target.value)}
      />
    </div>
  );
}
