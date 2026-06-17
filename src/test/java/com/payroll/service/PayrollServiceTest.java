package com.payroll.service;

import com.payroll.models.Employee;
import com.payroll.models.Salary;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class PayrollServiceTest {

    @Test
    public void testCalculateSalary_NoTax() {
        PayrollService service = new PayrollService();
        Employee emp = new Employee();
        emp.setId(1);
        emp.setBaseSalary(10000); // Less than 15000, so no tax

        Salary salary = service.calculateSalary(emp, 6, 2026, 2000);

        assertEquals(12000, salary.getGrossSalary()); // 10000 + 2000
        assertEquals(0, salary.getTaxDeduction());
        assertEquals(600, salary.getOtherDeductions()); // 5% of 12000
        assertEquals(11400, salary.getNetSalary()); // 12000 - 0 - 600
    }

    @Test
    public void testCalculateSalary_TenPercentTax() {
        PayrollService service = new PayrollService();
        Employee emp = new Employee();
        emp.setId(2);
        emp.setBaseSalary(18000);

        Salary salary = service.calculateSalary(emp, 6, 2026, 2000);

        assertEquals(20000, salary.getGrossSalary()); // 18000 + 2000
        assertEquals(2000, salary.getTaxDeduction()); // 10% of 20000
        assertEquals(1000, salary.getOtherDeductions()); // 5% of 20000
        assertEquals(17000, salary.getNetSalary()); // 20000 - 2000 - 1000
    }

    @Test
    public void testCalculateSalary_FifteenPercentTax() {
        PayrollService service = new PayrollService();
        Employee emp = new Employee();
        emp.setId(3);
        emp.setBaseSalary(35000);

        Salary salary = service.calculateSalary(emp, 6, 2026, 5000);

        assertEquals(40000, salary.getGrossSalary()); // 35000 + 5000
        assertEquals(6000, salary.getTaxDeduction()); // 15% of 40000
        assertEquals(2000, salary.getOtherDeductions()); // 5% of 40000
        assertEquals(32000, salary.getNetSalary()); // 40000 - 6000 - 2000
    }
}
