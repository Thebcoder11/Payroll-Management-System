package com.payroll.models;

import java.sql.Date;

public class Payslip {
    private int id;
    private int salaryId;
    private Date generationDate;
    private String status;

    public Payslip() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getSalaryId() { return salaryId; }
    public void setSalaryId(int salaryId) { this.salaryId = salaryId; }

    public Date getGenerationDate() { return generationDate; }
    public void setGenerationDate(Date generationDate) { this.generationDate = generationDate; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
