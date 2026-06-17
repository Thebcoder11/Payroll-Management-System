package com.payroll.dao;

import com.payroll.models.Payslip;
import com.payroll.utils.DatabaseConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class PayslipDAO {

    public int generatePayslip(Payslip payslip) {
        String query = "INSERT INTO payslips (salary_id, generation_date, status) VALUES (?, ?, ?)";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(query, java.sql.Statement.RETURN_GENERATED_KEYS)) {
            
            pstmt.setInt(1, payslip.getSalaryId());
            pstmt.setDate(2, payslip.getGenerationDate());
            pstmt.setString(3, payslip.getStatus());
            pstmt.executeUpdate();
            
            try (ResultSet generatedKeys = pstmt.getGeneratedKeys()) {
                if (generatedKeys.next()) {
                    return generatedKeys.getInt(1);
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return -1;
    }

    public Payslip getPayslip(int id) {
        String query = "SELECT * FROM payslips WHERE id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(query)) {
            
            pstmt.setInt(1, id);
            ResultSet rs = pstmt.executeQuery();
            
            if (rs.next()) {
                Payslip payslip = new Payslip();
                payslip.setId(rs.getInt("id"));
                payslip.setSalaryId(rs.getInt("salary_id"));
                payslip.setGenerationDate(rs.getDate("generation_date"));
                payslip.setStatus(rs.getString("status"));
                return payslip;
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }

    public java.util.List<Payslip> getPayslipsPaginated(int page, int limit) {
        java.util.List<Payslip> payslips = new java.util.ArrayList<>();
        int offset = (page - 1) * limit;
        String query = "SELECT * FROM payslips LIMIT ? OFFSET ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(query)) {
            
            pstmt.setInt(1, limit);
            pstmt.setInt(2, offset);
            ResultSet rs = pstmt.executeQuery();
            
            while (rs.next()) {
                Payslip payslip = new Payslip();
                payslip.setId(rs.getInt("id"));
                payslip.setSalaryId(rs.getInt("salary_id"));
                payslip.setGenerationDate(rs.getDate("generation_date"));
                payslip.setStatus(rs.getString("status"));
                payslips.add(payslip);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return payslips;
    }

    public int getTotalPayslipsCount() {
        String query = "SELECT COUNT(*) FROM payslips";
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

    public void deleteAllPayslips() {
        String query = "DELETE FROM payslips";
        try (Connection conn = DatabaseConnection.getConnection();
             java.sql.Statement stmt = conn.createStatement()) {
            stmt.executeUpdate(query);
            stmt.executeUpdate("ALTER TABLE payslips AUTO_INCREMENT = 1");
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }
}
