// app.js - Frontend Logic Connecting to Java Backend

// --- User Management ---

// --- User Management ---

window.loadUsers = async () => {
    try {
        const response = await fetch('/api/users');
        const data = await response.json();
        const tbody = document.getElementById('users-table-body');
        if(!tbody) return;
        tbody.innerHTML = '';
        
        if (data.data.length === 0) {
            tbody.innerHTML = '<tr><td colspan="4" style="padding: 1rem; text-align: center;">No users found.</td></tr>';
            return;
        }

        data.data.forEach(user => {
            const tr = document.createElement('tr');
            tr.innerHTML = `
                <td>#USR-${user.id}</td>
                <td style="font-weight: 500;">${user.username}</td>
                <td>
                    <span class="badge badge-primary">
                        ${user.role}
                    </span>
                </td>
                <td style="text-align: right;">
                    <button class="btn btn-danger" style="padding: 0.35rem 0.6rem;" onclick="deleteUser(${user.id}, '${user.username}')" title="Delete User">
                        <span class="material-symbols-outlined" style="font-size: 1.1rem;">delete</span>
                    </button>
                </td>
            `;
            tbody.appendChild(tr);
        });
    } catch (error) {
        console.error('Error loading users:', error);
        showToast("Failed to load users.", "error");
    }
};

window.openAddUserModal = () => {
    document.getElementById('addUserForm').reset();
    document.getElementById('addUserModal').style.display = 'flex';
};

window.closeAddUserModal = () => {
    document.getElementById('addUserModal').style.display = 'none';
};

window.submitUserForm = async (event) => {
    event.preventDefault();
    const user = {
        username: document.getElementById('newUsername').value,
        password: document.getElementById('newUserPassword').value,
        role: document.getElementById('newUserRole').value
    };

    try {
        const response = await fetch('/api/users', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(user)
        });

        if (response.ok) {
            showToast("User added successfully", "success");
            window.closeAddUserModal();
            window.loadUsers();
        } else {
            const err = await response.json();
            showToast(err.error || "Failed to add user", "error");
        }
    } catch (error) {
        showToast("Network error", "error");
    }
};

window.deleteUser = async (id, username) => {
    if(!confirm(`Are you sure you want to delete user '${username}'?`)) return;

    try {
        const response = await fetch(`/api/users/${id}`, {
            method: 'DELETE'
        });

        if (response.ok) {
            showToast("User deleted", "success");
            window.loadUsers();
        } else {
            showToast("Failed to delete user", "error");
        }
    } catch (error) {
        showToast("Network error", "error");
    }
};

document.addEventListener('DOMContentLoaded', () => {
    // 1. Setup Toast Container
    const toastContainer = document.createElement('div');
    toastContainer.id = 'toast-container';
    document.body.appendChild(toastContainer);

    window.showToast = (message, type = 'info') => {
        const toast = document.createElement('div');
        toast.className = `toast ${type}`;
        
        let icon = 'info';
        let color = 'var(--accent-primary)';
        if (type === 'success') { icon = 'check_circle'; color = 'var(--color-success)'; }
        if (type === 'error') { icon = 'error'; color = 'var(--accent-secondary)'; }

        toast.innerHTML = `<span class="material-symbols-outlined" style="color: ${color}; font-size: 1.25rem;">${icon}</span> ${message}`;
        toastContainer.appendChild(toast);
        
        setTimeout(() => {
            toast.classList.add('fade-out');
            setTimeout(() => toast.remove(), 300);
        }, 3000);
    };

    // Restore saved theme preference
    const savedTheme = localStorage.getItem('pms_theme');
    if (savedTheme && savedTheme !== 'default') {
        document.documentElement.classList.add(`theme-${savedTheme}`);
    }

    // 1.1 Auth Logic
    window.handleLogin = async (e) => {
        e.preventDefault();
        const user = document.getElementById('loginUsername').value;
        const pass = document.getElementById('loginPassword').value;
        
        try {
            const response = await fetch('/api/login', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ username: user, password: pass })
            });
            
            if (response.ok) {
                const data = await response.json();
                document.getElementById('login-screen').style.display = 'none';
                document.getElementById('app-container').style.display = 'flex';
                
                // Set user role
                if(document.getElementById('admin-badge')) document.getElementById('admin-badge').textContent = data.user.role;
                
                showToast(data.message, "success");
                loadDashboardStats();
            } else {
                showToast("Invalid credentials", "error");
            }
        } catch (error) {
            showToast("Backend connection failed", "error");
        }
    };

    // Global variable to store average salary for the payslip modal
    window.companyAvgSalary = 0;

    function formatCurrency(val) {
        if (val >= 10000000) return '₹' + (val / 10000000).toFixed(2) + ' Cr';
        if (val >= 100000) return '₹' + (val / 100000).toFixed(2) + ' L';
        return '₹' + val.toLocaleString('en-IN', { maximumFractionDigits: 0 });
    }

    // Global chart instances
    window.dashboardCharts = { pie: null, bar: null, budget: null, structure: null };

    const SWISS_COLORS = [
        { bg: '#2563eb', border: '#1d4ed8' }, // Swiss Cobalt
        { bg: '#059669', border: '#047857' }, // Swiss Emerald
        { bg: '#7c3aed', border: '#6d28d9' }, // Swiss Violet
        { bg: '#d97706', border: '#b45309' }, // Swiss Amber
        { bg: '#0284c7', border: '#0369a1' }, // Swiss Sky
        { bg: '#e11d48', border: '#be123c' }, // Swiss Rose
        { bg: '#0d9488', border: '#0f766e' }, // Swiss Teal
        { bg: '#4f46e5', border: '#4338ca' }, // Swiss Indigo
        { bg: '#64748b', border: '#475569' }  // Swiss Slate
    ];

    window.filterEmployeesByDepartment = (dept) => {
        const empNav = document.querySelectorAll('.nav-item')[1];
        switchTab('employees', empNav);
        const searchInput = document.getElementById('employeeSearchInput');
        if (searchInput) {
            searchInput.value = dept;
            loadEmployeesPage(1, dept);
        }
    };

    // 2. Fetch Dashboard Stats & Department Analytics
    async function loadDashboardStats() {
        try {
            const [statsRes, deptRes] = await Promise.all([
                fetch('/api/dashboard-stats'),
                fetch('/api/dashboard-stats/departments')
            ]);
            const data = await statsRes.json();
            const deptData = await deptRes.json();
            
            // Render KPI Grid
            const statsGrid = document.getElementById('stats-grid');
            if(statsGrid) {
                statsGrid.innerHTML = `
                    <div class="glass-card kpi-card">
                        <div class="kpi-top">
                            <span class="stat-label">Total Workforce</span>
                            <span class="material-symbols-outlined" style="font-size: 1.25rem; color: var(--accent-primary);">groups</span>
                        </div>
                        <div class="stat-value">${data.totalEmployees.toLocaleString('en-IN')}</div>
                        <div class="kpi-subtext">
                            <span class="badge badge-primary">Active</span>
                            <span>Across ${Object.keys(deptData).length} Business Units</span>
                        </div>
                    </div>
                    <div class="glass-card kpi-card">
                        <div class="kpi-top">
                            <span class="stat-label">Active Payrolls</span>
                            <span class="material-symbols-outlined" style="font-size: 1.25rem; color: var(--color-success);">receipt_long</span>
                        </div>
                        <div class="stat-value">${data.activePayrolls.toLocaleString('en-IN')}</div>
                        <div class="kpi-subtext">
                            <span style="color: var(--color-success); font-weight: 600;">● Real-time</span>
                            <span>Current Payroll Cycle</span>
                        </div>
                    </div>
                    <div class="glass-card kpi-card">
                        <div class="kpi-top">
                            <span class="stat-label">Monthly Payroll Cost</span>
                            <span class="material-symbols-outlined" style="font-size: 1.25rem; color: var(--accent-primary);">payments</span>
                        </div>
                        <div class="stat-value" title="₹${data.totalPayrollCost.toLocaleString('en-IN')}">${formatCurrency(data.totalPayrollCost)}</div>
                        <div class="kpi-subtext">
                            <span>Estimated Monthly Outflow</span>
                        </div>
                    </div>
                    <div class="glass-card kpi-card">
                        <div class="kpi-top">
                            <span class="stat-label">Average Base Salary</span>
                            <span class="material-symbols-outlined" style="font-size: 1.25rem; color: var(--accent-primary);">trending_up</span>
                        </div>
                        <div class="stat-value" title="₹${data.averageSalary.toLocaleString('en-IN')}">${formatCurrency(data.averageSalary)}</div>
                        <div class="kpi-subtext">
                            <span>Per Employee Benchmark</span>
                        </div>
                    </div>
                `;
                window.companyAvgSalary = data.averageSalary;
            }

            // Department Analytics Calculation
            const deptLabels = Object.keys(deptData).sort((a, b) => deptData[b] - deptData[a]);
            const deptCounts = deptLabels.map(l => deptData[l]);
            const totalDeptCount = deptCounts.reduce((sum, c) => sum + c, 0) || 1;

            if (typeof Chart !== 'undefined') {
                Chart.defaults.font.family = "'Plus Jakarta Sans', -apple-system, BlinkMacSystemFont, sans-serif";
                Chart.defaults.color = '#94a3b8';
            }

            // Render Donut Chart (Department Workforce Distribution)
            const pieCanvas = document.getElementById('deptPieChart');
            if (pieCanvas && typeof Chart !== 'undefined') {
                if (window.dashboardCharts.pie) window.dashboardCharts.pie.destroy();
                window.dashboardCharts.pie = new Chart(pieCanvas, {
                    type: 'doughnut',
                    data: {
                        labels: deptLabels,
                        datasets: [{
                            data: deptCounts,
                            backgroundColor: deptLabels.map((_, i) => SWISS_COLORS[i % SWISS_COLORS.length].bg),
                            borderColor: 'transparent',
                            borderWidth: 2,
                            hoverOffset: 6
                        }]
                    },
                    options: {
                        responsive: true,
                        maintainAspectRatio: false,
                        cutout: '66%',
                        plugins: {
                            legend: {
                                position: 'right',
                                labels: {
                                    color: '#cbd5e1',
                                    boxWidth: 12,
                                    boxHeight: 12,
                                    font: { family: "'Plus Jakarta Sans', sans-serif", size: 13, weight: '600' },
                                    padding: 12
                                }
                            },
                            tooltip: {
                                backgroundColor: '#18181b',
                                titleColor: '#ffffff',
                                bodyColor: '#e4e4e7',
                                borderColor: '#27272a',
                                borderWidth: 1,
                                padding: 12,
                                titleFont: { family: "'Outfit', sans-serif", size: 14, weight: '700' },
                                bodyFont: { family: "'Plus Jakarta Sans', sans-serif", size: 13 },
                                callbacks: {
                                    label: function(ctx) {
                                        const val = ctx.raw || 0;
                                        const pct = ((val / totalDeptCount) * 100).toFixed(1);
                                        return ` ${ctx.label}: ${val.toLocaleString('en-IN')} staff (${pct}%)`;
                                    }
                                }
                            }
                        }
                    }
                });
            }

            // Render Bar Chart (Department Headcount Comparison)
            const barCanvas = document.getElementById('deptBarChart');
            if (barCanvas && typeof Chart !== 'undefined') {
                if (window.dashboardCharts.bar) window.dashboardCharts.bar.destroy();
                window.dashboardCharts.bar = new Chart(barCanvas, {
                    type: 'bar',
                    data: {
                        labels: deptLabels,
                        datasets: [{
                            label: 'Headcount',
                            data: deptCounts,
                            backgroundColor: deptLabels.map((_, i) => SWISS_COLORS[i % SWISS_COLORS.length].bg),
                            borderRadius: 6,
                            maxBarThickness: 40
                        }]
                    },
                    options: {
                        responsive: true,
                        maintainAspectRatio: false,
                        plugins: {
                            legend: { display: false },
                            tooltip: {
                                backgroundColor: '#18181b',
                                titleColor: '#ffffff',
                                bodyColor: '#e4e4e7',
                                borderColor: '#27272a',
                                borderWidth: 1,
                                padding: 12,
                                titleFont: { family: "'Outfit', sans-serif", size: 14, weight: '700' },
                                bodyFont: { family: "'Plus Jakarta Sans', sans-serif", size: 13 },
                                callbacks: {
                                    label: function(ctx) {
                                        const val = ctx.raw || 0;
                                        const pct = ((val / totalDeptCount) * 100).toFixed(1);
                                        return ` Headcount: ${val.toLocaleString('en-IN')} (${pct}%)`;
                                    }
                                }
                            }
                        },
                        scales: {
                            x: {
                                grid: { display: false },
                                ticks: {
                                    color: '#94a3b8',
                                    font: { family: "'Plus Jakarta Sans', sans-serif", size: 12, weight: '600' }
                                }
                            },
                            y: {
                                grid: { color: 'rgba(255, 255, 255, 0.05)' },
                                ticks: {
                                    color: '#94a3b8',
                                    font: { family: "'Plus Jakarta Sans', sans-serif", size: 12, weight: '500' },
                                    callback: v => v >= 1000 ? (v / 1000) + 'k' : v
                                }
                            }
                        }
                    }
                });
            }

            // Render Budget Bar Chart (Estimated Monthly Payroll in ₹ Cr)
            const budgetCanvas = document.getElementById('deptBudgetChart');
            if (budgetCanvas && typeof Chart !== 'undefined') {
                if (window.dashboardCharts.budget) window.dashboardCharts.budget.destroy();
                const budgetsInCr = deptCounts.map(c => Number(((c * data.averageSalary) / 10000000).toFixed(2)));
                window.dashboardCharts.budget = new Chart(budgetCanvas, {
                    type: 'bar',
                    data: {
                        labels: deptLabels,
                        datasets: [{
                            label: 'Monthly Expense (₹ Cr)',
                            data: budgetsInCr,
                            backgroundColor: deptLabels.map((_, i) => SWISS_COLORS[i % SWISS_COLORS.length].bg + 'd9'),
                            borderColor: deptLabels.map((_, i) => SWISS_COLORS[i % SWISS_COLORS.length].bg),
                            borderWidth: 1,
                            borderRadius: 6,
                            maxBarThickness: 40
                        }]
                    },
                    options: {
                        responsive: true,
                        maintainAspectRatio: false,
                        plugins: {
                            legend: { display: false },
                            tooltip: {
                                backgroundColor: '#18181b',
                                titleColor: '#ffffff',
                                bodyColor: '#e4e4e7',
                                borderColor: '#27272a',
                                borderWidth: 1,
                                padding: 12,
                                titleFont: { family: "'Outfit', sans-serif", size: 14, weight: '700' },
                                bodyFont: { family: "'Plus Jakarta Sans', sans-serif", size: 13 },
                                callbacks: {
                                    label: ctx => ` Est. Budget: ₹${ctx.raw} Cr / month`
                                }
                            }
                        },
                        scales: {
                            x: {
                                grid: { display: false },
                                ticks: {
                                    color: '#94a3b8',
                                    font: { family: "'Plus Jakarta Sans', sans-serif", size: 12, weight: '600' }
                                }
                            },
                            y: {
                                grid: { color: 'rgba(255, 255, 255, 0.05)' },
                                ticks: {
                                    color: '#94a3b8',
                                    font: { family: "'Plus Jakarta Sans', sans-serif", size: 12, weight: '500' },
                                    callback: v => '₹' + v + ' Cr'
                                }
                            }
                        }
                    }
                });
            }

            // Render Salary Structure Composition Donut Chart
            const structCanvas = document.getElementById('salaryStructureChart');
            if (structCanvas && typeof Chart !== 'undefined') {
                if (window.dashboardCharts.structure) window.dashboardCharts.structure.destroy();
                window.dashboardCharts.structure = new Chart(structCanvas, {
                    type: 'doughnut',
                    data: {
                        labels: ['Basic Salary (55%)', 'HRA Allowance (20%)', 'Allowances & Perks (15%)', 'DA Allowance (10%)'],
                        datasets: [{
                            data: [55, 20, 15, 10],
                            backgroundColor: ['#2563eb', '#059669', '#0284c7', '#d97706'],
                            borderColor: 'transparent',
                            borderWidth: 2,
                            hoverOffset: 6
                        }]
                    },
                    options: {
                        responsive: true,
                        maintainAspectRatio: false,
                        cutout: '66%',
                        plugins: {
                            legend: {
                                position: 'right',
                                labels: {
                                    color: '#cbd5e1',
                                    boxWidth: 12,
                                    boxHeight: 12,
                                    font: { family: "'Plus Jakarta Sans', sans-serif", size: 13, weight: '600' },
                                    padding: 12
                                }
                            },
                            tooltip: {
                                backgroundColor: '#18181b',
                                titleColor: '#ffffff',
                                bodyColor: '#e4e4e7',
                                borderColor: '#27272a',
                                borderWidth: 1,
                                padding: 12,
                                titleFont: { family: "'Outfit', sans-serif", size: 14, weight: '700' },
                                bodyFont: { family: "'Plus Jakarta Sans', sans-serif", size: 13 },
                                callbacks: {
                                    label: ctx => ` ${ctx.label}`
                                }
                            }
                        }
                    }
                });
            }

            // Populate Department Staffing & Payroll Table
            const deptTbody = document.getElementById('dept-table-body');
            const deptSummaryBadge = document.getElementById('dept-summary-badge');
            if (deptSummaryBadge) deptSummaryBadge.textContent = `${deptLabels.length} Active Departments`;
            if (deptTbody) {
                deptTbody.innerHTML = '';
                deptLabels.forEach((dept, idx) => {
                    const count = deptData[dept];
                    const pct = ((count / totalDeptCount) * 100).toFixed(1);
                    const estBudget = count * data.averageSalary;
                    const color = SWISS_COLORS[idx % SWISS_COLORS.length].bg;
                    
                    const tr = document.createElement('tr');
                    tr.innerHTML = `
                        <td style="font-weight: 500;">
                            <span class="dept-dot" style="background: ${color};"></span>
                            ${dept}
                        </td>
                        <td style="font-variant-numeric: tabular-nums; font-weight: 600;">
                            ${count.toLocaleString('en-IN')}
                        </td>
                        <td>
                            <div style="display: flex; align-items: center; gap: 0.75rem;">
                                <span style="font-size: 0.8125rem; min-width: 42px; font-variant-numeric: tabular-nums; color: var(--text-muted);">${pct}%</span>
                                <div class="progress-track" style="flex: 1; max-width: 140px;">
                                    <div class="progress-fill" style="width: ${pct}%; background: ${color};"></div>
                                </div>
                            </div>
                        </td>
                        <td style="font-variant-numeric: tabular-nums; font-weight: 500;">
                            ${formatCurrency(estBudget)}
                        </td>
                        <td style="font-variant-numeric: tabular-nums; color: var(--text-muted);">
                            ${formatCurrency(data.averageSalary)}
                        </td>
                        <td style="text-align: right;">
                            <button class="btn" style="padding: 0.3rem 0.65rem; font-size: 0.75rem;" onclick="filterEmployeesByDepartment('${dept}')" title="Filter Directory by ${dept}">
                                <span class="material-symbols-outlined" style="font-size: 0.95rem;">filter_alt</span> View Staff
                            </button>
                        </td>
                    `;
                    deptTbody.appendChild(tr);
                });
            }

        } catch (error) {
            console.error("Failed to load dashboard analytics", error);
            showToast("Failed to load dashboard data from backend.", "error");
        }
    }

    // 3. Functional Buttons
    window.runPayrollCalculation = async () => {
        showToast("Processing batch payroll...", "info");
        try {
            const res = await fetch('/api/payroll/batch', {
                method: 'POST'
            });
            const data = await res.json();
            if(res.ok) {
                showToast(`Batch completed! Processed ${data.processedCount} records.`, "success");
                loadDashboardStats(); // Refresh stats
            } else {
                showToast("Error processing batch payroll", "error");
            }
        } catch (error) {
            showToast("Backend connection failed.", "error");
        }
    };

    window.adminAction = async (action) => {
        if(action === 'Factory Reset Data') {
            if(confirm("Are you sure you want to reset all payroll data? This cannot be undone.")) {
                showToast("Resetting data...", "info");
                try {
                    const res = await fetch('/api/payroll/reset', { method: 'POST' });
                    if(res.ok) {
                        showToast("Data reset successful.", "success");
                        loadDashboardStats();
                        if(currentPayslipsPage) loadPayslipsPage(currentPayslipsPage);
                        if(currentTaxesPage) loadTaxesPage(currentTaxesPage);
                    } else {
                        showToast("Failed to reset data.", "error");
                    }
                } catch (e) {
                    showToast("Backend connection failed.", "error");
                }
            }
        } else if (action === 'System Settings') {
            switchTab('settings', document.querySelector('.nav-item')); // Fallback to highlight nothing if needed
        } else if (action === 'Audit Logs') {
            switchTab('audit', document.querySelector('.nav-item'));
        } else {
            showToast(`Admin Action Triggered: ${action}`, "info");
        }
    };

    // Theme Switcher (Swiss Minimalism: default, light, emerald, royal)
    window.setTheme = (themeName) => {
        document.documentElement.className = '';
        if(themeName !== 'default') {
            document.documentElement.classList.add(`theme-${themeName}`);
            localStorage.setItem('pms_theme', themeName);
        } else {
            localStorage.removeItem('pms_theme');
        }
        showToast(`Theme changed to ${themeName}`, 'info');
    };

    // Modal Logic for Add Employee
    window.openAddEmployeeModal = () => {
        document.getElementById('addEmployeeModal').style.display = 'flex';
    };

    window.closeAddEmployeeModal = () => {
        document.getElementById('addEmployeeModal').style.display = 'none';
        document.getElementById('addEmployeeForm').reset();
    };

    window.submitEmployeeForm = async (e) => {
        e.preventDefault();
        const employee = {
            name: document.getElementById('empName').value.trim(),
            surname: document.getElementById('empSurname').value.trim(),
            age: parseInt(document.getElementById('empAge').value),
            department: document.getElementById('empDept').value,
            designation: document.getElementById('empDesig').value,
            baseSalary: parseFloat(document.getElementById('empSalary').value)
        };

        if(!/^[a-zA-Z\s]+$/.test(employee.name) || (employee.surname && !/^[a-zA-Z\s]+$/.test(employee.surname))) {
            showToast("Names cannot contain numbers or special characters", "error");
            return;
        }

        showToast("Saving employee...", "info");
        try {
            const res = await fetch('/api/employees', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(employee)
            });
            if(res.ok) {
                showToast("Employee added successfully!", "success");
                closeAddEmployeeModal();
                loadEmployeesPage(currentPage);
                loadDashboardStats();
            } else {
                showToast("Error adding employee.", "error");
            }
        } catch (error) {
            showToast("Backend connection failed.", "error");
        }
    };

    // Modal Logic for Individual Payslip
    window.openGeneratePayslipModal = async (empId, empName) => {
        document.getElementById('generatePayslipEmpId').value = empId;
        document.getElementById('generatePayslipEmpName').innerText = empName;
        const now = new Date();
        document.getElementById('payslipMonth').value = now.getMonth() + 1;
        document.getElementById('payslipYear').value = now.getFullYear();
        
        showToast("Fetching payroll preview...", "info");
        try {
            const res = await fetch(`/api/calculate/preview?empId=${empId}&month=${now.getMonth()+1}&year=${now.getFullYear()}&allowances=1000`, { method: 'POST' });
            if(res.ok) {
                const data = await res.json();
                document.getElementById('previewBasic').value = data.basicSalary;
                document.getElementById('previewHra').value = data.hra;
                document.getElementById('previewDa').value = data.da;
                document.getElementById('previewAllowances').value = data.allowances;
                document.getElementById('previewTax').value = data.taxDeduction;
                document.getElementById('previewNet').value = data.netSalary;
                document.getElementById('generatePayslipModal').style.display = 'flex';
            } else {
                showToast("Failed to generate preview", "error");
            }
        } catch (e) {
            showToast("Backend connection failed", "error");
        }
    };

    window.recalculatePayslipPreview = () => {
        const basic = parseFloat(document.getElementById('previewBasic').value) || 0;
        const hra = parseFloat(document.getElementById('previewHra').value) || 0;
        const da = parseFloat(document.getElementById('previewDa').value) || 0;
        const allowances = parseFloat(document.getElementById('previewAllowances').value) || 0;
        const tax = parseFloat(document.getElementById('previewTax').value) || 0;
        
        const gross = basic + hra + da + allowances;
        const net = gross - tax;
        document.getElementById('previewNet').value = net;
    };

    window.closeGeneratePayslipModal = () => {
        document.getElementById('generatePayslipModal').style.display = 'none';
    };

    window.confirmGeneratePayslip = async (e) => {
        e.preventDefault();
        
        const payload = {
            employeeId: parseInt(document.getElementById('generatePayslipEmpId').value),
            month: parseInt(document.getElementById('payslipMonth').value),
            year: parseInt(document.getElementById('payslipYear').value),
            basicSalary: parseFloat(document.getElementById('previewBasic').value),
            hra: parseFloat(document.getElementById('previewHra').value),
            da: parseFloat(document.getElementById('previewDa').value),
            allowances: parseFloat(document.getElementById('previewAllowances').value),
            grossSalary: parseFloat(document.getElementById('previewBasic').value) + parseFloat(document.getElementById('previewHra').value) + parseFloat(document.getElementById('previewDa').value) + parseFloat(document.getElementById('previewAllowances').value),
            taxDeduction: parseFloat(document.getElementById('previewTax').value),
            netSalary: parseFloat(document.getElementById('previewNet').value)
        };

        showToast("Saving custom payslip...", "info");
        try {
            const res = await fetch(`/api/payroll/saveCustom`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(payload)
            });
            const data = await res.json();
            if(res.ok) {
                showToast(`Payslip generated successfully!`, "success");
                closeGeneratePayslipModal();
                loadDashboardStats();
                if(currentPayslipsPage) loadPayslipsPage(currentPayslipsPage);
                if (data.payslipId) {
                    const autoNotepad = document.getElementById('autoOpenNotepad');
                    if (!autoNotepad || autoNotepad.checked) {
                        exportPayslip(data.payslipId); // Automatically open by Notepad
                    }
                    viewPayslip(data.payslipId);
                }
            } else {
                showToast("Error generating payslip.", "error");
            }
        } catch (error) {
            showToast("Backend connection failed.", "error");
        }
    };

    // SPA Tab Switching
    window.switchTab = (viewId, element) => {
        // Update active nav item if provided
        if(element) {
            document.querySelectorAll('.nav-item').forEach(nav => nav.classList.remove('active'));
            element.classList.add('active');
        }

        const headingMap = {
            dashboard: 'Dashboard Overview',
            employees: 'Employee Directory',
            payslips: 'Payslips Registry',
            taxes: 'Tax Deductions',
            users: 'Manage System Users',
            audit: 'Audit Logs',
            settings: 'System Settings'
        };
        const pageHeading = document.getElementById('page-heading');
        if (pageHeading && headingMap[viewId]) {
            pageHeading.textContent = headingMap[viewId];
        }

        // Update active view
        document.querySelectorAll('.view-section').forEach(view => {
            view.style.display = 'none';
            view.classList.remove('active-view');
        });
        const targetView = document.getElementById('view-' + viewId);
        if(targetView) {
            targetView.style.display = 'block';
            targetView.classList.add('active-view');
        }

        if(viewId === 'dashboard') {
            loadDashboardStats();
        } else if (viewId === 'employees') {
            loadEmployeesPage(1);
        } else if (viewId === 'payslips') {
            loadPayslipsPage(1);
        } else if (viewId === 'taxes') {
            loadTaxesPage(1);
        } else if (viewId === 'users') {
            window.loadUsers();
        }
    };

    // Employees Pagination
    let currentPage = 1;
    const limit = 50;

    window.handleEmployeeSearch = (e) => {
        if(e.key === 'Enter') {
            loadEmployeesPage(1, e.target.value.trim());
        }
    };

    window.loadEmployeesPage = async (page, searchQuery = '') => {
        currentPage = page;
        const info = document.getElementById('pagination-info');
        const tbody = document.getElementById('employees-table-body');
        const btnPrev = document.getElementById('btn-prev-page');
        const btnNext = document.getElementById('btn-next-page');

        if(info) info.innerText = `Loading page ${page}...`;
        if(tbody) tbody.innerHTML = `<tr><td colspan="9" style="padding: 1rem; text-align: center;">Loading...</td></tr>`;
        
        if(btnPrev) {
            btnPrev.style.display = page <= 1 ? 'none' : 'inline-block';
            btnPrev.disabled = page <= 1;
        }
        if(btnNext) btnNext.disabled = true;

        try {
            const url = searchQuery ? `/api/employees/search?query=${encodeURIComponent(searchQuery)}` : `/api/employees?page=${page}&limit=${limit}`;
            const res = await fetch(url);
            const result = await res.json();
            
            if(tbody && info) {
                tbody.innerHTML = '';
                result.data.forEach(emp => {
                    const tr = document.createElement('tr');
                    const dateObj = new Date(emp.dateJoined);
                    const formattedDate = !isNaN(dateObj) ? dateObj.toISOString().split('T')[0] : emp.dateJoined;
                    tr.innerHTML = `
                        <td>EMP-${emp.id}</td>
                        <td style="font-weight: 500;">${emp.name}</td>
                        <td>${emp.surname || ''}</td>
                        <td>${emp.age}</td>
                        <td>${emp.department}</td>
                        <td>${emp.designation}</td>
                        <td style="font-variant-numeric: tabular-nums;">₹${emp.baseSalary.toLocaleString('en-IN')}</td>
                        <td>${formattedDate}</td>
                        <td style="text-align: right;">
                            <button class="btn btn-primary" style="padding: 0.35rem 0.75rem; font-size: 0.8125rem; margin-right: 0.5rem;" onclick="openGeneratePayslipModal(${emp.id}, '${emp.name.replace(/'/g, "\\'")} ${emp.surname ? emp.surname.replace(/'/g, "\\'") : ''}')" title="Generate Payslip">Generate</button>
                            <button class="btn btn-danger" style="padding: 0.35rem 0.5rem;" onclick="deleteEmployee(${emp.id}, '${emp.name.replace(/'/g, "\\'")}')" title="Delete Employee">
                                <span class="material-symbols-outlined" style="font-size: 1.1rem;">delete</span>
                            </button>
                        </td>
                    `;
                    tbody.appendChild(tr);
                });

                const totalPages = Math.ceil(result.total / limit);
                info.innerText = `Showing page ${page} of ${totalPages} (${result.total} total employees)`;
                
                if(btnPrev) {
                    btnPrev.style.display = page <= 1 ? 'none' : 'inline-block';
                    btnPrev.disabled = page <= 1;
                }
                if(btnNext) btnNext.disabled = page >= totalPages;
            }
        } catch (error) {
            console.error("Failed to load employees", error);
            showToast("Failed to load employees.", "error");
        }
    };

    window.prevPage = () => {
        if(currentPage > 1) loadEmployeesPage(currentPage - 1);
    };

    window.nextPage = () => {
        loadEmployeesPage(currentPage + 1);
    };

    window.deleteEmployee = async (id, name) => {
        if(!confirm(`Are you sure you want to delete employee '${name}'?`)) return;
        try {
            const response = await fetch(`/api/employees/${id}`, { method: 'DELETE' });
            if (response.ok) {
                showToast("Employee deleted successfully", "success");
                loadEmployeesPage(currentPage);
                loadDashboardStats();
            } else {
                showToast("Failed to delete employee", "error");
            }
        } catch (error) {
            showToast("Network error", "error");
        }
    };

    // Payslips Pagination
    let currentPayslipsPage = 1;

    window.loadPayslipsPage = async (page) => {
        currentPayslipsPage = page;
        const info = document.getElementById('payslips-pagination-info');
        const tbody = document.getElementById('payslips-table-body');
        const btnPrev = document.getElementById('btn-prev-payslips');
        const btnNext = document.getElementById('btn-next-payslips');

        if(info) info.innerText = `Loading page ${page}...`;
        if(tbody) tbody.innerHTML = `<tr><td colspan="5" style="padding: 1rem; text-align: center;">Loading...</td></tr>`;
        
        if(btnPrev) {
            btnPrev.style.display = page <= 1 ? 'none' : 'inline-block';
            btnPrev.disabled = page <= 1;
        }
        if(btnNext) btnNext.disabled = true;

        try {
            const res = await fetch(`/api/payslips?page=${page}&limit=${limit}`);
            const result = await res.json();
            
            if(tbody && info) {
                tbody.innerHTML = '';
                if(result.data.length === 0) {
                    tbody.innerHTML = `<tr><td colspan="4" style="padding: 1rem; text-align: center;">No payslips generated for this period.</td></tr>`;
                    info.innerText = "No payslips found.";
                    return;
                }
                result.data.forEach(p => {
                    const tr = document.createElement('tr');
                    const dateObj = new Date(p.generationDate);
                    const formattedDate = !isNaN(dateObj) ? dateObj.toISOString().split('T')[0] : p.generationDate;
                    tr.innerHTML = `
                        <td>PAY-${p.id}</td>
                        <td>EMP-${p.employeeId}<br><span style="font-size:0.75rem; color:var(--text-muted);">${p.employeeName}</span></td>
                        <td>SAL-${p.salaryId}</td>
                        <td>${formattedDate}</td>
                        <td><span class="badge badge-primary">${p.status}</span></td>
                        <td style="text-align: right;">
                            <button class="btn" style="padding: 0.35rem 0.5rem; margin-right: 0.25rem;" onclick="viewPayslip(${p.id})" title="View HTML">
                                <span class="material-symbols-outlined" style="font-size: 1.1rem;">visibility</span>
                            </button>
                            <button class="btn" style="padding: 0.35rem 0.5rem;" onclick="exportPayslip(${p.id})" title="Download Notepad">
                                <span class="material-symbols-outlined" style="font-size: 1.1rem;">download</span>
                            </button>
                        </td>
                    `;
                    tbody.appendChild(tr);
                });

                const totalPages = Math.ceil(result.total / limit);
                info.innerText = `Showing page ${page} of ${totalPages} (${result.total} total payslips)`;
                
                if(btnPrev) {
                    btnPrev.style.display = page <= 1 ? 'none' : 'inline-block';
                    btnPrev.disabled = page <= 1;
                }
                if(btnNext) btnNext.disabled = page >= totalPages;
            }
        } catch (error) {
            console.error("Failed to load payslips", error);
        }
    };

    window.prevPayslipsPage = () => {
        if(currentPayslipsPage > 1) loadPayslipsPage(currentPayslipsPage - 1);
    };

    window.nextPayslipsPage = () => {
        loadPayslipsPage(currentPayslipsPage + 1);
    };

    // Taxes Pagination
    let currentTaxesPage = 1;

    window.loadTaxesPage = async (page) => {
        currentTaxesPage = page;
        const info = document.getElementById('taxes-pagination-info');
        const tbody = document.getElementById('taxes-table-body');
        const btnPrev = document.getElementById('btn-prev-taxes');
        const btnNext = document.getElementById('btn-next-taxes');

        if(info) info.innerText = `Loading page ${page}...`;
        if(tbody) tbody.innerHTML = `<tr><td colspan="5" style="padding: 1rem; text-align: center;">Loading...</td></tr>`;
        
        if(btnPrev) {
            btnPrev.style.display = page <= 1 ? 'none' : 'inline-block';
            btnPrev.disabled = page <= 1;
        }
        if(btnNext) btnNext.disabled = true;

        try {
            const res = await fetch(`/api/taxes?page=${page}&limit=${limit}`);
            const result = await res.json();
            
            if(tbody && info) {
                tbody.innerHTML = '';
                if(result.data.length === 0) {
                    tbody.innerHTML = `<tr><td colspan="5" style="padding: 1rem; text-align: center;">Tax records will appear here after payroll processing.</td></tr>`;
                    info.innerText = "No tax records found.";
                    return;
                }
                result.data.forEach(s => {
                    const tr = document.createElement('tr');
                    tr.innerHTML = `
                        <td>SAL-${s.id}</td>
                        <td>EMP-${s.employeeId}<br><span style="font-size:0.75rem; color:var(--text-muted);">${s.employeeName}</span></td>
                        <td style="font-variant-numeric: tabular-nums;">₹${s.grossSalary.toLocaleString('en-IN')}</td>
                        <td style="font-variant-numeric: tabular-nums; color: var(--accent-secondary);">₹${s.taxDeduction.toLocaleString('en-IN')}</td>
                        <td style="font-variant-numeric: tabular-nums; font-weight: 600;">₹${s.netSalary.toLocaleString('en-IN')}</td>
                    `;
                    tbody.appendChild(tr);
                });

                const totalPages = Math.ceil(result.total / limit);
                info.innerText = `Showing page ${page} of ${totalPages} (${result.total} total tax records)`;
                
                if(btnPrev) {
                    btnPrev.style.display = page <= 1 ? 'none' : 'inline-block';
                    btnPrev.disabled = page <= 1;
                }
                if(btnNext) btnNext.disabled = page >= totalPages;
            }
        } catch (error) {
            console.error("Failed to load taxes", error);
        }
    };

    window.prevTaxesPage = () => {
        if(currentTaxesPage > 1) loadTaxesPage(currentTaxesPage - 1);
    };

    window.nextTaxesPage = () => {
        loadTaxesPage(currentTaxesPage + 1);
    };

    window.exportPayslip = async (id) => {
        showToast("Exporting to Notepad...", "info");
        try {
            const res = await fetch(`/api/payslips/export/${id}`);
            if(res.ok) {
                showToast("Payslip opened in Notepad!", "success");
            } else {
                showToast("Failed to export payslip.", "error");
            }
        } catch (error) {
            showToast("Backend connection failed.", "error");
        }
    };

    // 13. View Individual Payslip with In-App Preview Modal & Direct Print
    let currentViewingPayslipId = null;

    window.viewPayslip = async (id) => {
        currentViewingPayslipId = id;
        showToast("Loading payslip preview...", "info");
        try {
            const res = await fetch(`/api/payslips/data/${id}`);
            if(res.ok) {
                const data = await res.json();
                const modal = document.getElementById('payslipViewModal');
                if (modal) {
                    document.getElementById('modalPayslipStatus').textContent = data.status || 'Generated';
                    document.getElementById('modalPayslipTitle').textContent = `Payslip #PAY-${data.id}`;
                    document.getElementById('modalPayslipDate').textContent = `Generated: ${data.generationDate}`;
                    document.getElementById('modalEmpName').textContent = (data.employee && (data.employee.fullName || data.employee.name)) || '--';
                    document.getElementById('modalEmpId').textContent = data.employee ? `EMP-${data.employee.id}` : '--';
                    document.getElementById('modalEmpDept').textContent = data.employee ? `${data.employee.department} • ${data.employee.designation}` : '--';
                    document.getElementById('modalPayPeriod').textContent = data.salary ? `${data.salary.month} / ${data.salary.year}` : '--';

                    if (data.salary) {
                        document.getElementById('modalBasic').textContent = formatCurrency(data.salary.basePay);
                        document.getElementById('modalHra').textContent = formatCurrency(data.salary.hra || (data.salary.basePay * 0.2));
                        document.getElementById('modalDa').textContent = formatCurrency(data.salary.da || (data.salary.basePay * 0.1));
                        document.getElementById('modalAllowances').textContent = formatCurrency(data.salary.otherAllowances || 0);
                        document.getElementById('modalGross').textContent = formatCurrency(data.salary.grossSalary);

                        document.getElementById('modalTax').textContent = '-' + formatCurrency(data.salary.taxDeduction);
                        document.getElementById('modalOtherDeduct').textContent = '-' + formatCurrency(data.salary.otherDeductions || 0);
                        document.getElementById('modalTotalDeduct').textContent = '-' + formatCurrency((data.salary.taxDeduction || 0) + (data.salary.otherDeductions || 0));

                        document.getElementById('modalNetPay').textContent = formatCurrency(data.salary.netSalary);
                    }
                    modal.style.display = 'flex';
                    showToast("Payslip preview ready!", "success");
                    return;
                }
            }
            // Fallback: direct window open of HTML endpoint
            window.open(`/api/payslips/html/${id}`, '_blank');
        } catch (error) {
            console.error("Failed to view payslip", error);
            window.open(`/api/payslips/html/${id}`, '_blank');
        }
    };

    window.closePayslipViewModal = () => {
        const modal = document.getElementById('payslipViewModal');
        if(modal) modal.style.display = 'none';
    };

    window.printCurrentPayslip = () => {
        if(currentViewingPayslipId) {
            window.open(`/api/payslips/html/${currentViewingPayslipId}`, '_blank');
        }
    };

    window.openCurrentPayslipNewTab = () => {
        if(currentViewingPayslipId) {
            window.open(`/api/payslips/html/${currentViewingPayslipId}`, '_blank');
        }
    };

    window.openCurrentPayslipInNotepad = () => {
        if(currentViewingPayslipId) {
            exportPayslip(currentViewingPayslipId);
        }
    };

    window.exportAllPayslips = async () => {
        showToast("Exporting all payslips to Notepad...", "info");
        try {
            const res = await fetch(`/api/payslips/export-all`);
            if(res.ok) {
                showToast("All payslips opened in Notepad!", "success");
            } else {
                showToast("Failed to export all payslips.", "error");
            }
        } catch (error) {
            showToast("Backend connection failed.", "error");
        }
    };

    // Initial setup - don't load data yet, wait for login
    // loadDashboardStats();
});
