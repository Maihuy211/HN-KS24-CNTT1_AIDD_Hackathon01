package com.clinicq.repository;

import com.clinicq.model.RescheduleHistory;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RescheduleHistoryRepository extends JpaRepository<RescheduleHistory, Long> {
  List<RescheduleHistory> findByAppointmentIdOrderByIdAsc(Long appointmentId);
}
