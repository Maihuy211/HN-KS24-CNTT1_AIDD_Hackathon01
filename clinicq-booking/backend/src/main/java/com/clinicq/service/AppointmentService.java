package com.clinicq.service;

import com.clinicq.dto.CheckInRequest;
import com.clinicq.dto.CompleteAppointmentRequest;
import com.clinicq.dto.CreateAppointmentRequest;
import com.clinicq.dto.DoctorReportRow;
import com.clinicq.dto.RescheduleRequest;
import com.clinicq.exception.ApiException;
import com.clinicq.model.Appointment;
import com.clinicq.model.AppointmentStatus;
import com.clinicq.model.Doctor;
import com.clinicq.model.RescheduleHistory;
import com.clinicq.model.Specialty;
import com.clinicq.repository.AppointmentRepository;
import com.clinicq.repository.DoctorRepository;
import com.clinicq.repository.RescheduleHistoryRepository;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AppointmentService {
  public static final LocalTime MORNING_FIRST_SLOT = LocalTime.of(8, 0);
  public static final LocalTime MORNING_LAST_SLOT = LocalTime.of(11, 30);
  public static final LocalTime AFTERNOON_FIRST_SLOT = LocalTime.of(13, 30);
  public static final LocalTime AFTERNOON_LAST_SLOT = LocalTime.of(16, 30);
  public static final int MAX_CHECK_IN_LATE_MINUTES = 15;
  public static final int MAX_RESCHEDULE_COUNT = 2;
  public static final int MAX_RESCHEDULE_DAYS_AHEAD = 14;
  public static final int FREE_RESCHEDULE_NOTICE_DAYS = 3;
  public static final int SHORT_NOTICE_FEE_PERCENT = 15;
  public static final int SAME_DAY_FEE_PERCENT = 30;
  public static final String DISCOUNT_CODE = "HEALTH10";
  public static final int DISCOUNT_PERCENT = 10;
  public static final int MAX_DISCOUNT_AMOUNT = 50_000;
  /** Every status except CANCELLED keeps the doctor's slot. */
  private static final List<AppointmentStatus> SLOT_HOLDING_STATUSES =
      List.of(AppointmentStatus.BOOKED, AppointmentStatus.CHECKED_IN, AppointmentStatus.COMPLETED);

  private final AppointmentRepository appointmentRepository;
  private final DoctorRepository doctorRepository;
  private final RescheduleHistoryRepository rescheduleHistoryRepository;
  private final String configuredToday;

  public AppointmentService(
      AppointmentRepository appointmentRepository,
      DoctorRepository doctorRepository,
      RescheduleHistoryRepository rescheduleHistoryRepository,
      @Value("${clinicq.today:2026-12-23}") String configuredToday) {
    this.appointmentRepository = appointmentRepository;
    this.doctorRepository = doctorRepository;
    this.rescheduleHistoryRepository = rescheduleHistoryRepository;
    this.configuredToday = configuredToday;
  }

  public LocalDate getToday() {
    return LocalDate.parse(configuredToday);
  }

  public LocalDate parseStrictDate(String rawDate, String fieldName) {
    if (rawDate == null || !rawDate.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a valid YYYY-MM-DD date");
    }
    try {
      return LocalDate.parse(rawDate);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " is not a valid calendar date");
    }
  }

  /** Any real clock time written as HH:mm (00:00 - 23:59). */
  public LocalTime parseClockTime(String rawTime, String fieldName) {
    if (rawTime == null || !rawTime.matches("^\\d{2}:\\d{2}$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a valid HH:mm time");
    }
    try {
      return LocalTime.parse(rawTime);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " is not a valid time");
    }
  }

  /** A slot starts at :00 or :30, from 08:00 to 11:30 or from 13:30 to 16:30, and lasts 30 minutes. */
  public LocalTime parseSlotTime(String rawTime, String fieldName) {
    LocalTime time = parseClockTime(rawTime, fieldName);
    boolean onGrid = time.getMinute() == 0 || time.getMinute() == 30;
    boolean morning = !time.isBefore(MORNING_FIRST_SLOT) && !time.isAfter(MORNING_LAST_SLOT);
    boolean afternoon = !time.isBefore(AFTERNOON_FIRST_SLOT) && !time.isAfter(AFTERNOON_LAST_SLOT);
    if (!onGrid || !(morning || afternoon)) {
      throw new ApiException(HttpStatus.BAD_REQUEST,
          fieldName + " must be a slot at :00 or :30, 08:00-11:30 or 13:30-16:30");
    }
    return time;
  }

  public List<Doctor> listDoctors() {
    return doctorRepository.findAllByOrderByIdAsc();
  }

  public List<Appointment> listAppointments(
      String statusFilter, String patientFilter, String specialtyFilter) {
    AppointmentStatus status = null;
    if (statusFilter != null && !statusFilter.isEmpty()) {
      try {
        status = AppointmentStatus.valueOf(statusFilter);
      } catch (IllegalArgumentException ex) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid status filter");
      }
    }

    Specialty specialty = null;
    if (specialtyFilter != null && !specialtyFilter.isEmpty()) {
      try {
        specialty = Specialty.valueOf(specialtyFilter);
      } catch (IllegalArgumentException ex) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid specialty filter");
      }
    }

    String keyword = patientFilter == null ? "" : patientFilter.trim().toLowerCase(Locale.ROOT);

    List<Appointment> appointments = appointmentRepository.findAllByOrderByIdAsc();
    if (status != null) {
      final AppointmentStatus targetStatus = status;
      appointments = appointments.stream().filter(a -> a.getStatus() == targetStatus).toList();
    }
    if (!keyword.isEmpty()) {
      appointments = appointments.stream()
          .filter(a -> a.getPatientName() != null
              && a.getPatientName().toLowerCase(Locale.ROOT).contains(keyword))
          .toList();
    }
    if (specialty != null) {
      final Specialty targetSpecialty = specialty;
      appointments = appointments.stream()
          .filter(a -> a.getDoctor() != null && a.getDoctor().getSpecialty() == targetSpecialty)
          .toList();
    }
    return appointments;
  }

  private Appointment findAppointment(Long appointmentId) {
    return appointmentRepository.findById(appointmentId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Appointment not found"));
  }

  private boolean hasConflict(Long doctorId, Long ignoredAppointmentId, LocalDate date, LocalTime startTime) {
    return appointmentRepository
        .findByDoctorIdAndAppointmentDateAndStartTimeAndStatusIn(doctorId, date, startTime, SLOT_HOLDING_STATUSES)
        .stream()
        .anyMatch(other -> !Objects.equals(other.getId(), ignoredAppointmentId));
  }

  private int calculatePercentageRoundedToThousand(long baseAmount, int percent) {
    return (int) ((baseAmount * percent + 50_000L) / 100_000L * 1000L);
  }

  public Appointment createAppointment(CreateAppointmentRequest request) {
    if (request == null || request.getPatientName() == null || request.getPatientName().isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "patientName is required");
    }
    if (request.getDoctorId() == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "doctorId is required");
    }
    Doctor doctor = doctorRepository.findById(request.getDoctorId())
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Doctor not found"));
    LocalDate appointmentDate = parseStrictDate(request.getAppointmentDate(), "appointmentDate");
    LocalTime startTime = parseSlotTime(request.getStartTime(), "startTime");
    if (appointmentDate.isBefore(getToday())) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "appointmentDate cannot be in the past");
    }
    if (hasConflict(doctor.getId(), -1L, appointmentDate, startTime)) {
      throw new ApiException(HttpStatus.CONFLICT, "Doctor already has an appointment in this slot");
    }

    Appointment appointment = new Appointment();
    appointment.setDoctor(doctor);
    appointment.setPatientName(request.getPatientName().trim());
    appointment.setAppointmentDate(appointmentDate);
    appointment.setStartTime(startTime);
    appointment.setConsultationFee(doctor.getConsultationFee());
    appointment.setStatus(AppointmentStatus.BOOKED);
    return appointmentRepository.save(appointment);
  }

  @Transactional
  public Appointment checkIn(Long appointmentId, CheckInRequest request) {
    Appointment appointment = findAppointment(appointmentId);
    if (appointment.getStatus() != AppointmentStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED appointments can be checked in");
    }
    if (!appointment.getAppointmentDate().equals(getToday())) {
      throw new ApiException(HttpStatus.CONFLICT, "Check-in is only allowed on the appointment date");
    }
    LocalTime arrivalTime = parseClockTime(request != null ? request.getArrivalTime() : null, "arrivalTime");
    if (arrivalTime.isAfter(appointment.getStartTime().plusMinutes(MAX_CHECK_IN_LATE_MINUTES))) {
      throw new ApiException(
          HttpStatus.CONFLICT,
          "Patient arrived more than 15 minutes late; check-in is rejected. Please guide the patient to reschedule if eligible.");
    }
    appointment.setArrivalTime(arrivalTime);
    appointment.setStatus(AppointmentStatus.CHECKED_IN);
    return appointmentRepository.save(appointment);
  }

  @Transactional
  public Map<String, Object> rescheduleAppointment(Long appointmentId, RescheduleRequest request) {
    Appointment appointment = findAppointment(appointmentId);
    if (appointment.getStatus() != AppointmentStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED appointments can be rescheduled");
    }
    LocalDate today = getToday();
    LocalDate oldDate = appointment.getAppointmentDate();
    if (oldDate.isBefore(today)) {
      throw new ApiException(HttpStatus.CONFLICT, "Past appointments cannot be rescheduled");
    }
    if (appointment.getRescheduleCount() >= MAX_RESCHEDULE_COUNT) {
      throw new ApiException(HttpStatus.CONFLICT, "Maximum reschedule limit (2) reached");
    }

    LocalDate newDate = parseStrictDate(request != null ? request.getNewDate() : null, "newDate");
    LocalTime newStartTime = parseSlotTime(request != null ? request.getNewStartTime() : null, "newStartTime");
    if (!newDate.isAfter(today) || newDate.isAfter(today.plusDays(MAX_RESCHEDULE_DAYS_AHEAD))) {
      throw new ApiException(
          HttpStatus.BAD_REQUEST, "newDate must be after today and within 14 days from today");
    }
    LocalTime oldStartTime = appointment.getStartTime();
    if (newDate.equals(oldDate) && newStartTime.equals(oldStartTime)) {
      throw new ApiException(
          HttpStatus.BAD_REQUEST, "New date and time must be different from current appointment");
    }
    if (hasConflict(appointment.getDoctor().getId(), appointment.getId(), newDate, newStartTime)) {
      throw new ApiException(HttpStatus.CONFLICT, "Doctor already has an appointment in this slot");
    }

    long noticeDays = ChronoUnit.DAYS.between(today, oldDate);
    int percent;
    if (noticeDays >= FREE_RESCHEDULE_NOTICE_DAYS) {
      percent = 0;
    } else if (noticeDays >= 1) {
      percent = SHORT_NOTICE_FEE_PERCENT;
    } else {
      percent = SAME_DAY_FEE_PERCENT;
    }
    int fee = calculatePercentageRoundedToThousand(appointment.getConsultationFee(), percent);

    appointment.setAppointmentDate(newDate);
    appointment.setStartTime(newStartTime);
    appointment.setRescheduleCount(appointment.getRescheduleCount() + 1);
    appointment.setRescheduleFee(appointment.getRescheduleFee() + fee);
    Appointment saved = appointmentRepository.save(appointment);

    RescheduleHistory historyEntry = new RescheduleHistory();
    historyEntry.setAppointment(saved);
    historyEntry.setOldDate(oldDate);
    historyEntry.setOldStartTime(oldStartTime);
    historyEntry.setNewDate(newDate);
    historyEntry.setNewStartTime(newStartTime);
    historyEntry.setFee(fee);
    historyEntry.setRescheduledDate(today);
    rescheduleHistoryRepository.save(historyEntry);

    List<RescheduleHistory> history = rescheduleHistoryRepository.findByAppointmentIdOrderByIdAsc(saved.getId());
    return Map.of("appointment", saved, "fee", fee, "history", history);
  }

  public List<RescheduleHistory> getRescheduleHistory(Long appointmentId) {
    findAppointment(appointmentId);
    return rescheduleHistoryRepository.findByAppointmentIdOrderByIdAsc(appointmentId);
  }

  private int parseNonNegativeInt(Object raw, String fieldName) {
    if (raw == null) {
      return 0;
    }
    long value;
    if (raw instanceof Integer i) {
      value = i;
    } else if (raw instanceof Long l) {
      value = l;
    } else if (raw instanceof BigInteger bi) {
      try {
        value = bi.longValueExact();
      } catch (ArithmeticException ex) {
        throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a non-negative integer");
      }
    } else {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a non-negative integer");
    }
    if (value < 0 || value > Integer.MAX_VALUE) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a non-negative integer");
    }
    return (int) value;
  }

  @Transactional
  public Appointment completeAppointment(Long appointmentId, CompleteAppointmentRequest request) {
    Appointment appointment = findAppointment(appointmentId);
    if (appointment.getStatus() != AppointmentStatus.CHECKED_IN) {
      throw new ApiException(HttpStatus.CONFLICT, "Only CHECKED_IN appointments can be completed");
    }
    int serviceFee = parseNonNegativeInt(request != null ? request.getServiceFee() : null, "serviceFee");
    String rawCode = request != null ? request.getDiscountCode() : null;
    String appliedCode;
    if (rawCode == null || rawCode.isEmpty()) {
      appliedCode = null;
    } else if (DISCOUNT_CODE.equals(rawCode)) {
      appliedCode = DISCOUNT_CODE;
    } else {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid discountCode");
    }

    int discountAmount = 0;
    if (appliedCode != null) {
      long discountBase = (long) appointment.getConsultationFee() + serviceFee;
      int roundedDiscount = calculatePercentageRoundedToThousand(discountBase, DISCOUNT_PERCENT);
      discountAmount = Math.min(roundedDiscount, MAX_DISCOUNT_AMOUNT);
    }

    long total = (long) appointment.getConsultationFee()
        + appointment.getRescheduleFee()
        + serviceFee
        - discountAmount;

    appointment.setServiceFee(serviceFee);
    appointment.setDiscountCode(appliedCode);
    appointment.setDiscountAmount(discountAmount);
    appointment.setTotalAmount((int) total);
    appointment.setStatus(AppointmentStatus.COMPLETED);
    appointment.setCompletedDate(getToday());
    return appointmentRepository.save(appointment);
  }

  public Map<String, Object> getDoctorReport(String rawFrom, String rawTo) {
    LocalDate from = parseStrictDate(rawFrom, "from");
    LocalDate to = parseStrictDate(rawTo, "to");
    if (from.isAfter(to)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "from date must not be after to date");
    }
    Map<Long, DoctorReportRow> rows = new LinkedHashMap<>();
    for (Doctor doctor : doctorRepository.findAllByOrderByIdAsc()) {
      rows.put(
          doctor.getId(),
          new DoctorReportRow(doctor.getId(), doctor.getName(), doctor.getSpecialty(), 0, 0, 0L));
    }
    for (Appointment appointment : appointmentRepository.findByAppointmentDateBetween(from, to)) {
      DoctorReportRow row = rows.get(appointment.getDoctor().getId());
      if (row == null) {
        continue;
      }
      if (appointment.getStatus() == AppointmentStatus.COMPLETED) {
        row.incrementCompleted(appointment.getTotalAmount());
      } else if (appointment.getStatus() == AppointmentStatus.CANCELLED) {
        row.incrementCancelled();
      }
    }
    return Map.of("from", from.toString(), "to", to.toString(), "doctors", List.copyOf(rows.values()));
  }
}
