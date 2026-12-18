package com.clinicq.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.clinicq.exception.ApiException;
import com.clinicq.exception.GlobalExceptionHandler;
import com.clinicq.model.Appointment;
import com.clinicq.model.AppointmentStatus;
import com.clinicq.model.Doctor;
import com.clinicq.model.Specialty;
import com.clinicq.service.AppointmentService;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AppointmentController.class)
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
}
