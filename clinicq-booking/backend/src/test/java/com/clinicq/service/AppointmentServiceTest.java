package com.clinicq.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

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
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class AppointmentServiceTest {
  @Mock
  private AppointmentRepository appointmentRepository;

  @Mock
  private DoctorRepository doctorRepository;

  @Mock
  private RescheduleHistoryRepository rescheduleHistoryRepository;

  private AppointmentService appointmentService;

  @BeforeEach
  void setUp() {
    appointmentService = new AppointmentService(
        appointmentRepository, doctorRepository, rescheduleHistoryRepository, "2026-12-23");
  }

  private Doctor makeDoctor(Long id, String name, Specialty specialty, int fee) {
    Doctor doctor = new Doctor();
    doctor.setId(id);
    doctor.setName(name);
    doctor.setSpecialty(specialty);
    doctor.setConsultationFee(fee);
    return doctor;
  }

  private Appointment makeAppointment(
      Long id, Doctor doctor, String patientName, LocalDate date, LocalTime startTime, AppointmentStatus status) {
    Appointment appointment = new Appointment();
    appointment.setId(id);
    appointment.setDoctor(doctor);
    appointment.setPatientName(patientName);
    appointment.setAppointmentDate(date);
    appointment.setStartTime(startTime);
    appointment.setConsultationFee(doctor.getConsultationFee());
    appointment.setStatus(status);
    return appointment;
  }

  @Test
  void listAppointments_trimsAndIgnoresCaseForPatientKeyword() {
    Doctor generalDoc = makeDoctor(1L, "Nguyen Thi Lan", Specialty.GENERAL, 150000);
    Doctor dermDoc = makeDoctor(6L, "Vo Ngoc Anh", Specialty.DERMATOLOGY, 320000);
    Appointment a1 = makeAppointment(1L, generalDoc, "Nguyen Van An", LocalDate.of(2026, 12, 23), LocalTime.of(8, 0), AppointmentStatus.BOOKED);
    Appointment a2 = makeAppointment(2L, generalDoc, "Tran Thi Bich", LocalDate.of(2026, 12, 23), LocalTime.of(9, 0), AppointmentStatus.BOOKED);
    Appointment a8 = makeAppointment(8L, dermDoc, "Nguyen Thu Ha", LocalDate.of(2026, 12, 28), LocalTime.of(15, 0), AppointmentStatus.BOOKED);
    when(appointmentRepository.findAllByOrderByIdAsc()).thenReturn(List.of(a1, a2, a8));

    List<Appointment> result = appointmentService.listAppointments(null, "  nGuYeN  ", null);

    assertEquals(List.of(a1, a8), result);
  }

  @Test
  void listAppointments_blankPatientKeywordDoesNotFilter() {
    Doctor generalDoc = makeDoctor(1L, "Nguyen Thi Lan", Specialty.GENERAL, 150000);
    Appointment a1 = makeAppointment(1L, generalDoc, "Nguyen Van An", LocalDate.of(2026, 12, 23), LocalTime.of(8, 0), AppointmentStatus.BOOKED);
    Appointment a2 = makeAppointment(2L, generalDoc, "Tran Thi Bich", LocalDate.of(2026, 12, 23), LocalTime.of(9, 0), AppointmentStatus.BOOKED);
    when(appointmentRepository.findAllByOrderByIdAsc()).thenReturn(List.of(a1, a2));

    assertEquals(List.of(a1, a2), appointmentService.listAppointments("", "   ", ""));
    assertEquals(List.of(a1, a2), appointmentService.listAppointments(null, "", null));
  }

  @Test
  void listAppointments_filtersBySpecialtyAndCombinesWithStatusAndPatient() {
    Doctor pedDoc = makeDoctor(4L, "Pham Thu Trang", Specialty.PEDIATRICS, 230000);
    Doctor generalDoc = makeDoctor(1L, "Nguyen Thi Lan", Specialty.GENERAL, 150000);
    Appointment match = makeAppointment(4L, pedDoc, "Pham Minh Chau", LocalDate.of(2026, 12, 24), LocalTime.of(9, 0), AppointmentStatus.BOOKED);
    Appointment wrongStatus = makeAppointment(5L, pedDoc, "Pham Gia Huy", LocalDate.of(2026, 12, 24), LocalTime.of(10, 0), AppointmentStatus.CANCELLED);
    Appointment wrongSpecialty = makeAppointment(6L, generalDoc, "Pham Van Dung", LocalDate.of(2026, 12, 24), LocalTime.of(11, 0), AppointmentStatus.BOOKED);
    when(appointmentRepository.findAllByOrderByIdAsc()).thenReturn(List.of(match, wrongStatus, wrongSpecialty));

    List<Appointment> result = appointmentService.listAppointments("BOOKED", "  PHAM ", "PEDIATRICS");

    assertEquals(List.of(match), result);
  }

  @Test
  void listAppointments_invalidSpecialtyThrowsBadRequest() {
    for (String badSpecialty : List.of("CARDIOLOGY", "general", "   ")) {
      ApiException ex = assertThrows(
          ApiException.class,
          () -> appointmentService.listAppointments(null, null, badSpecialty)
      );
      assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }
  }

  @Test
  void listAppointments_invalidStatusThrowsBadRequest() {
    ApiException ex = assertThrows(
        ApiException.class,
        () -> appointmentService.listAppointments("UNKNOWN", null, null)
    );
    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
  }

  @Test
  void createAppointment_usesDoctorFeeAndBlocksDuplicateSlot() {
    Doctor doc = makeDoctor(10L, "Doctor Alpha", Specialty.GENERAL, 215000);
    when(doctorRepository.findById(10L)).thenReturn(Optional.of(doc));
    when(appointmentRepository.findByDoctorIdAndAppointmentDateAndStartTimeAndStatusIn(
        eq(10L), eq(LocalDate.of(2026, 12, 24)), eq(LocalTime.of(9, 0)), anyList()))
        .thenReturn(List.of());
    when(appointmentRepository.save(any(Appointment.class))).thenAnswer(inv -> inv.getArgument(0));

    CreateAppointmentRequest req = new CreateAppointmentRequest();
    req.setDoctorId(10L);
    req.setPatientName("  Tran Minh  ");
    req.setAppointmentDate("2026-12-24");
    req.setStartTime("09:00");

    Appointment created = appointmentService.createAppointment(req);
    assertEquals(215000, created.getConsultationFee());
    assertEquals("Tran Minh", created.getPatientName());
    assertEquals(AppointmentStatus.BOOKED, created.getStatus());

    when(appointmentRepository.findByDoctorIdAndAppointmentDateAndStartTimeAndStatusIn(
        eq(10L), eq(LocalDate.of(2026, 12, 24)), eq(LocalTime.of(9, 0)), anyList()))
        .thenReturn(List.of(created));
    ApiException conflict = assertThrows(ApiException.class, () -> appointmentService.createAppointment(req));
    assertEquals(HttpStatus.CONFLICT, conflict.getStatus());
  }

  @Test
  void checkIn_allowsEarlyOnTimeAndUpTo15MinutesLate() {
    Doctor doc = makeDoctor(1L, "Doctor A", Specialty.GENERAL, 150000);
    LocalDate today = LocalDate.of(2026, 12, 23);
    when(appointmentRepository.save(any(Appointment.class))).thenAnswer(inv -> inv.getArgument(0));

    Appointment earlyAppt = makeAppointment(1L, doc, "Patient 1", today, LocalTime.of(8, 0), AppointmentStatus.BOOKED);
    when(appointmentRepository.findById(1L)).thenReturn(Optional.of(earlyAppt));
    CheckInRequest earlyReq = new CheckInRequest();
    earlyReq.setArrivalTime("07:55");
    Appointment earlySaved = appointmentService.checkIn(1L, earlyReq);
    assertEquals(AppointmentStatus.CHECKED_IN, earlySaved.getStatus());
    assertEquals(LocalTime.of(7, 55), earlySaved.getArrivalTime());

    Appointment onTimeAppt = makeAppointment(2L, doc, "Patient 2", today, LocalTime.of(9, 0), AppointmentStatus.BOOKED);
    when(appointmentRepository.findById(2L)).thenReturn(Optional.of(onTimeAppt));
    CheckInRequest onTimeReq = new CheckInRequest();
    onTimeReq.setArrivalTime("09:00");
    Appointment onTimeSaved = appointmentService.checkIn(2L, onTimeReq);
    assertEquals(AppointmentStatus.CHECKED_IN, onTimeSaved.getStatus());
    assertEquals(LocalTime.of(9, 0), onTimeSaved.getArrivalTime());

    Appointment edge15Appt = makeAppointment(12L, doc, "Patient 12", today, LocalTime.of(10, 30), AppointmentStatus.BOOKED);
    when(appointmentRepository.findById(12L)).thenReturn(Optional.of(edge15Appt));
    CheckInRequest edge15Req = new CheckInRequest();
    edge15Req.setArrivalTime("10:45");
    Appointment edge15Saved = appointmentService.checkIn(12L, edge15Req);
    assertEquals(AppointmentStatus.CHECKED_IN, edge15Saved.getStatus());
    assertEquals(LocalTime.of(10, 45), edge15Saved.getArrivalTime());
  }

  @Test
  void checkIn_rejectsMoreThan15MinutesLateWith409AndKeepsBooked() {
    Doctor doc = makeDoctor(1L, "Doctor A", Specialty.GENERAL, 150000);
    LocalDate today = LocalDate.of(2026, 12, 23);
    Appointment appt = makeAppointment(12L, doc, "Ly Thanh Tung", today, LocalTime.of(10, 30), AppointmentStatus.BOOKED);
    when(appointmentRepository.findById(12L)).thenReturn(Optional.of(appt));

    for (String lateTime : List.of("10:46", "10:50")) {
      CheckInRequest req = new CheckInRequest();
      req.setArrivalTime(lateTime);
      ApiException ex = assertThrows(ApiException.class, () -> appointmentService.checkIn(12L, req));
      assertEquals(HttpStatus.CONFLICT, ex.getStatus());
      assertEquals(AppointmentStatus.BOOKED, appt.getStatus());
      assertNull(appt.getArrivalTime());
      assertEquals(0, appt.getRescheduleFee());
    }
    verify(appointmentRepository, never()).save(any());
  }

  @Test
  void checkIn_nonExistentThrows404() {
    when(appointmentRepository.findById(999L)).thenReturn(Optional.empty());
    CheckInRequest req = new CheckInRequest();
    req.setArrivalTime("08:00");

    ApiException ex = assertThrows(ApiException.class, () -> appointmentService.checkIn(999L, req));
    assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
  }

  @Test
  void checkIn_nonBookedThrows409() {
    Doctor doc = makeDoctor(1L, "Doctor A", Specialty.GENERAL, 150000);
    LocalDate today = LocalDate.of(2026, 12, 23);
    CheckInRequest req = new CheckInRequest();
    req.setArrivalTime("08:00");

    for (AppointmentStatus badStatus : List.of(
        AppointmentStatus.CHECKED_IN, AppointmentStatus.COMPLETED, AppointmentStatus.CANCELLED)) {
      Appointment appt = makeAppointment(3L, doc, "Patient", today, LocalTime.of(8, 30), badStatus);
      when(appointmentRepository.findById(3L)).thenReturn(Optional.of(appt));

      ApiException ex = assertThrows(ApiException.class, () -> appointmentService.checkIn(3L, req));
      assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    }
    verify(appointmentRepository, never()).save(any());
  }

  @Test
  void checkIn_differentDateThrows409() {
    Doctor doc = makeDoctor(4L, "Doctor B", Specialty.PEDIATRICS, 230000);
    CheckInRequest req = new CheckInRequest();
    req.setArrivalTime("09:00");

    for (LocalDate wrongDate : List.of(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 24))) {
      Appointment appt = makeAppointment(4L, doc, "Patient", wrongDate, LocalTime.of(9, 0), AppointmentStatus.BOOKED);
      when(appointmentRepository.findById(4L)).thenReturn(Optional.of(appt));

      ApiException ex = assertThrows(ApiException.class, () -> appointmentService.checkIn(4L, req));
      assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    }
    verify(appointmentRepository, never()).save(any());
  }

  @Test
  void checkIn_invalidOrMissingArrivalTimeThrows400() {
    Doctor doc = makeDoctor(6L, "Doctor C", Specialty.DERMATOLOGY, 320000);
    Appointment appt = makeAppointment(
        20L, doc, "Lam Gia Han", LocalDate.of(2026, 12, 23), LocalTime.of(16, 0), AppointmentStatus.BOOKED);
    when(appointmentRepository.findById(20L)).thenReturn(Optional.of(appt));

    ApiException nullReqEx = assertThrows(ApiException.class, () -> appointmentService.checkIn(20L, null));
    assertEquals(HttpStatus.BAD_REQUEST, nullReqEx.getStatus());

    for (String badTime : java.util.Arrays.asList(null, "", "   ", "8:00", "25:00", "08:60", "abc")) {
      CheckInRequest req = new CheckInRequest();
      req.setArrivalTime(badTime);
      ApiException ex = assertThrows(ApiException.class, () -> appointmentService.checkIn(20L, req));
      assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }
    verify(appointmentRepository, never()).save(any());
  }

  private RescheduleRequest makeRescheduleRequest(String newDate, String newStartTime) {
    RescheduleRequest req = new RescheduleRequest();
    req.setNewDate(newDate);
    req.setNewStartTime(newStartTime);
    return req;
  }

  @Test
  void reschedule_notice3DaysOrMoreIsFreeAndSavesHistory() {
    Doctor doc = makeDoctor(5L, "Hoang Duc Minh", Specialty.DERMATOLOGY, 250000);
    Appointment appt = makeAppointment(
        21L, doc, "Patient", LocalDate.of(2026, 12, 26), LocalTime.of(9, 0), AppointmentStatus.BOOKED);
    when(appointmentRepository.findById(21L)).thenReturn(Optional.of(appt));
    when(appointmentRepository.findByDoctorIdAndAppointmentDateAndStartTimeAndStatusIn(
        eq(5L), eq(LocalDate.of(2026, 12, 29)), eq(LocalTime.of(14, 0)), any()))
        .thenReturn(List.of());
    when(appointmentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    when(rescheduleHistoryRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    RescheduleHistory savedHist = new RescheduleHistory();
    savedHist.setId(1L);
    savedHist.setAppointment(appt);
    savedHist.setOldDate(LocalDate.of(2026, 12, 26));
    savedHist.setOldStartTime(LocalTime.of(9, 0));
    savedHist.setNewDate(LocalDate.of(2026, 12, 29));
    savedHist.setNewStartTime(LocalTime.of(14, 0));
    savedHist.setFee(0);
    savedHist.setRescheduledDate(LocalDate.of(2026, 12, 23));
    when(rescheduleHistoryRepository.findByAppointmentIdOrderByIdAsc(21L)).thenReturn(List.of(savedHist));

    Map<String, Object> result = appointmentService.rescheduleAppointment(
        21L, makeRescheduleRequest("2026-12-29", "14:00"));

    assertEquals(0, result.get("fee"));
    assertEquals(1, appt.getRescheduleCount());
    assertEquals(0, appt.getRescheduleFee());
    assertEquals(LocalDate.of(2026, 12, 29), appt.getAppointmentDate());
    assertEquals(LocalTime.of(14, 0), appt.getStartTime());
    assertSame(doc, appt.getDoctor());
    assertEquals(250000, appt.getConsultationFee());
    assertEquals(List.of(savedHist), result.get("history"));
    verify(rescheduleHistoryRepository).save(any(RescheduleHistory.class));
  }

  @Test
  void reschedule_notice1Or2DaysCharges15PercentRoundedToThousand() {
    Doctor doc1 = makeDoctor(4L, "Pham Thu Trang", Specialty.PEDIATRICS, 230000);
    Appointment appt1 = makeAppointment(
        4L, doc1, "Pham Minh Chau", LocalDate.of(2026, 12, 24), LocalTime.of(9, 0), AppointmentStatus.BOOKED);
    when(appointmentRepository.findById(4L)).thenReturn(Optional.of(appt1));
    when(appointmentRepository.findByDoctorIdAndAppointmentDateAndStartTimeAndStatusIn(
        any(), any(), any(), any())).thenReturn(List.of());
    when(appointmentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    when(rescheduleHistoryRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    when(rescheduleHistoryRepository.findByAppointmentIdOrderByIdAsc(4L)).thenReturn(List.of());

    Map<String, Object> res1 = appointmentService.rescheduleAppointment(
        4L, makeRescheduleRequest("2026-12-28", "10:00"));
    assertEquals(35000, res1.get("fee")); // 230000 * 15% = 34500 -> 35000

    Doctor doc2 = makeDoctor(9L, "Test Doc", Specialty.GENERAL, 215000);
    Appointment appt2 = makeAppointment(
        99L, doc2, "Patient B", LocalDate.of(2026, 12, 25), LocalTime.of(8, 0), AppointmentStatus.BOOKED);
    when(appointmentRepository.findById(99L)).thenReturn(Optional.of(appt2));
    when(rescheduleHistoryRepository.findByAppointmentIdOrderByIdAsc(99L)).thenReturn(List.of());

    Map<String, Object> res2 = appointmentService.rescheduleAppointment(
        99L, makeRescheduleRequest("2026-12-29", "08:30"));
    assertEquals(32000, res2.get("fee")); // 215000 * 15% = 32250 -> 32000
  }

  @Test
  void reschedule_sameDayCharges30PercentRoundedToThousand() {
    Doctor doc = makeDoctor(2L, "Tran Van Hung", Specialty.GENERAL, 185000);
    Appointment appt = makeAppointment(
        2L, doc, "Tran Thi Bich", LocalDate.of(2026, 12, 23), LocalTime.of(9, 0), AppointmentStatus.BOOKED);
    when(appointmentRepository.findById(2L)).thenReturn(Optional.of(appt));
    when(appointmentRepository.findByDoctorIdAndAppointmentDateAndStartTimeAndStatusIn(
        any(), any(), any(), any())).thenReturn(List.of());
    when(appointmentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    when(rescheduleHistoryRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    when(rescheduleHistoryRepository.findByAppointmentIdOrderByIdAsc(2L)).thenReturn(List.of());

    Map<String, Object> res = appointmentService.rescheduleAppointment(
        2L, makeRescheduleRequest("2026-12-24", "09:00"));
    assertEquals(56000, res.get("fee")); // 185000 * 30% = 55500 -> 56000
  }

  @Test
  void reschedule_secondAttemptSucceedsAndAccumulatesFeeThirdThrows409() {
    Doctor doc = makeDoctor(3L, "Le Minh Tuan", Specialty.PEDIATRICS, 200000);
    Appointment appt = makeAppointment(
        21L, doc, "Patient", LocalDate.of(2026, 12, 25), LocalTime.of(10, 0), AppointmentStatus.BOOKED);
    appt.setRescheduleCount(1);
    appt.setRescheduleFee(30000);

    when(appointmentRepository.findById(21L)).thenReturn(Optional.of(appt));
    when(appointmentRepository.findByDoctorIdAndAppointmentDateAndStartTimeAndStatusIn(
        any(), any(), any(), any())).thenReturn(List.of());
    when(appointmentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    when(rescheduleHistoryRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    when(rescheduleHistoryRepository.findByAppointmentIdOrderByIdAsc(21L)).thenReturn(List.of());

    Map<String, Object> res = appointmentService.rescheduleAppointment(
        21L, makeRescheduleRequest("2026-12-31", "14:00"));
    assertEquals(30000, res.get("fee")); // 200000 * 15% = 30000
    assertEquals(2, appt.getRescheduleCount());
    assertEquals(60000, appt.getRescheduleFee());

    ApiException thirdEx = assertThrows(
        ApiException.class,
        () -> appointmentService.rescheduleAppointment(21L, makeRescheduleRequest("2027-01-02", "10:00")));
    assertEquals(HttpStatus.CONFLICT, thirdEx.getStatus());
  }

  @Test
  void reschedule_ignoresCancelledAndSelfButBlocksHeldSlot() {
    Doctor doc = makeDoctor(5L, "Hoang Duc Minh", Specialty.DERMATOLOGY, 250000);
    Appointment appt = makeAppointment(
        6L, doc, "Vu Ngoc Mai", LocalDate.of(2026, 12, 25), LocalTime.of(14, 0), AppointmentStatus.BOOKED);
    Appointment otherBooked = makeAppointment(
        9L, doc, "Other", LocalDate.of(2026, 12, 27), LocalTime.of(14, 0), AppointmentStatus.BOOKED);

    when(appointmentRepository.findById(6L)).thenReturn(Optional.of(appt));
    when(appointmentRepository.findByDoctorIdAndAppointmentDateAndStartTimeAndStatusIn(
        eq(5L), eq(LocalDate.of(2026, 12, 27)), eq(LocalTime.of(14, 0)), any()))
        .thenReturn(List.of(otherBooked));

    ApiException conflictEx = assertThrows(
        ApiException.class,
        () -> appointmentService.rescheduleAppointment(6L, makeRescheduleRequest("2026-12-27", "14:00")));
    assertEquals(HttpStatus.CONFLICT, conflictEx.getStatus());
    verify(appointmentRepository, never()).save(any());

    // When only self or empty (CANCELLED is excluded by query status list), succeeds
    when(appointmentRepository.findByDoctorIdAndAppointmentDateAndStartTimeAndStatusIn(
        eq(5L), eq(LocalDate.of(2026, 12, 27)), eq(LocalTime.of(14, 0)), any()))
        .thenReturn(List.of(appt));
    when(appointmentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    when(rescheduleHistoryRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    when(rescheduleHistoryRepository.findByAppointmentIdOrderByIdAsc(6L)).thenReturn(List.of());

    Map<String, Object> okRes = appointmentService.rescheduleAppointment(
        6L, makeRescheduleRequest("2026-12-27", "14:00"));
    assertEquals(38000, okRes.get("fee")); // 250000 * 15% = 37500 -> 38000
  }

  @Test
  void reschedule_rejectsMissingInvalidStatePastDateAndBadNewDateTime() {
    when(appointmentRepository.findById(999L)).thenReturn(Optional.empty());
    ApiException notFoundEx = assertThrows(
        ApiException.class,
        () -> appointmentService.rescheduleAppointment(999L, makeRescheduleRequest("2026-12-28", "10:00")));
    assertEquals(HttpStatus.NOT_FOUND, notFoundEx.getStatus());

    Doctor doc = makeDoctor(1L, "Nguyen Thi Lan", Specialty.GENERAL, 150000);
    for (AppointmentStatus badStatus : List.of(
        AppointmentStatus.CHECKED_IN, AppointmentStatus.COMPLETED, AppointmentStatus.CANCELLED)) {
      Appointment appt = makeAppointment(
          10L, doc, "P", LocalDate.of(2026, 12, 25), LocalTime.of(8, 0), badStatus);
      when(appointmentRepository.findById(10L)).thenReturn(Optional.of(appt));
      ApiException ex = assertThrows(
          ApiException.class,
          () -> appointmentService.rescheduleAppointment(10L, makeRescheduleRequest("2026-12-28", "10:00")));
      assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    }

    Appointment pastAppt = makeAppointment(
        11L, doc, "P", LocalDate.of(2026, 12, 20), LocalTime.of(8, 0), AppointmentStatus.BOOKED);
    when(appointmentRepository.findById(11L)).thenReturn(Optional.of(pastAppt));
    ApiException pastEx = assertThrows(
        ApiException.class,
        () -> appointmentService.rescheduleAppointment(11L, makeRescheduleRequest("2026-12-28", "10:00")));
    assertEquals(HttpStatus.CONFLICT, pastEx.getStatus());

    Appointment validAppt = makeAppointment(
        12L, doc, "P", LocalDate.of(2026, 12, 24), LocalTime.of(9, 0), AppointmentStatus.BOOKED);
    when(appointmentRepository.findById(12L)).thenReturn(Optional.of(validAppt));

    for (RescheduleRequest badReq : List.of(
        makeRescheduleRequest("2026-12-23", "10:00"), // must be after TODAY
        makeRescheduleRequest("2027-01-07", "10:00"), // > 14 days
        makeRescheduleRequest("2026-02-30", "10:00"), // invalid calendar date
        makeRescheduleRequest("2026-12-28", "12:00"), // outside clinic slot
        makeRescheduleRequest("2026-12-24", "09:00")  // identical to current
    )) {
      ApiException ex = assertThrows(
          ApiException.class,
          () -> appointmentService.rescheduleAppointment(12L, badReq));
      assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }
    verify(appointmentRepository, never()).save(any());
  }

  @Test
  void getRescheduleHistory_returnsSortedHistoryAnd404ForMissing() {
    Doctor doc = makeDoctor(1L, "Nguyen Thi Lan", Specialty.GENERAL, 150000);
    Appointment appt = makeAppointment(
        4L, doc, "Pham Minh Chau", LocalDate.of(2026, 12, 28), LocalTime.of(10, 0), AppointmentStatus.BOOKED);
    RescheduleHistory h1 = new RescheduleHistory();
    h1.setId(1L);
    h1.setAppointment(appt);
    when(appointmentRepository.findById(4L)).thenReturn(Optional.of(appt));
    when(rescheduleHistoryRepository.findByAppointmentIdOrderByIdAsc(4L)).thenReturn(List.of(h1));

    assertEquals(List.of(h1), appointmentService.getRescheduleHistory(4L));

    when(appointmentRepository.findById(999L)).thenReturn(Optional.empty());
    ApiException ex = assertThrows(ApiException.class, () -> appointmentService.getRescheduleHistory(999L));
    assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
  }

  private CompleteAppointmentRequest makeCompleteRequest(Object serviceFee, String discountCode) {
    CompleteAppointmentRequest req = new CompleteAppointmentRequest();
    req.setServiceFee(serviceFee);
    req.setDiscountCode(discountCode);
    return req;
  }

  @Test
  void complete_withoutDiscountIncludesRescheduleFeeAndServiceFee() {
    Doctor doc = makeDoctor(3L, "Le Minh Tuan", Specialty.PEDIATRICS, 200000);
    Appointment appt = makeAppointment(
        21L, doc, "Patient", LocalDate.of(2026, 12, 23), LocalTime.of(9, 0), AppointmentStatus.CHECKED_IN);
    appt.setRescheduleFee(48000);
    when(appointmentRepository.findById(21L)).thenReturn(Optional.of(appt));
    when(appointmentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

    Appointment saved = appointmentService.completeAppointment(21L, makeCompleteRequest(50000, ""));

    assertEquals(AppointmentStatus.COMPLETED, saved.getStatus());
    assertEquals(50000, saved.getServiceFee());
    assertNull(saved.getDiscountCode());
    assertEquals(0, saved.getDiscountAmount());
    assertEquals(298000, saved.getTotalAmount());
    assertEquals(LocalDate.of(2026, 12, 23), saved.getCompletedDate());
  }

  @Test
  void complete_health10RoundsToThousandUnderCapAndExcludesRescheduleFee() {
    Doctor doc = makeDoctor(2L, "Tran Van Hung", Specialty.GENERAL, 185000);
    Appointment appt = makeAppointment(
        9L, doc, "Patient", LocalDate.of(2026, 12, 23), LocalTime.of(10, 0), AppointmentStatus.CHECKED_IN);
    appt.setRescheduleFee(48000);
    when(appointmentRepository.findById(9L)).thenReturn(Optional.of(appt));
    when(appointmentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

    // discountBase = 185000 + 150000 = 335000 -> 10% = 33500 -> 34000 (rescheduleFee 48000 not discounted)
    Appointment saved = appointmentService.completeAppointment(9L, makeCompleteRequest(150000, "HEALTH10"));

    assertEquals("HEALTH10", saved.getDiscountCode());
    assertEquals(34000, saved.getDiscountAmount());
    assertEquals(185000 + 48000 + 150000 - 34000, saved.getTotalAmount());
  }

  @Test
  void complete_health10CapsDiscountAt50000AndDefaultsMissingFields() {
    Doctor doc = makeDoctor(3L, "Le Minh Tuan", Specialty.PEDIATRICS, 200000);
    Appointment appt = makeAppointment(
        3L, doc, "Le Hoang Nam", LocalDate.of(2026, 12, 23), LocalTime.of(8, 30), AppointmentStatus.CHECKED_IN);
    when(appointmentRepository.findById(3L)).thenReturn(Optional.of(appt));
    when(appointmentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

    Appointment capped = appointmentService.completeAppointment(3L, makeCompleteRequest(400000, "HEALTH10"));
    assertEquals(50000, capped.getDiscountAmount());
    assertEquals(550000, capped.getTotalAmount());

    Appointment appt2 = makeAppointment(
        13L, doc, "Patient", LocalDate.of(2026, 12, 23), LocalTime.of(9, 0), AppointmentStatus.CHECKED_IN);
    when(appointmentRepository.findById(13L)).thenReturn(Optional.of(appt2));
    Appointment defaulted = appointmentService.completeAppointment(13L, null);
    assertEquals(0, defaulted.getServiceFee());
    assertNull(defaulted.getDiscountCode());
    assertEquals(0, defaulted.getDiscountAmount());
    assertEquals(200000, defaulted.getTotalAmount());
  }

  @Test
  void complete_rejectsInvalidServiceFeeAndDiscountCodeAndNonCheckedIn() {
    Doctor doc = makeDoctor(1L, "Nguyen Thi Lan", Specialty.GENERAL, 150000);
    Appointment checkedIn = makeAppointment(
        9L, doc, "Patient", LocalDate.of(2026, 12, 23), LocalTime.of(10, 0), AppointmentStatus.CHECKED_IN);
    when(appointmentRepository.findById(9L)).thenReturn(Optional.of(checkedIn));

    for (Object badFee : List.of(-1, 12.5, "100", "", "abc", true)) {
      ApiException ex = assertThrows(
          ApiException.class,
          () -> appointmentService.completeAppointment(9L, makeCompleteRequest(badFee, null)));
      assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }

    for (String badCode : List.of("health10", " HEALTH10", "HEALTH10 ", "   ", "VIP50")) {
      ApiException ex = assertThrows(
          ApiException.class,
          () -> appointmentService.completeAppointment(9L, makeCompleteRequest(0, badCode)));
      assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }

    for (AppointmentStatus badStatus : List.of(
        AppointmentStatus.BOOKED, AppointmentStatus.COMPLETED, AppointmentStatus.CANCELLED)) {
      Appointment appt = makeAppointment(
          1L, doc, "P", LocalDate.of(2026, 12, 23), LocalTime.of(8, 0), badStatus);
      when(appointmentRepository.findById(1L)).thenReturn(Optional.of(appt));
      ApiException ex = assertThrows(
          ApiException.class,
          () -> appointmentService.completeAppointment(1L, makeCompleteRequest(0, null)));
      assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    }
    verify(appointmentRepository, never()).save(any());
  }

  @Test
  void getDoctorReport_aggregatesByAppointmentDateAcrossAllDoctorsOrderedByIdAsc() {
    Doctor d1 = makeDoctor(10L, "Doc A", Specialty.GENERAL, 150000);
    Doctor d2 = makeDoctor(25L, "Doc B", Specialty.PEDIATRICS, 200000);
    when(doctorRepository.findAllByOrderByIdAsc()).thenReturn(List.of(d1, d2));

    Appointment a1 = makeAppointment(1L, d1, "P1", LocalDate.of(2026, 12, 1), LocalTime.of(8, 0), AppointmentStatus.COMPLETED);
    a1.setTotalAmount(150000);
    Appointment a2 = makeAppointment(2L, d1, "P2", LocalDate.of(2026, 12, 31), LocalTime.of(9, 0), AppointmentStatus.CANCELLED);
    Appointment a3 = makeAppointment(3L, d2, "P3", LocalDate.of(2026, 12, 15), LocalTime.of(10, 0), AppointmentStatus.BOOKED);
    Appointment a4 = makeAppointment(4L, d2, "P4", LocalDate.of(2026, 12, 16), LocalTime.of(11, 0), AppointmentStatus.CHECKED_IN);
    when(appointmentRepository.findByAppointmentDateBetween(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)))
        .thenReturn(List.of(a1, a2, a3, a4));

    Map<String, Object> report = appointmentService.getDoctorReport("2026-12-01", "2026-12-31");
    @SuppressWarnings("unchecked")
    List<DoctorReportRow> rows = (List<DoctorReportRow>) report.get("doctors");
    assertEquals(2, rows.size());
    assertEquals(10L, rows.get(0).getDoctorId());
    assertEquals(1, rows.get(0).getCompletedCount());
    assertEquals(1, rows.get(0).getCancelledCount());
    assertEquals(150000L, rows.get(0).getRevenue());
    assertEquals(25L, rows.get(1).getDoctorId());
    assertEquals(0, rows.get(1).getCompletedCount());
    assertEquals(0, rows.get(1).getCancelledCount());
    assertEquals(0L, rows.get(1).getRevenue());
  }

  @Test
  void getDoctorReport_invalidOrMissingDatesOrReversedRangeThrows400() {
    for (String[] pair : new String[][] {
        {null, "2026-12-31"}, {"2026-12-01", null}, {"2026-02-30", "2026-12-31"}, {"2026-12-31", "2026-12-01"}
    }) {
      ApiException ex = assertThrows(
          ApiException.class,
          () -> appointmentService.getDoctorReport(pair[0], pair[1]));
      assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }
  }
}
