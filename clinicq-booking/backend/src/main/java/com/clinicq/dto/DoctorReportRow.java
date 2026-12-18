package com.clinicq.dto;

import com.clinicq.model.Specialty;

public class DoctorReportRow {
  private Long doctorId;
  private String doctorName;
  private Specialty specialty;
  private int completedCount;
  private int cancelledCount;
  private long revenue;

  public DoctorReportRow(
      Long doctorId,
      String doctorName,
      Specialty specialty,
      int completedCount,
      int cancelledCount,
      long revenue) {
    this.doctorId = doctorId;
    this.doctorName = doctorName;
    this.specialty = specialty;
    this.completedCount = completedCount;
    this.cancelledCount = cancelledCount;
    this.revenue = revenue;
  }

  public Long getDoctorId() {
    return doctorId;
  }

  public String getDoctorName() {
    return doctorName;
  }

  public Specialty getSpecialty() {
    return specialty;
  }

  public int getCompletedCount() {
    return completedCount;
  }

  public void incrementCompleted(long amount) {
    this.completedCount++;
    this.revenue += amount;
  }

  public int getCancelledCount() {
    return cancelledCount;
  }

  public void incrementCancelled() {
    this.cancelledCount++;
  }

  public long getRevenue() {
    return revenue;
  }
}
