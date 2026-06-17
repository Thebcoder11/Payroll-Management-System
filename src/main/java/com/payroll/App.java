package com.payroll;

import com.payroll.dao.EmployeeDAO;
import com.payroll.dao.PayslipDAO;
import com.payroll.dao.SalaryDAO;
import com.payroll.dao.UserDAO;
import com.payroll.models.Employee;
import com.payroll.models.Salary;
import com.payroll.models.User;
import com.payroll.service.PayrollService;
import io.javalin.Javalin;
import io.javalin.http.staticfiles.Location;

import java.util.Map;

public class App {
    public static void main(String[] args) {
        // Initialize Services & DAOs
        EmployeeDAO employeeDAO = new EmployeeDAO();
        SalaryDAO salaryDAO = new SalaryDAO();
        PayslipDAO payslipDAO = new PayslipDAO();
        PayrollService payrollService = new PayrollService();
        UserDAO userDAO = new UserDAO();

        // Initialize Database with Users Table
        try (java.sql.Connection conn = com.payroll.utils.DatabaseConnection.getConnection();
             java.sql.Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE TABLE IF NOT EXISTS users (" +
                         "id INT AUTO_INCREMENT PRIMARY KEY, " +
                         "username VARCHAR(50) UNIQUE NOT NULL, " +
                         "password VARCHAR(100) NOT NULL, " +
                         "role VARCHAR(50) NOT NULL)");
            java.sql.ResultSet rs = stmt.executeQuery("SELECT count(*) FROM users");
            if(rs.next() && rs.getInt(1) == 0) {
                stmt.execute("INSERT INTO users (username, password, role) VALUES ('admin', 'password123', 'Administrator')");
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        Javalin app = Javalin.create(config -> {
            config.staticFiles.add("/public", Location.CLASSPATH);
        }).start(8080);

        // API Endpoints
        app.post("/api/login", ctx -> {
            try {
                User loginReq = ctx.bodyAsClass(User.class);
                User user = userDAO.authenticate(loginReq.getUsername(), loginReq.getPassword());
                if (user != null) {
                    ctx.json(Map.of("message", "Login successful", "user", user));
                } else {
                    ctx.status(401).json(Map.of("error", "Invalid credentials"));
                }
            } catch (Exception e) {
                ctx.status(400).json(Map.of("error", "Invalid payload"));
            }
        });

        app.get("/api/users", ctx -> {
            ctx.json(Map.of("data", userDAO.getAllUsers()));
        });

        app.post("/api/users", ctx -> {
            try {
                User user = ctx.bodyAsClass(User.class);
                userDAO.addUser(user);
                ctx.status(201).json(Map.of("message", "User added successfully"));
            } catch (Exception e) {
                ctx.status(400).json(Map.of("error", e.getMessage()));
            }
        });

        app.delete("/api/users/{id}", ctx -> {
            try {
                int id = Integer.parseInt(ctx.pathParam("id"));
                userDAO.deleteUser(id);
                ctx.json(Map.of("message", "User deleted successfully"));
            } catch (Exception e) {
                ctx.status(400).json(Map.of("error", "Invalid user ID"));
            }
        });

        app.get("/api/employees", ctx -> {
            String pageStr = ctx.queryParam("page");
            int page = pageStr != null ? Integer.parseInt(pageStr) : 1;
            int limit = 50;
            ctx.json(Map.of(
                "data", employeeDAO.getEmployeesPaginated(page, limit),
                "total", employeeDAO.getTotalEmployeesCount(),
                "page", page,
                "limit", limit
            ));
        });

        app.get("/api/employees/search", ctx -> {
            String query = ctx.queryParam("query");
            int limit = 50;
            ctx.json(Map.of(
                "data", employeeDAO.searchEmployees(query, 1, limit),
                "total", employeeDAO.getTotalSearchCount(query)
            ));
        });

        app.get("/api/employees/{id}", ctx -> {
            int id = Integer.parseInt(ctx.pathParam("id"));
            Employee emp = employeeDAO.getEmployee(id);
            if(emp != null) ctx.json(emp);
            else ctx.status(404).result("Not Found");
        });

        app.delete("/api/employees/{id}", ctx -> {
            try {
                int id = Integer.parseInt(ctx.pathParam("id"));
                employeeDAO.deleteEmployee(id);
                ctx.json(Map.of("message", "Employee deleted successfully"));
            } catch (Exception e) {
                ctx.status(400).json(Map.of("error", "Invalid employee ID"));
            }
        });

        app.post("/api/employees", ctx -> {
            try {
                Employee emp = ctx.bodyAsClass(Employee.class);
                
                // Validation: Names should not contain numbers
                if (emp.getName() == null || !emp.getName().matches("^[a-zA-Z\\s]+$")) {
                    ctx.status(400).json(Map.of("error", "Name cannot contain numbers or special characters"));
                    return;
                }
                if (emp.getSurname() != null && !emp.getSurname().trim().isEmpty() && !emp.getSurname().matches("^[a-zA-Z\\s]+$")) {
                    ctx.status(400).json(Map.of("error", "Surname cannot contain numbers or special characters"));
                    return;
                }

                emp.setDateJoined(new java.sql.Date(System.currentTimeMillis()));
                employeeDAO.addEmployee(emp);
                ctx.status(201).json(Map.of("message", "Employee added successfully"));
            } catch (Exception e) {
                ctx.status(400).json(Map.of("error", e.getMessage()));
            }
        });

        // Calculate Salary for an employee dynamically
        // Format: /api/calculate?empId=1&month=6&year=2026&allowances=2000
        app.post("/api/calculate", ctx -> {
            try {
                int empId = Integer.parseInt(ctx.queryParam("empId"));
                int month = Integer.parseInt(ctx.queryParam("month"));
                int year = Integer.parseInt(ctx.queryParam("year"));
                double allowances = Double.parseDouble(ctx.queryParam("allowances") != null ? ctx.queryParam("allowances") : "0.0");

                Employee emp = employeeDAO.getEmployee(empId);
                if(emp == null) {
                    ctx.status(404).result("Employee Not Found");
                    return;
                }

                Salary result = payrollService.calculateSalary(emp, month, year, allowances);
                salaryDAO.saveSalary(result);

                com.payroll.models.Payslip payslip = new com.payroll.models.Payslip();
                payslip.setSalaryId(result.getId()); // Using the generated salary ID
                payslip.setGenerationDate(new java.sql.Date(System.currentTimeMillis()));
                payslip.setStatus("Generated");
                payslipDAO.generatePayslip(payslip);

                ctx.json(result);
            } catch (Exception e) {
                ctx.status(400).json(Map.of("error", e.getMessage()));
            }
        });

        // Preview Salary without saving (for the custom editor)
        app.post("/api/calculate/preview", ctx -> {
            try {
                int empId = Integer.parseInt(ctx.queryParam("empId"));
                int month = Integer.parseInt(ctx.queryParam("month"));
                int year = Integer.parseInt(ctx.queryParam("year"));
                double additionalAllowances = ctx.queryParam("allowances") != null ? Double.parseDouble(ctx.queryParam("allowances")) : 0;
                
                Employee emp = employeeDAO.getEmployee(empId);
                if(emp == null) throw new Exception("Employee not found");
                
                double basic = emp.getBaseSalary();
                double hra = basic * 0.20;
                double da = basic * 0.10;
                double gross = basic + hra + da + additionalAllowances;
                double tax = gross * 0.15;
                double net = gross - tax;
                
                ctx.json(Map.of(
                    "basicSalary", basic,
                    "hra", hra,
                    "da", da,
                    "allowances", additionalAllowances,
                    "taxDeduction", tax,
                    "netSalary", net
                ));
            } catch(Exception e) {
                ctx.status(400).json(Map.of("error", e.getMessage()));
            }
        });

        // Save a Custom Payslip from the editor
        app.post("/api/payroll/saveCustom", ctx -> {
            try {
                java.util.Map<String, Object> payload = ctx.bodyAsClass(java.util.Map.class);
                int empId = ((Number) payload.get("employeeId")).intValue();
                int month = ((Number) payload.get("month")).intValue();
                int year = ((Number) payload.get("year")).intValue();
                double basic = ((Number) payload.get("basicSalary")).doubleValue();
                double hra = ((Number) payload.get("hra")).doubleValue();
                double da = ((Number) payload.get("da")).doubleValue();
                double allowances = ((Number) payload.get("allowances")).doubleValue();
                double tax = ((Number) payload.get("taxDeduction")).doubleValue();
                double net = ((Number) payload.get("netSalary")).doubleValue();
                
                Employee emp = employeeDAO.getEmployee(empId);
                if(emp == null) throw new Exception("Employee not found");

                Salary customSalary = new Salary();
                customSalary.setEmployeeId(empId);
                customSalary.setMonth(month);
                customSalary.setYear(year);
                customSalary.setBasePay(basic);
                customSalary.setAllowances(hra + da + allowances);
                customSalary.setGrossSalary(basic + hra + da + allowances);
                customSalary.setTaxDeduction(tax);
                customSalary.setOtherDeductions(0);
                customSalary.setNetSalary(net);

                salaryDAO.saveSalary(customSalary);

                com.payroll.models.Payslip payslip = new com.payroll.models.Payslip();
                payslip.setSalaryId(customSalary.getId());
                payslip.setGenerationDate(new java.sql.Date(System.currentTimeMillis()));
                payslip.setStatus("Generated");
                int generatedId = payslipDAO.generatePayslip(payslip);

                ctx.json(Map.of("message", "Success", "payslipId", generatedId));
            } catch(Exception e) {
                ctx.status(400).json(Map.of("error", e.getMessage()));
            }
        });
        
        app.get("/api/dashboard-stats", ctx -> {
            ctx.json(Map.of(
                "totalEmployees", employeeDAO.getTotalEmployeesCount(),
                "activePayrolls", payslipDAO.getTotalPayslipsCount(),
                "totalPayrollCost", employeeDAO.getTotalPayrollCost(),
                "averageSalary", employeeDAO.getAverageSalary()
            ));
        });

        app.get("/api/dashboard-stats/departments", ctx -> {
            java.util.List<Employee> allEmployees = employeeDAO.getAllEmployees();
            java.util.Map<String, Integer> deptCounts = new java.util.HashMap<>();
            for (Employee emp : allEmployees) {
                deptCounts.put(emp.getDepartment(), deptCounts.getOrDefault(emp.getDepartment(), 0) + 1);
            }
            ctx.json(deptCounts);
        });

        app.get("/api/payslips", ctx -> {
            String pageStr = ctx.queryParam("page");
            int page = pageStr != null ? Integer.parseInt(pageStr) : 1;
            int limit = 50;
            java.util.List<com.payroll.models.Payslip> payslips = payslipDAO.getPayslipsPaginated(page, limit);
            java.util.List<java.util.Map<String, Object>> result = new java.util.ArrayList<>();
            for (com.payroll.models.Payslip p : payslips) {
                Salary s = salaryDAO.getSalary(p.getSalaryId());
                Employee e = employeeDAO.getEmployee(s.getEmployeeId());
                result.add(Map.of(
                    "id", p.getId(),
                    "salaryId", p.getSalaryId(),
                    "employeeId", e.getId(),
                    "employeeName", e.getName() + (e.getSurname() != null ? " " + e.getSurname() : ""),
                    "generationDate", p.getGenerationDate(),
                    "status", p.getStatus()
                ));
            }
            ctx.json(Map.of(
                "data", result,
                "total", payslipDAO.getTotalPayslipsCount(),
                "page", page,
                "limit", limit
            ));
        });

        app.get("/api/payslips/view/{id}", ctx -> {
            try {
                int payslipId = Integer.parseInt(ctx.pathParam("id"));
                com.payroll.models.Payslip payslip = payslipDAO.getPayslip(payslipId);
                if(payslip == null) throw new Exception("Payslip not found");
                
                Salary salary = salaryDAO.getSalary(payslip.getSalaryId());
                Employee emp = employeeDAO.getEmployee(salary.getEmployeeId());

                java.io.File file = new java.io.File("C:\\Users\\ybhav\\Desktop\\Payslip_" + payslipId + "_View.html");
                try (java.io.FileWriter writer = new java.io.FileWriter(file)) {
                    writer.write("<!DOCTYPE html><html><head><title>Payslip #" + payslipId + "</title>");
                    writer.write("<style>");
                    writer.write("body { font-family: 'Segoe UI', Tahoma, Geneva, Verdana, sans-serif; background-color: #f3f4f6; padding: 40px; color: #1f2937; }");
                    writer.write(".payslip-container { max-width: 800px; margin: 0 auto; background: white; padding: 40px; border-radius: 12px; box-shadow: 0 10px 25px rgba(0,0,0,0.1); }");
                    writer.write(".header { display: flex; justify-content: space-between; border-bottom: 2px solid #e5e7eb; padding-bottom: 20px; margin-bottom: 20px; }");
                    writer.write(".company-info h1 { margin: 0; color: #2563eb; font-size: 28px; }");
                    writer.write(".payslip-title { text-align: right; }");
                    writer.write(".payslip-title h2 { margin: 0; color: #4b5563; }");
                    writer.write(".payslip-title p { margin: 5px 0 0; color: #6b7280; }");
                    writer.write(".emp-details { display: grid; grid-template-columns: 1fr 1fr; gap: 20px; margin-bottom: 30px; background: #f9fafb; padding: 20px; border-radius: 8px; }");
                    writer.write(".details-col p { margin: 8px 0; }");
                    writer.write(".details-col span { font-weight: 600; color: #374151; display: inline-block; width: 120px; }");
                    writer.write("table { width: 100%; border-collapse: collapse; margin-bottom: 30px; }");
                    writer.write("th, td { padding: 12px 15px; border-bottom: 1px solid #e5e7eb; text-align: left; }");
                    writer.write("th { background-color: #f9fafb; color: #4b5563; font-weight: 600; text-transform: uppercase; font-size: 14px; }");
                    writer.write(".amount { text-align: right; }");
                    writer.write(".deduction { color: #ef4444; }");
                    writer.write(".net-pay { background: #2563eb; color: white; padding: 20px; border-radius: 8px; text-align: right; margin-top: 20px; }");
                    writer.write(".net-pay h3 { margin: 0; font-size: 18px; font-weight: normal; opacity: 0.9; }");
                    writer.write(".net-pay h1 { margin: 5px 0 0; font-size: 36px; }");
                    writer.write("</style></head><body>");
                    
                    writer.write("<div class='payslip-container'>");
                    writer.write("<div class='header'>");
                    writer.write("<div class='company-info'><h1>TechNova Solutions</h1><p>123 Innovation Drive, Tech City</p></div>");
                    writer.write("<div class='payslip-title'><h2>PAYSLIP</h2><p>Payslip #" + payslipId + "</p></div>");
                    writer.write("</div>");
                    
                    writer.write("<div class='emp-details'>");
                    writer.write("<div class='details-col'>");
                    writer.write("<p><span>Employee ID:</span> EMP-" + emp.getId() + "</p>");
                    writer.write("<p><span>Employee Name:</span> " + emp.getName() + " " + (emp.getSurname() != null ? emp.getSurname() : "") + "</p>");
                    writer.write("<p><span>Designation:</span> " + emp.getDesignation() + "</p>");
                    writer.write("</div>");
                    writer.write("<div class='details-col'>");
                    writer.write("<p><span>Department:</span> " + emp.getDepartment() + "</p>");
                    writer.write("<p><span>Salary Month:</span> " + salary.getMonth() + " / " + salary.getYear() + "</p>");
                    writer.write("<p><span>Date Generated:</span> " + payslip.getGenerationDate() + "</p>");
                    writer.write("</div>");
                    writer.write("</div>");
                    
                    writer.write("<table>");
                    writer.write("<thead><tr><th>Earnings</th><th class='amount'>Amount</th><th>Deductions</th><th class='amount'>Amount</th></tr></thead>");
                    writer.write("<tbody>");
                    writer.write("<tr><td>Basic Salary</td><td class='amount'>&#8377;" + salary.getBasePay() + "</td><td>Tax Deduction</td><td class='amount deduction'>-&#8377;" + salary.getTaxDeduction() + "</td></tr>");
                    writer.write("<tr><td>Allowances</td><td class='amount'>&#8377;" + salary.getAllowances() + "</td><td></td><td></td></tr>");
                    writer.write("<tr><td><strong>Gross Earnings</strong></td><td class='amount'><strong>&#8377;" + salary.getGrossSalary() + "</strong></td><td><strong>Total Deductions</strong></td><td class='amount deduction'><strong>-&#8377;" + salary.getTaxDeduction() + "</strong></td></tr>");
                    writer.write("</tbody>");
                    writer.write("</table>");
                    
                    writer.write("<div class='net-pay'>");
                    writer.write("<h3>Net Salary Payable</h3>");
                    writer.write("<h1>&#8377;" + salary.getNetSalary() + "</h1>");
                    writer.write("</div>");
                    
                    writer.write("</div></body></html>");
                }
                
                // Open in default browser
                Runtime.getRuntime().exec(new String[]{"cmd", "/c", "start", "", file.getAbsolutePath()});
                ctx.json(Map.of("message", "Payslip opened in browser"));
            } catch (Exception e) {
                ctx.status(500).json(Map.of("error", e.getMessage()));
            }
        });

        app.get("/api/payslips/export/{id}", ctx -> {
            try {
                int payslipId = Integer.parseInt(ctx.pathParam("id"));
                com.payroll.models.Payslip payslip = payslipDAO.getPayslip(payslipId);
                if(payslip == null) throw new Exception("Payslip not found");
                
                Salary salary = salaryDAO.getSalary(payslip.getSalaryId());
                Employee emp = employeeDAO.getEmployee(salary.getEmployeeId());

                java.io.File file = new java.io.File("C:\\Users\\ybhav\\Desktop\\Payslip_" + payslipId + ".txt");
                try (java.io.FileWriter writer = new java.io.FileWriter(file)) {
                    writer.write("====================================================\n");
                    writer.write("                    PAYSLIP #" + payslipId + "                  \n");
                    writer.write("====================================================\n");
                    writer.write("Company: TechNova Solutions\n");
                    writer.write("Employee ID: EMP-" + emp.getId() + "\n");
                    writer.write("Employee Name: " + emp.getName() + " " + (emp.getSurname() != null ? emp.getSurname() : "") + "\n");
                    writer.write("Designation: " + emp.getDesignation() + "\n");
                    writer.write("Department: " + emp.getDepartment() + "\n");
                    writer.write("Salary Month: " + salary.getMonth() + " / " + salary.getYear() + "\n");
                    writer.write("Date Generated: " + payslip.getGenerationDate() + "\n");
                    writer.write("----------------------------------------------------\n");
                    writer.write("Earnings:\n");
                    writer.write("  Basic Salary: Rs. " + salary.getBasePay() + "\n");
                    writer.write("  Allowances: Rs. " + salary.getAllowances() + "\n");
                    writer.write("----------------------------------------------------\n");
                    writer.write("Deductions:\n");
                    writer.write("  Tax Deduction: Rs. " + salary.getTaxDeduction() + "\n");
                    writer.write("----------------------------------------------------\n");
                    writer.write("Gross Earnings: Rs. " + salary.getGrossSalary() + "\n");
                    writer.write("Total Deductions: Rs. " + salary.getTaxDeduction() + "\n");
                    writer.write("====================================================\n");
                    writer.write("NET SALARY PAYABLE: Rs. " + salary.getNetSalary() + "\n");
                    writer.write("====================================================\n");
                }
                
                // Open in notepad
                Runtime.getRuntime().exec(new String[]{"notepad", file.getAbsolutePath()});
                ctx.json(Map.of("message", "Payslip exported and opened in Notepad"));
            } catch (Exception e) {
                ctx.status(500).json(Map.of("error", e.getMessage()));
            }
        });

        app.get("/api/payslips/export-all", ctx -> {
            try {
                java.util.List<com.payroll.models.Payslip> allPayslips = payslipDAO.getPayslipsPaginated(1, 10000);
                if(allPayslips.isEmpty()) throw new Exception("No payslips found to export");

                java.io.File file = new java.io.File("C:\\Users\\ybhav\\Desktop\\All_Payslips_Batch.txt");
                try (java.io.FileWriter writer = new java.io.FileWriter(file)) {
                    for(com.payroll.models.Payslip payslip : allPayslips) {
                        Salary salary = salaryDAO.getSalary(payslip.getSalaryId());
                        Employee emp = employeeDAO.getEmployee(salary.getEmployeeId());

                        writer.write("====================================================\n");
                        writer.write("                    PAYSLIP #" + payslip.getId() + "                  \n");
                        writer.write("====================================================\n");
                        writer.write("Employee ID: EMP-" + emp.getId() + "\n");
                        writer.write("Employee Name: " + emp.getName() + " " + (emp.getSurname() != null ? emp.getSurname() : "") + "\n");
                        writer.write("Designation: " + emp.getDesignation() + "\n");
                        writer.write("Department: " + emp.getDepartment() + "\n");
                        writer.write("Salary Month: " + salary.getMonth() + " / " + salary.getYear() + "\n");
                        writer.write("Date Generated: " + payslip.getGenerationDate() + "\n");
                        writer.write("Net Salary: Rs. " + salary.getNetSalary() + "\n");
                        writer.write("====================================================\n\n\n");
                    }
                }
                
                // Open in notepad
                Runtime.getRuntime().exec(new String[]{"notepad", file.getAbsolutePath()});
                ctx.json(Map.of("message", "All payslips exported and opened in Notepad"));
            } catch (Exception e) {
                ctx.status(500).json(Map.of("error", e.getMessage()));
            }
        });

        app.get("/api/taxes", ctx -> {
            String pageStr = ctx.queryParam("page");
            int page = pageStr != null ? Integer.parseInt(pageStr) : 1;
            int limit = 50;
            java.util.List<Salary> salaries = salaryDAO.getSalariesPaginated(page, limit);
            java.util.List<java.util.Map<String, Object>> result = new java.util.ArrayList<>();
            for (Salary s : salaries) {
                Employee e = employeeDAO.getEmployee(s.getEmployeeId());
                result.add(Map.of(
                    "id", s.getId(),
                    "employeeId", e.getId(),
                    "employeeName", e.getName() + (e.getSurname() != null ? " " + e.getSurname() : ""),
                    "grossSalary", s.getGrossSalary(),
                    "taxDeduction", s.getTaxDeduction(),
                    "netSalary", s.getNetSalary()
                ));
            }
            ctx.json(Map.of(
                "data", result,
                "total", salaryDAO.getTotalSalariesCount(),
                "page", page,
                "limit", limit
            ));
        });

        app.post("/api/payroll/batch", ctx -> {
            try {
                java.util.List<Employee> allEmployees = employeeDAO.getAllEmployees();
                int month = java.time.LocalDate.now().getMonthValue();
                int year = java.time.LocalDate.now().getYear();
                int count = 0;
                for (Employee emp : allEmployees) {
                    Salary result = payrollService.calculateSalary(emp, month, year, 1000); // default allowance
                    salaryDAO.saveSalary(result);
                    
                    com.payroll.models.Payslip payslip = new com.payroll.models.Payslip();
                    payslip.setSalaryId(result.getId()); 
                    payslip.setGenerationDate(new java.sql.Date(System.currentTimeMillis()));
                    payslip.setStatus("Generated");
                    payslipDAO.generatePayslip(payslip);
                    count++;
                }
                ctx.json(Map.of("processedCount", count));
            } catch (Exception e) {
                ctx.status(500).json(Map.of("error", e.getMessage()));
            }
        });

        app.post("/api/payroll/reset", ctx -> {
            try {
                payslipDAO.deleteAllPayslips();
                salaryDAO.deleteAllSalaries();
                ctx.json(Map.of("message", "Data reset successful"));
            } catch (Exception e) {
                ctx.status(500).json(Map.of("error", e.getMessage()));
            }
        });

        System.out.println("Server started on http://localhost:8080");
        System.out.println("View the frontend Dashboard at http://localhost:8080/index.html");
    }
}
