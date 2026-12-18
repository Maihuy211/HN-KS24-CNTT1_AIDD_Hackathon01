package com.clinicq.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.clinicq.dto.CheckInRequest;
import com.clinicq.dto.CreateAppointmentRequest;
import com.clinicq.exception.ApiException;
import com.clinicq.model.Appointment;
import com.clinicq.model.AppointmentStatus;
import com.clinicq.model.Doctor;
import com.clinicq.model.Specialty;
import com.clinicq.repository.AppointmentRepository;
import com.clinicq.repository.DoctorRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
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

  private AppointmentService appointmentService;

  @BeforeEach
  void setUp() {
    appointmentService = new AppointmentService(appointmentRepository, doctorRepository, "2026-12-23");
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
}
