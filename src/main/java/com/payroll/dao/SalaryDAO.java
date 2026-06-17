package com.payroll.dao;

import com.payroll.models.Salary;
import com.payroll.utils.DatabaseConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class SalaryDAO {

    public void saveSalary(Salary salary) {
        String query = "INSERT INTO salaries (employee_id, month, year, base_pay, allowances, gross_salary, tax_deduction, other_deductions, net_salary) " +
                       "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(query, java.sql.Statement.RETURN_GENERATED_KEYS)) {
            
            pstmt.setInt(1, salary.getEmployeeId());
            pstmt.setInt(2, salary.getMonth());
            pstmt.setInt(3, salary.getYear());
            pstmt.setDouble(4, salary.getBasePay());
            pstmt.setDouble(5, salary.getAllowances());
            pstmt.setDouble(6, salary.getGrossSalary());
            pstmt.setDouble(7, salary.getTaxDeduction());
            pstmt.setDouble(8, salary.getOtherDeductions());
            pstmt.setDouble(9, salary.getNetSalary());
            
            int affectedRows = pstmt.executeUpdate();
            if (affectedRows > 0) {
                try (ResultSet rs = pstmt.getGeneratedKeys()) {
                    if (rs.next()) {
                        salary.setId(rs.getInt(1));
                    }
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public Salary getSalary(int id) {
        String query = "SELECT * FROM salaries WHERE id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(query)) {
            
            pstmt.setInt(1, id);
            ResultSet rs = pstmt.executeQuery();
            
            if (rs.next()) {
                Salary salary = new Salary();
                salary.setId(rs.getInt("id"));
                salary.setEmployeeId(rs.getInt("employee_id"));
                salary.setMonth(rs.getInt("month"));
                salary.setYear(rs.getInt("year"));
                salary.setBasePay(rs.getDouble("base_pay"));
                salary.setAllowances(rs.getDouble("allowances"));
                salary.setGrossSalary(rs.getDouble("gross_salary"));
                salary.setTaxDeduction(rs.getDouble("tax_deduction"));
                salary.setOtherDeductions(rs.getDouble("other_deductions"));
                salary.setNetSalary(rs.getDouble("net_salary"));
                return salary;
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }

    public java.util.List<Salary> getSalariesPaginated(int page, int limit) {
        java.util.List<Salary> salaries = new java.util.ArrayList<>();
        int offset = (page - 1) * limit;
        String query = "SELECT * FROM salaries LIMIT ? OFFSET ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(query)) {
            
            pstmt.setInt(1, limit);
            pstmt.setInt(2, offset);
            ResultSet rs = pstmt.executeQuery();
            
            while (rs.next()) {
                Salary salary = new Salary();
                salary.setId(rs.getInt("id"));
                salary.setEmployeeId(rs.getInt("employee_id"));
                salary.setMonth(rs.getInt("month"));
                salary.setYear(rs.getInt("year"));
                salary.setBasePay(rs.getDouble("base_pay"));
                salary.setAllowances(rs.getDouble("allowances"));
                salary.setGrossSalary(rs.getDouble("gross_salary"));
                salary.setTaxDeduction(rs.getDouble("tax_deduction"));
                salary.setOtherDeductions(rs.getDouble("other_deductions"));
                salary.setNetSalary(rs.getDouble("net_salary"));
                salaries.add(salary);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return salaries;
    }

    public int getTotalSalariesCount() {
        String query = "SELECT COUNT(*) FROM salaries";
        try (Connection conn = DatabaseConnection.getConnection();
             java.sql.Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(query)) {
            if (rs.next()) {
                return rs.getInt(1);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return 0;
    }

    public void deleteAllSalaries() {
        String query = "DELETE FROM salaries";
        try (Connection conn = DatabaseConnection.getConnection();
             java.sql.Statement stmt = conn.createStatement()) {
            stmt.executeUpdate(query);
            stmt.executeUpdate("ALTER TABLE salaries AUTO_INCREMENT = 1");
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }
}
