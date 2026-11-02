package com.payroll.models;

import com.payroll.App;
import org.junit.jupiter.api.Test;
import java.sql.Date;
import static org.junit.jupiter.api.Assertions.*;

public class PayslipTest {

    @Test
    public void testPayslipModelProperties() {
        Payslip payslip = new Payslip();
        payslip.setId(101);
        payslip.setSalaryId(202);
        Date now = new Date(System.currentTimeMillis());
        payslip.setGenerationDate(now);
        payslip.setStatus("Generated");

        assertEquals(101, payslip.getId());
        assertEquals(202, payslip.getSalaryId());
        assertEquals(now, payslip.getGenerationDate());
        assertEquals("Generated", payslip.getStatus());
    }

    @Test
    public void testBuildPayslipHtml() {
        Payslip payslip = new Payslip();
        payslip.setId(4492);
        payslip.setSalaryId(8821);
        payslip.setGenerationDate(Date.valueOf("2026-11-03"));
        payslip.setStatus("Generated");

        Employee emp = new Employee();
        emp.setId(4492);
        emp.setName("Sarah");
        emp.setSurname("Connor");
        emp.setDepartment("Cybernetics");
        emp.setDesignation("Lead Architect");
        emp.setBaseSalary(80000);

        Salary salary = new Salary();
        salary.setId(8821);
        salary.setEmployeeId(4492);
        salary.setMonth(11);
        salary.setYear(2026);
        salary.setBasePay(80000);
        salary.setAllowances(24000); // 16k HRA + 8k DA
        salary.setGrossSalary(104000);
        salary.setTaxDeduction(15600);
        salary.setOtherDeductions(0);
        salary.setNetSalary(88400);

        String html = App.buildPayslipHtml(4492, payslip, salary, emp);

        assertNotNull(html);
        assertTrue(html.contains("PAYSLIP #4492"));
        assertTrue(html.contains("Sarah Connor"));
        assertTrue(html.contains("Cybernetics"));
        assertTrue(html.contains("Lead Architect"));
        assertTrue(html.contains("104,000.00"));
        assertTrue(html.contains("88,400.00"));
        assertTrue(html.contains("window.print()"));
    }
}

