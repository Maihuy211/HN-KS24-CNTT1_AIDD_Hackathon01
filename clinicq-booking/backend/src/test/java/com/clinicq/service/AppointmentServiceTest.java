package com.clinicq.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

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
}
