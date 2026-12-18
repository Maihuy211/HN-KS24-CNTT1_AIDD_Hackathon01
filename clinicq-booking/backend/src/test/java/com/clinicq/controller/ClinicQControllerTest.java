package com.clinicq.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.clinicq.dto.CheckInRequest;
import com.clinicq.dto.CompleteAppointmentRequest;
import com.clinicq.dto.DoctorReportRow;
import com.clinicq.dto.RescheduleRequest;
import com.clinicq.exception.ApiException;
import com.clinicq.exception.GlobalExceptionHandler;
import com.clinicq.model.Appointment;
import com.clinicq.model.AppointmentStatus;
import com.clinicq.model.Doctor;
import com.clinicq.model.RescheduleHistory;
import com.clinicq.model.Specialty;
import com.clinicq.service.AppointmentService;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest({AppointmentController.class, ReportController.class})
@Import(GlobalExceptionHandler.class)
class ClinicQControllerTest {
  @Autowired
  private MockMvc mockMvc;

  @MockBean
  private AppointmentService appointmentService;

  @Test
  void getAppointments_passesSpecialtyFilterAndReturns200() throws Exception {
    Doctor doc = new Doctor();
    doc.setId(4L);
    doc.setName("Pham Thu Trang");
    doc.setSpecialty(Specialty.PEDIATRICS);
    doc.setConsultationFee(230000);

    Appointment appt = new Appointment();
    appt.setId(4L);
    appt.setDoctor(doc);
    appt.setPatientName("Pham Minh Chau");
    appt.setAppointmentDate(LocalDate.of(2026, 12, 24));
    appt.setStartTime(LocalTime.of(9, 0));
    appt.setConsultationFee(230000);
    appt.setStatus(AppointmentStatus.BOOKED);

    when(appointmentService.listAppointments("BOOKED", "  pham ", "PEDIATRICS"))
        .thenReturn(List.of(appt));

    mockMvc.perform(get("/api/appointments")
            .param("status", "BOOKED")
            .param("patient", "  pham ")
            .param("specialty", "PEDIATRICS"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.appointments[0].id").value(4))
        .andExpect(jsonPath("$.appointments[0].doctor.specialty").value("PEDIATRICS"));
  }

  @Test
  void getAppointments_invalidSpecialtyReturns400JsonError() throws Exception {
    when(appointmentService.listAppointments(null, null, "CARDIOLOGY"))
        .thenThrow(new ApiException(HttpStatus.BAD_REQUEST, "Invalid specialty filter"));

    mockMvc.perform(get("/api/appointments").param("specialty", "CARDIOLOGY"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("Invalid specialty filter"));
  }

  @Test
  void postCheckIn_validArrivalReturns200() throws Exception {
    Doctor doc = new Doctor();
    doc.setId(1L);
    doc.setName("Nguyen Thi Lan");
    doc.setSpecialty(Specialty.GENERAL);
    doc.setConsultationFee(150000);

    Appointment appt = new Appointment();
    appt.setId(1L);
    appt.setDoctor(doc);
    appt.setPatientName("Nguyen Van An");
    appt.setAppointmentDate(LocalDate.of(2026, 12, 23));
    appt.setStartTime(LocalTime.of(8, 0));
    appt.setConsultationFee(150000);
    appt.setArrivalTime(LocalTime.of(7, 55));
    appt.setStatus(AppointmentStatus.CHECKED_IN);

    when(appointmentService.checkIn(eq(1L), any(CheckInRequest.class))).thenReturn(appt);

    mockMvc.perform(post("/api/appointments/1/check-in")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"arrivalTime\":\"07:55\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.appointment.status").value("CHECKED_IN"))
        .andExpect(jsonPath("$.appointment.arrivalTime").value("07:55"));
  }

  @Test
  void postCheckIn_lateArrivalReturns409JsonError() throws Exception {
    when(appointmentService.checkIn(eq(12L), any(CheckInRequest.class)))
        .thenThrow(new ApiException(HttpStatus.CONFLICT, "Patient arrived more than 15 minutes late"));

    mockMvc.perform(post("/api/appointments/12/check-in")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"arrivalTime\":\"10:46\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").value("Patient arrived more than 15 minutes late"));
  }

  @Test
  void postCheckIn_missingBodyReturns400JsonError() throws Exception {
    when(appointmentService.checkIn(eq(1L), any()))
        .thenThrow(new ApiException(HttpStatus.BAD_REQUEST, "arrivalTime must be a valid HH:mm time"));

    mockMvc.perform(post("/api/appointments/1/check-in"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("arrivalTime must be a valid HH:mm time"));
  }

  @Test
  void postCheckIn_notFoundReturns404JsonError() throws Exception {
    when(appointmentService.checkIn(eq(999L), any()))
        .thenThrow(new ApiException(HttpStatus.NOT_FOUND, "Appointment not found"));

    mockMvc.perform(post("/api/appointments/999/check-in")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"arrivalTime\":\"08:00\"}"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").value("Appointment not found"));
  }

  @Test
  void postReschedule_returns200WithAppointmentFeeAndHistory() throws Exception {
    Doctor doc = new Doctor();
    doc.setId(4L);
    doc.setName("Pham Thu Trang");
    doc.setSpecialty(Specialty.PEDIATRICS);
    doc.setConsultationFee(230000);

    Appointment appt = new Appointment();
    appt.setId(4L);
    appt.setDoctor(doc);
    appt.setPatientName("Pham Minh Chau");
    appt.setAppointmentDate(LocalDate.of(2026, 12, 28));
    appt.setStartTime(LocalTime.of(10, 0));
    appt.setConsultationFee(230000);
    appt.setStatus(AppointmentStatus.BOOKED);
    appt.setRescheduleCount(1);
    appt.setRescheduleFee(35000);

    RescheduleHistory hist = new RescheduleHistory();
    hist.setId(1L);
    hist.setAppointment(appt);
    hist.setOldDate(LocalDate.of(2026, 12, 24));
    hist.setOldStartTime(LocalTime.of(9, 0));
    hist.setNewDate(LocalDate.of(2026, 12, 28));
    hist.setNewStartTime(LocalTime.of(10, 0));
    hist.setFee(35000);
    hist.setRescheduledDate(LocalDate.of(2026, 12, 23));

    when(appointmentService.rescheduleAppointment(eq(4L), any(RescheduleRequest.class)))
        .thenReturn(Map.of("appointment", appt, "fee", 35000, "history", List.of(hist)));

    mockMvc.perform(post("/api/appointments/4/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"newDate\":\"2026-12-28\",\"newStartTime\":\"10:00\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fee").value(35000))
        .andExpect(jsonPath("$.appointment.rescheduleCount").value(1))
        .andExpect(jsonPath("$.history[0].appointmentId").value(4))
        .andExpect(jsonPath("$.history[0].oldStartTime").value("09:00"))
        .andExpect(jsonPath("$.history[0].newStartTime").value("10:00"));
  }

  @Test
  void getHistory_returns200And404JsonError() throws Exception {
    when(appointmentService.getRescheduleHistory(8L)).thenReturn(List.of());
    mockMvc.perform(get("/api/appointments/8/history"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.appointmentId").value(8))
        .andExpect(jsonPath("$.history").isArray());

    when(appointmentService.getRescheduleHistory(999L))
        .thenThrow(new ApiException(HttpStatus.NOT_FOUND, "Appointment not found"));
    mockMvc.perform(get("/api/appointments/999/history"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").value("Appointment not found"));
  }

  @Test
  void postComplete_returns200And400JsonError() throws Exception {
    Doctor doc = new Doctor();
    doc.setId(2L);
    doc.setName("Tran Van Hung");
    doc.setSpecialty(Specialty.GENERAL);
    doc.setConsultationFee(185000);

    Appointment appt = new Appointment();
    appt.setId(9L);
    appt.setDoctor(doc);
    appt.setPatientName("Patient");
    appt.setAppointmentDate(LocalDate.of(2026, 12, 23));
    appt.setStartTime(LocalTime.of(10, 0));
    appt.setConsultationFee(185000);
    appt.setServiceFee(150000);
    appt.setDiscountCode("HEALTH10");
    appt.setDiscountAmount(34000);
    appt.setTotalAmount(301000);
    appt.setStatus(AppointmentStatus.COMPLETED);
    appt.setCompletedDate(LocalDate.of(2026, 12, 23));

    when(appointmentService.completeAppointment(eq(9L), any(CompleteAppointmentRequest.class)))
        .thenReturn(appt);

    mockMvc.perform(post("/api/appointments/9/complete")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"serviceFee\":150000,\"discountCode\":\"HEALTH10\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.appointment.status").value("COMPLETED"))
        .andExpect(jsonPath("$.appointment.totalAmount").value(301000));

    when(appointmentService.completeAppointment(eq(9L), any(CompleteAppointmentRequest.class)))
        .thenThrow(new ApiException(HttpStatus.BAD_REQUEST, "Invalid discountCode"));

    mockMvc.perform(post("/api/appointments/9/complete")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"serviceFee\":0,\"discountCode\":\"health10\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("Invalid discountCode"));
  }

  @Test
  void getDoctorReport_returns200And400JsonError() throws Exception {
    DoctorReportRow row = new DoctorReportRow(1L, "Nguyen Thi Lan", Specialty.GENERAL, 2, 1, 300000L);
    when(appointmentService.getDoctorReport("2026-12-01", "2026-12-31"))
        .thenReturn(Map.of("from", "2026-12-01", "to", "2026-12-31", "doctors", List.of(row)));

    mockMvc.perform(get("/api/reports/doctors")
            .param("from", "2026-12-01")
            .param("to", "2026-12-31"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.from").value("2026-12-01"))
        .andExpect(jsonPath("$.doctors[0].doctorId").value(1))
        .andExpect(jsonPath("$.doctors[0].revenue").value(300000));

    when(appointmentService.getDoctorReport("2026-12-31", "2026-12-01"))
        .thenThrow(new ApiException(HttpStatus.BAD_REQUEST, "from date must not be after to date"));

    mockMvc.perform(get("/api/reports/doctors")
            .param("from", "2026-12-31")
            .param("to", "2026-12-01"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("from date must not be after to date"));
  }
}
