// theme.js - Swiss Style & Minimalism Tailwind Configuration
tailwind.config = {
    darkMode: "class",
    theme: {
        extend: {
            colors: {
                primary: "#2563eb", // Swiss Cobalt Blue
                "primary-container": "#1d4ed8",
                secondary: "#dc2626", // Swiss Red Accent
                background: "#f8fafc", // Clean Slate 50
                surface: "#ffffff",
                "surface-variant": "#f1f5f9",
                "on-surface": "#09090b", // High-contrast Zinc 950
                "on-surface-variant": "#64748b",
                "on-primary": "#ffffff",
                "surface-container-lowest": "rgba(255, 255, 255, 0.95)",
                "surface-container-low": "#f8fafc",
                "surface-container-high": "#f1f5f9",
                "outline-variant": "#e2e8f0"
            },
            fontFamily: {
                sans: ['Inter', -apple-system, 'BlinkMacSystemFont', 'sans-serif'],
                display: ['Inter', -apple-system, 'BlinkMacSystemFont', 'sans-serif']
            },
            borderRadius: {
                DEFAULT: "4px",
                sm: "2px",
                md: "4px",
                lg: "6px",
                xl: "8px"
            }
        }
    }
};

// Application logic for Admin Controls & Modals
document.addEventListener('DOMContentLoaded', () => {
    // Inject Toast Container
    const toastContainer = document.createElement('div');
    toastContainer.id = 'toast-container';
    toastContainer.className = 'fixed top-4 right-4 z-[100] flex flex-col gap-2';
    document.body.appendChild(toastContainer);

    window.showToast = (message, type = 'info') => {
        const toast = document.createElement('div');
        const bgColor = type === 'success' ? 'bg-emerald-600' : (type === 'error' ? 'bg-rose-600' : 'bg-blue-600');
        toast.className = `${bgColor} text-white px-5 py-2.5 rounded shadow font-medium transform transition-all duration-200 translate-x-full opacity-0 flex items-center gap-2 text-sm`;
        
        const icon = type === 'success' ? 'check_circle' : (type === 'error' ? 'error' : 'info');
        toast.innerHTML = `<span class="material-symbols-outlined text-base">${icon}</span> ${message}`;
        
        document.getElementById('toast-container').appendChild(toast);
        
        // Animate in
        requestAnimationFrame(() => {
            toast.classList.remove('translate-x-full', 'opacity-0');
        });

        // Animate out and remove after 3s
        setTimeout(() => {
            toast.classList.add('translate-x-full', 'opacity-0');
            setTimeout(() => toast.remove(), 200);
        }, 3000);
    };

    // Make all buttons functional
    document.querySelectorAll('button').forEach(btn => {
        btn.addEventListener('click', (e) => {
            const text = btn.innerText.trim().toLowerCase();
            if (text.includes('new calculation') || text.includes('calculate')) {
                showToast('Initializing new payroll calculation cycle...', 'success');
            } else if (text.includes('payslip') || text.includes('export')) {
                showToast('Generating and exporting payslips...', 'info');
            } else if (text.includes('view all')) {
                showToast('Loading full activity history...', 'info');
            } else if (text.includes('admin') || text.includes('manage')) {
                showToast('Opening Admin Console...', 'success');
            } else {
                const btnAction = btn.innerText.trim() || 'Action';
                if(btnAction.length > 0 && !btnAction.includes('add') && !btnAction.includes('more_vert')) {
                   showToast(`Triggered: ${btnAction}`, 'info');
                } else {
                   showToast(`Action triggered successfully.`, 'success');
                }
            }
        });
    });
});
