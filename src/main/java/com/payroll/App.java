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

        // Preview Salary without saving (for the custom editor) - Supports GET, POST, Query Params and JSON Body
        io.javalin.http.Handler previewSalaryHandler = ctx -> {
            try {
                int empId = 0;
                int month = java.time.LocalDate.now().getMonthValue();
                int year = java.time.LocalDate.now().getYear();
                double additionalAllowances = 0.0;

                if (ctx.queryParam("empId") != null) {
                    empId = Integer.parseInt(ctx.queryParam("empId"));
                    if (ctx.queryParam("month") != null) month = Integer.parseInt(ctx.queryParam("month"));
                    if (ctx.queryParam("year") != null) year = Integer.parseInt(ctx.queryParam("year"));
                    if (ctx.queryParam("allowances") != null) additionalAllowances = Double.parseDouble(ctx.queryParam("allowances"));
                } else if (ctx.body() != null && !ctx.body().trim().isEmpty()) {
                    try {
                        java.util.Map<String, Object> bodyMap = ctx.bodyAsClass(java.util.Map.class);
                        if (bodyMap.containsKey("empId")) empId = ((Number) bodyMap.get("empId")).intValue();
                        else if (bodyMap.containsKey("employeeId")) empId = ((Number) bodyMap.get("employeeId")).intValue();
                        if (bodyMap.containsKey("month")) month = ((Number) bodyMap.get("month")).intValue();
                        if (bodyMap.containsKey("year")) year = ((Number) bodyMap.get("year")).intValue();
                        if (bodyMap.containsKey("allowances")) additionalAllowances = ((Number) bodyMap.get("allowances")).doubleValue();
                    } catch (Exception ignored) {}
                }

                if (empId <= 0) {
                    ctx.status(400).json(Map.of("error", "Invalid or missing employee ID"));
                    return;
                }

                Employee emp = employeeDAO.getEmployee(empId);
                if (emp == null) {
                    ctx.status(404).json(Map.of("error", "Employee not found"));
                    return;
                }

                double basic = emp.getBaseSalary();
                double hra = Math.round(basic * 0.20 * 100.0) / 100.0;
                double da = Math.round(basic * 0.10 * 100.0) / 100.0;
                double gross = Math.round((basic + hra + da + additionalAllowances) * 100.0) / 100.0;
                double tax = Math.round((gross * 0.15) * 100.0) / 100.0;
                double net = Math.round((gross - tax) * 100.0) / 100.0;

                java.util.Map<String, Object> previewMap = new java.util.LinkedHashMap<>();
                previewMap.put("employeeId", empId);
                previewMap.put("employeeName", emp.getName() + (emp.getSurname() != null && !emp.getSurname().trim().isEmpty() ? " " + emp.getSurname() : ""));
                previewMap.put("department", emp.getDepartment() != null ? emp.getDepartment() : "General");
                previewMap.put("designation", emp.getDesignation() != null ? emp.getDesignation() : "Staff");
                previewMap.put("month", month);
                previewMap.put("year", year);
                previewMap.put("basicSalary", basic);
                previewMap.put("hra", hra);
                previewMap.put("da", da);
                previewMap.put("allowances", additionalAllowances);
                previewMap.put("grossSalary", gross);
                previewMap.put("taxDeduction", tax);
                previewMap.put("netSalary", net);

                ctx.json(previewMap);
            } catch (Exception e) {
                ctx.status(400).json(Map.of("error", e.getMessage() != null ? e.getMessage() : "Calculation error"));
            }
        };

        app.post("/api/calculate/preview", previewSalaryHandler);
        app.get("/api/calculate/preview", previewSalaryHandler);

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

                ctx.json(Map.of("message", "Success", "payslipId", generatedId, "salaryId", customSalary.getId()));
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

        // Dedicated Payslip Data Endpoint (Structured JSON for in-app preview)
        app.get("/api/payslips/data/{id}", ctx -> {
            try {
                int payslipId = Integer.parseInt(ctx.pathParam("id"));
                com.payroll.models.Payslip payslip = payslipDAO.getPayslip(payslipId);
                if (payslip == null) {
                    ctx.status(404).json(Map.of("error", "Payslip #" + payslipId + " not found"));
                    return;
                }
                Salary salary = salaryDAO.getSalary(payslip.getSalaryId());
                Employee emp = employeeDAO.getEmployee(salary.getEmployeeId());

                double base = salary.getBasePay();
                double hra = Math.round(base * 0.20 * 100.0) / 100.0;
                double da = Math.round(base * 0.10 * 100.0) / 100.0;
                double otherAllowances = Math.max(0, Math.round((salary.getAllowances() - (hra + da)) * 100.0) / 100.0);

                java.util.Map<String, Object> salaryMap = new java.util.LinkedHashMap<>();
                salaryMap.put("month", salary.getMonth());
                salaryMap.put("year", salary.getYear());
                salaryMap.put("basePay", salary.getBasePay());
                salaryMap.put("hra", hra);
                salaryMap.put("da", da);
                salaryMap.put("allowances", salary.getAllowances());
                salaryMap.put("otherAllowances", otherAllowances);
                salaryMap.put("grossSalary", salary.getGrossSalary());
                salaryMap.put("taxDeduction", salary.getTaxDeduction());
                salaryMap.put("otherDeductions", salary.getOtherDeductions());
                salaryMap.put("netSalary", salary.getNetSalary());

                java.util.Map<String, Object> empMap = new java.util.LinkedHashMap<>();
                empMap.put("id", emp.getId());
                empMap.put("name", emp.getName());
                empMap.put("surname", emp.getSurname() != null ? emp.getSurname() : "");
                empMap.put("fullName", emp.getName() + (emp.getSurname() != null && !emp.getSurname().isEmpty() ? " " + emp.getSurname() : ""));
                empMap.put("department", emp.getDepartment() != null ? emp.getDepartment() : "General");
                empMap.put("designation", emp.getDesignation() != null ? emp.getDesignation() : "Staff");

                java.util.Map<String, Object> payslipMap = new java.util.LinkedHashMap<>();
                payslipMap.put("id", payslip.getId());
                payslipMap.put("salaryId", salary.getId());
                payslipMap.put("generationDate", payslip.getGenerationDate().toString());
                payslipMap.put("status", payslip.getStatus());
                payslipMap.put("employee", empMap);
                payslipMap.put("salary", salaryMap);

                ctx.json(payslipMap);
            } catch (Exception e) {
                ctx.status(400).json(Map.of("error", e.getMessage()));
            }
        });

        // Dedicated Payslip HTML Endpoint (Direct render for browser / iframe / printable)
        app.get("/api/payslips/html/{id}", ctx -> {
            try {
                int payslipId = Integer.parseInt(ctx.pathParam("id"));
                com.payroll.models.Payslip payslip = payslipDAO.getPayslip(payslipId);
                if (payslip == null) {
                    ctx.status(404).contentType("text/html").result("<h2>Payslip not found</h2>");
                    return;
                }
                Salary salary = salaryDAO.getSalary(payslip.getSalaryId());
                Employee emp = employeeDAO.getEmployee(salary.getEmployeeId());
                String html = buildPayslipHtml(payslipId, payslip, salary, emp);
                ctx.contentType("text/html; charset=UTF-8").result(html);
            } catch (Exception e) {
                ctx.status(500).contentType("text/html").result("<h2>Error rendering payslip: " + e.getMessage() + "</h2>");
            }
        });

        // Payslip View Endpoint - Returns HTML if requested by browser/iframe, or JSON if called via API
        app.get("/api/payslips/view/{id}", ctx -> {
            try {
                int payslipId = Integer.parseInt(ctx.pathParam("id"));
                com.payroll.models.Payslip payslip = payslipDAO.getPayslip(payslipId);
                if (payslip == null) {
                    ctx.status(404).json(Map.of("error", "Payslip not found"));
                    return;
                }
                Salary salary = salaryDAO.getSalary(payslip.getSalaryId());
                Employee emp = employeeDAO.getEmployee(salary.getEmployeeId());
                String html = buildPayslipHtml(payslipId, payslip, salary, emp);

                String accept = ctx.header("Accept");
                if (accept != null && accept.contains("text/html")) {
                    ctx.contentType("text/html; charset=UTF-8").result(html);
                    return;
                }

                // If JSON requested (e.g. from fetch), return JSON with html and url
                ctx.json(Map.of(
                    "message", "Payslip generated",
                    "payslipId", payslipId,
                    "htmlUrl", "/api/payslips/html/" + payslipId,
                    "html", html
                ));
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

                String userHome = System.getProperty("user.home");
                java.io.File desktopDir = new java.io.File(userHome, "Desktop");
                if (!desktopDir.exists()) desktopDir = new java.io.File(userHome);
                java.io.File file = new java.io.File(desktopDir, "Payslip_" + payslipId + ".txt");

                double base = salary.getBasePay();
                double hra = Math.round(base * 0.20 * 100.0) / 100.0;
                double da = Math.round(base * 0.10 * 100.0) / 100.0;
                double otherAllowances = Math.max(0, Math.round((salary.getAllowances() - (hra + da)) * 100.0) / 100.0);

                try (java.io.FileWriter writer = new java.io.FileWriter(file)) {
                    writer.write("====================================================\n");
                    writer.write("           TECHNOVA PAYROLL MANAGEMENT SYSTEM       \n");
                    writer.write("                    OFFICIAL PAYSLIP                \n");
                    writer.write("====================================================\n");
                    writer.write("Payslip ID   : #" + payslipId + "\n");
                    writer.write("Status       : " + payslip.getStatus() + "\n");
                    writer.write("Date Issued  : " + payslip.getGenerationDate() + "\n");
                    writer.write("----------------------------------------------------\n");
                    writer.write("EMPLOYEE DETAILS:\n");
                    writer.write("  Employee ID  : EMP-" + emp.getId() + "\n");
                    writer.write("  Full Name    : " + emp.getName() + " " + (emp.getSurname() != null ? emp.getSurname() : "") + "\n");
                    writer.write("  Department   : " + (emp.getDepartment() != null ? emp.getDepartment() : "General") + "\n");
                    writer.write("  Designation  : " + (emp.getDesignation() != null ? emp.getDesignation() : "Staff") + "\n");
                    writer.write("  Pay Period   : " + salary.getMonth() + " / " + salary.getYear() + "\n");
                    writer.write("----------------------------------------------------\n");
                    writer.write("EARNINGS BREAKDOWN:\n");
                    writer.write(String.format("  Basic Salary        : Rs. %,.2f\n", base));
                    writer.write(String.format("  HRA (20%%)          : Rs. %,.2f\n", hra));
                    writer.write(String.format("  DA (10%%)           : Rs. %,.2f\n", da));
                    writer.write(String.format("  Special Allowances  : Rs. %,.2f\n", otherAllowances));
                    writer.write(String.format("  Gross Earnings      : Rs. %,.2f\n", salary.getGrossSalary()));
                    writer.write("----------------------------------------------------\n");
                    writer.write("DEDUCTIONS BREAKDOWN:\n");
                    writer.write(String.format("  Income Tax (TDS)    : -Rs. %,.2f\n", salary.getTaxDeduction()));
                    writer.write(String.format("  Other Deductions    : -Rs. %,.2f\n", salary.getOtherDeductions()));
                    writer.write(String.format("  Total Deductions    : -Rs. %,.2f\n", salary.getTaxDeduction() + salary.getOtherDeductions()));
                    writer.write("====================================================\n");
                    writer.write(String.format("NET SALARY PAYABLE    : Rs. %,.2f\n", salary.getNetSalary()));
                    writer.write("====================================================\n");
                    writer.write("Note: Electronically generated. No signature required.\n");
                }
                
                // Automatically open in Notepad
                try {
                    new ProcessBuilder("notepad.exe", file.getAbsolutePath()).start();
                } catch (Exception ex) {
                    Runtime.getRuntime().exec(new String[]{"notepad", file.getAbsolutePath()});
                }

                ctx.json(Map.of(
                    "message", "Payslip exported and opened in Notepad",
                    "filePath", file.getAbsolutePath(),
                    "payslipId", payslipId
                ));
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

    public static String buildPayslipHtml(int payslipId, com.payroll.models.Payslip payslip, Salary salary, Employee emp) {
        double base = salary.getBasePay();
        double hra = Math.round(base * 0.20 * 100.0) / 100.0;
        double da = Math.round(base * 0.10 * 100.0) / 100.0;
        double otherAllowances = Math.max(0, Math.round((salary.getAllowances() - (hra + da)) * 100.0) / 100.0);
        String empFullName = emp.getName() + (emp.getSurname() != null && !emp.getSurname().trim().isEmpty() ? " " + emp.getSurname() : "");

        StringBuilder sb = new StringBuilder();
        sb.append("<!DOCTYPE html>\n<html lang='en'>\n<head>\n");
        sb.append("<meta charset='UTF-8'>\n<meta name='viewport' content='width=device-width, initial-scale=1.0'>\n");
        sb.append("<title>Payslip #").append(payslipId).append(" - ").append(empFullName).append("</title>\n");
        sb.append("<link rel='preconnect' href='https://fonts.googleapis.com'>\n");
        sb.append("<link rel='stylesheet' href='https://fonts.googleapis.com/css2?family=Outfit:wght@600;700;800&family=Plus+Jakarta+Sans:wght@400;500;600;700&display=swap'>\n");
        sb.append("<style>\n");
        sb.append("  :root { --font-display: 'Outfit', sans-serif; --font-body: 'Plus Jakarta Sans', sans-serif; }\n");
        sb.append("  * { box-sizing: border-box; margin: 0; padding: 0; }\n");
        sb.append("  body { font-family: var(--font-body); background-color: #0a0b0f; color: #f8fafc; padding: 32px 16px; min-height: 100vh; }\n");
        sb.append("  .action-bar { max-width: 820px; margin: 0 auto 20px; display: flex; justify-content: space-between; align-items: center; }\n");
        sb.append("  .btn-print { background: linear-gradient(135deg, #2563eb, #4f46e5); color: #fff; border: none; padding: 10px 20px; border-radius: 8px; font-weight: 700; font-size: 14px; cursor: pointer; transition: opacity 0.2s; }\n");
        sb.append("  .btn-print:hover { opacity: 0.9; }\n");
        sb.append("  .payslip-container { max-width: 820px; margin: 0 auto; background: #12141c; border: 1px solid #232736; border-radius: 14px; padding: 36px 40px; box-shadow: 0 10px 30px rgba(0,0,0,0.35); position: relative; }\n");
        sb.append("  .header { display: flex; justify-content: space-between; align-items: flex-start; border-bottom: 1px solid #232736; padding-bottom: 24px; margin-bottom: 24px; }\n");
        sb.append("  .company-info h1 { font-family: var(--font-display); font-size: 26px; font-weight: 800; color: #3b82f6; letter-spacing: -0.02em; }\n");
        sb.append("  .company-info p { color: #94a3b8; font-size: 13px; margin-top: 4px; }\n");
        sb.append("  .payslip-badge { text-align: right; }\n");
        sb.append("  .badge-tag { background: rgba(59, 130, 246, 0.15); color: #60a5fa; border: 1px solid rgba(59, 130, 246, 0.3); padding: 4px 10px; border-radius: 6px; font-size: 12px; font-weight: 700; text-transform: uppercase; letter-spacing: 0.05em; display: inline-block; }\n");
        sb.append("  .payslip-badge h2 { font-family: var(--font-display); font-size: 22px; font-weight: 700; color: #f8fafc; margin-top: 6px; }\n");
        sb.append("  .payslip-badge p { color: #94a3b8; font-size: 13px; margin-top: 2px; }\n");
        sb.append("  .emp-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; background: #161924; padding: 20px 24px; border-radius: 10px; border: 1px solid #282d3e; margin-bottom: 28px; }\n");
        sb.append("  .emp-item { display: flex; justify-content: space-between; font-size: 14px; }\n");
        sb.append("  .emp-item span.lbl { color: #94a3b8; font-weight: 500; }\n");
        sb.append("  .emp-item span.val { color: #f8fafc; font-weight: 600; }\n");
        sb.append("  .tables-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 20px; margin-bottom: 28px; }\n");
        sb.append("  .sub-table { width: 100%; border-collapse: collapse; }\n");
        sb.append("  .sub-table th { background: #161924; color: #94a3b8; font-size: 12px; font-weight: 700; text-transform: uppercase; letter-spacing: 0.05em; padding: 10px 14px; text-align: left; border-bottom: 1px solid #282d3e; }\n");
        sb.append("  .sub-table td { padding: 12px 14px; font-size: 14px; border-bottom: 1px solid #1f2333; }\n");
        sb.append("  .sub-table td.amt { text-align: right; font-variant-numeric: tabular-nums; font-weight: 600; }\n");
        sb.append("  .sub-table tr.total-row td { background: #161924; font-weight: 700; color: #f8fafc; border-top: 1px solid #3b425a; }\n");
        sb.append("  .text-danger { color: #f43f5e; }\n");
        sb.append("  .net-card { background: linear-gradient(135deg, rgba(37, 99, 235, 0.15), rgba(79, 70, 229, 0.15)); border: 1px solid rgba(59, 130, 246, 0.35); border-radius: 12px; padding: 24px 28px; display: flex; justify-content: space-between; align-items: center; margin-bottom: 24px; }\n");
        sb.append("  .net-card .lbl { font-size: 13px; font-weight: 700; text-transform: uppercase; letter-spacing: 0.08em; color: #93c5fd; }\n");
        sb.append("  .net-card .sub { font-size: 12px; color: #94a3b8; margin-top: 4px; }\n");
        sb.append("  .net-card .val { font-family: var(--font-display); font-size: 32px; font-weight: 800; color: #60a5fa; letter-spacing: -0.02em; }\n");
        sb.append("  .footer-meta { display: flex; justify-content: space-between; align-items: center; border-top: 1px solid #232736; padding-top: 18px; font-size: 12px; color: #64748b; }\n");
        sb.append("  @media print {\n");
        sb.append("    body { background: #fff !important; color: #000 !important; padding: 0 !important; }\n");
        sb.append("    .action-bar { display: none !important; }\n");
        sb.append("    .payslip-container { background: #fff !important; border: 1px solid #ccc !important; box-shadow: none !important; color: #000 !important; padding: 20px !important; }\n");
        sb.append("    .company-info h1 { color: #1d4ed8 !important; }\n");
        sb.append("    .company-info p, .payslip-badge p, .emp-item span.lbl, .footer-meta { color: #475569 !important; }\n");
        sb.append("    .payslip-badge h2, .emp-item span.val, .sub-table td { color: #000 !important; }\n");
        sb.append("    .emp-grid, .sub-table th, .sub-table tr.total-row td { background: #f8fafc !important; border-color: #e2e8f0 !important; }\n");
        sb.append("    .sub-table td { border-color: #e2e8f0 !important; }\n");
        sb.append("    .net-card { background: #f0fdf4 !important; border-color: #86efac !important; }\n");
        sb.append("    .net-card .lbl { color: #166534 !important; }\n");
        sb.append("    .net-card .val { color: #15803d !important; }\n");
        sb.append("  }\n");
        sb.append("</style>\n</head>\n<body>\n");
        sb.append("<div class='action-bar'>\n");
        sb.append("  <span style='font-size:14px; color:#94a3b8;'>Official Payslip Document</span>\n");
        sb.append("  <div>\n");
        sb.append("    <button class='btn-print' onclick='window.print()'>Print / Save as PDF</button>\n");
        sb.append("  </div>\n");
        sb.append("</div>\n");
        sb.append("<div class='payslip-container'>\n");
        sb.append("  <div class='header'>\n");
        sb.append("    <div class='company-info'>\n");
        sb.append("      <h1>TechNova Solutions</h1>\n");
        sb.append("      <p>123 Innovation Drive, Financial Cyber City</p>\n");
        sb.append("      <p>Payroll Operations Division | payroll@technova.internal</p>\n");
        sb.append("    </div>\n");
        sb.append("    <div class='payslip-badge'>\n");
        sb.append("      <span class='badge-tag'>").append(payslip.getStatus()).append("</span>\n");
        sb.append("      <h2>PAYSLIP #").append(payslipId).append("</h2>\n");
        sb.append("      <p>Generated: ").append(payslip.getGenerationDate()).append("</p>\n");
        sb.append("    </div>\n");
        sb.append("  </div>\n");
        sb.append("  <div class='emp-grid'>\n");
        sb.append("    <div class='emp-item'><span class='lbl'>Employee Name:</span><span class='val'>").append(empFullName).append("</span></div>\n");
        sb.append("    <div class='emp-item'><span class='lbl'>Employee ID:</span><span class='val'>EMP-").append(emp.getId()).append("</span></div>\n");
        sb.append("    <div class='emp-item'><span class='lbl'>Department:</span><span class='val'>").append(emp.getDepartment() != null ? emp.getDepartment() : "General").append("</span></div>\n");
        sb.append("    <div class='emp-item'><span class='lbl'>Designation:</span><span class='val'>").append(emp.getDesignation() != null ? emp.getDesignation() : "Staff").append("</span></div>\n");
        sb.append("    <div class='emp-item'><span class='lbl'>Pay Cycle:</span><span class='val'>").append(salary.getMonth()).append(" / ").append(salary.getYear()).append("</span></div>\n");
        sb.append("    <div class='emp-item'><span class='lbl'>Salary ID:</span><span class='val'>SAL-").append(salary.getId()).append("</span></div>\n");
        sb.append("  </div>\n");
        sb.append("  <div class='tables-grid'>\n");
        sb.append("    <div>\n");
        sb.append("      <table class='sub-table'>\n");
        sb.append("        <thead><tr><th>Earnings Component</th><th style='text-align:right;'>Amount</th></tr></thead>\n");
        sb.append("        <tbody>\n");
        sb.append("          <tr><td>Basic Salary</td><td class='amt'>&#8377;").append(String.format("%,.2f", base)).append("</td></tr>\n");
        sb.append("          <tr><td>HRA (20%)</td><td class='amt'>&#8377;").append(String.format("%,.2f", hra)).append("</td></tr>\n");
        sb.append("          <tr><td>DA (10%)</td><td class='amt'>&#8377;").append(String.format("%,.2f", da)).append("</td></tr>\n");
        sb.append("          <tr><td>Special Allowances</td><td class='amt'>&#8377;").append(String.format("%,.2f", otherAllowances)).append("</td></tr>\n");
        sb.append("          <tr class='total-row'><td>Gross Earnings</td><td class='amt'>&#8377;").append(String.format("%,.2f", salary.getGrossSalary())).append("</td></tr>\n");
        sb.append("        </tbody>\n");
        sb.append("      </table>\n");
        sb.append("    </div>\n");
        sb.append("    <div>\n");
        sb.append("      <table class='sub-table'>\n");
        sb.append("        <thead><tr><th>Deductions</th><th style='text-align:right;'>Amount</th></tr></thead>\n");
        sb.append("        <tbody>\n");
        sb.append("          <tr><td>Income Tax (TDS)</td><td class='amt text-danger'>- &#8377;").append(String.format("%,.2f", salary.getTaxDeduction())).append("</td></tr>\n");
        sb.append("          <tr><td>PF & Other Deductions</td><td class='amt text-danger'>- &#8377;").append(String.format("%,.2f", salary.getOtherDeductions())).append("</td></tr>\n");
        sb.append("          <tr><td>&nbsp;</td><td>&nbsp;</td></tr>\n");
        sb.append("          <tr><td>&nbsp;</td><td>&nbsp;</td></tr>\n");
        sb.append("          <tr class='total-row'><td>Total Deductions</td><td class='amt text-danger'>- &#8377;").append(String.format("%,.2f", salary.getTaxDeduction() + salary.getOtherDeductions())).append("</td></tr>\n");
        sb.append("        </tbody>\n");
        sb.append("      </table>\n");
        sb.append("    </div>\n");
        sb.append("  </div>\n");
        sb.append("  <div class='net-card'>\n");
        sb.append("    <div>\n");
        sb.append("      <div class='lbl'>Net Salary Payable</div>\n");
        sb.append("      <div class='sub'>Disbursed directly to registered payroll bank account</div>\n");
        sb.append("    </div>\n");
        sb.append("    <div class='val'>&#8377;").append(String.format("%,.2f", salary.getNetSalary())).append("</div>\n");
        sb.append("  </div>\n");
        sb.append("  <div class='footer-meta'>\n");
        sb.append("    <span>Confidential & Proprietary • TechNova Systems Inc.</span>\n");
        sb.append("    <span>Verification Hash: ").append(Integer.toHexString(payslipId * 31 + salary.getId() * 17)).append("-TNX</span>\n");
        sb.append("  </div>\n");
        sb.append("</div>\n");
        sb.append("</body>\n</html>\n");
        return sb.toString();
    }
}
