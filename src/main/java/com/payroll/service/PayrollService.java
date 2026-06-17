package com.payroll.service;

import com.payroll.models.Employee;
import com.payroll.models.Salary;

public class PayrollService {
    
    private static final double TAX_RATE = 0.15; // 15% flat tax rate for demonstration
    private static final double PF_RATE = 0.05;  // 5% Provident Fund

    /**
     * Calculates the salary details based on base pay and allowances.
     */
    public Salary calculateSalary(Employee employee, int month, int year, double allowances) {
        double basePay = employee.getBaseSalary();
        double grossSalary = basePay + allowances;
        
        double taxDeduction = calculateTax(grossSalary);
        double otherDeductions = grossSalary * PF_RATE;
        
        double netSalary = grossSalary - taxDeduction - otherDeductions;
        
        Salary salary = new Salary();
        salary.setEmployeeId(employee.getId());
        salary.setMonth(month);
        salary.setYear(year);
        salary.setBasePay(basePay);
        salary.setAllowances(allowances);
        salary.setGrossSalary(grossSalary);
        salary.setTaxDeduction(taxDeduction);
        salary.setOtherDeductions(otherDeductions);
        salary.setNetSalary(netSalary);
        
        return salary;
    }
    
    private double calculateTax(double grossSalary) {
        if (grossSalary > 30000) {
            return grossSalary * TAX_RATE;
        } else if (grossSalary > 15000) {
            return grossSalary * 0.10; // 10% for medium bracket
        }
        return 0; // No tax
    }
}
