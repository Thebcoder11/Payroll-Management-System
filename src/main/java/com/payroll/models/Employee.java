package com.payroll.models;

import java.sql.Date;

public class Employee {
    private int id;
    private String name;
    private String surname;
    private int age;
    private String department;
    private String designation;
    private double baseSalary;
    private Date dateJoined;

    public Employee() {}

    public Employee(int id, String name, String surname, int age, String department, String designation, double baseSalary, Date dateJoined) {
        this.id = id;
        this.name = name;
        this.surname = surname;
        this.age = age;
        this.department = department;
        this.designation = designation;
        this.baseSalary = baseSalary;
        this.dateJoined = dateJoined;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    
    public String getSurname() { return surname; }
    public void setSurname(String surname) { this.surname = surname; }
    
    public int getAge() { return age; }
    public void setAge(int age) { this.age = age; }
    
    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }
    
    public String getDesignation() { return designation; }
    public void setDesignation(String designation) { this.designation = designation; }
    
    public double getBaseSalary() { return baseSalary; }
    public void setBaseSalary(double baseSalary) { this.baseSalary = baseSalary; }
    
    public Date getDateJoined() { return dateJoined; }
    public void setDateJoined(Date dateJoined) { this.dateJoined = dateJoined; }
}
