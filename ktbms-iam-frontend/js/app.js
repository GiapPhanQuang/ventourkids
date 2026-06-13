const API_BASE = 'http://localhost:8080/api/v1';

class App {
    constructor() {
        this.mainContent = document.getElementById('mainContent');
        this.navMenu = document.getElementById('navMenu');
        this.toastContainer = document.getElementById('toastContainer');
        this.state = {
            token: localStorage.getItem('accessToken'),
            user: null
        };
        
        this.init();
    }

    init() {
        document.addEventListener('click', (e) => {
            if (e.target.matches('[data-link]')) {
                e.preventDefault();
                this.navigate(e.target.getAttribute('data-link'));
            }
        });

        if (this.state.token) {
            this.fetchProfile().then(success => {
                if (success) {
                    this.navigate('dashboard');
                } else {
                    this.logout();
                }
            });
        } else {
            this.navigate('login');
        }
    }

    updateNav() {
        if (this.state.token) {
            this.navMenu.innerHTML = `
                <a href="#" data-link="dashboard">Dashboard</a>
                <a href="#" class="logout-btn" onclick="app.logout(event)">Sign Out</a>
            `;
        } else {
            this.navMenu.innerHTML = `
                <a href="#" data-link="login">Sign In</a>
                <a href="#" data-link="register" style="color: var(--accent-primary)">Create Account</a>
            `;
        }
    }

    navigate(view) {
        this.mainContent.innerHTML = '';
        const template = document.getElementById(`tmpl-${view}`);
        if (!template) return;
        
        const clone = template.content.cloneNode(true);
        this.mainContent.appendChild(clone);
        this.updateNav();

        // Initialize view specific logic
        if (view === 'login') {
            document.getElementById('loginForm').addEventListener('submit', this.handleLogin.bind(this));
        } else if (view === 'register') {
            document.getElementById('registerForm').addEventListener('submit', this.handleRegister.bind(this));
        } else if (view === 'dashboard') {
            this.renderProfile();
        }
    }

    showToast(message, type = 'success') {
        const toast = document.createElement('div');
        toast.className = `toast ${type}`;
        toast.innerHTML = `
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                ${type === 'success' 
                    ? '<path stroke-linecap="round" stroke-linejoin="round" d="M5 13l4 4L19 7" />' 
                    : '<circle cx="12" cy="12" r="10"/><line x1="12" y1="8" x2="12" y2="12"/><line x1="12" y1="16" x2="12.01" y2="16"/>'}
            </svg>
            <span>${message}</span>
        `;
        
        this.toastContainer.appendChild(toast);
        
        setTimeout(() => {
            toast.classList.add('fadeOut');
            setTimeout(() => toast.remove(), 300);
        }, 4000);
    }

    async handleLogin(e) {
        e.preventDefault();
        const form = e.target;
        const emailOrPhone = form.emailOrPhone.value;
        const password = form.password.value;
        const btn = form.querySelector('button');

        try {
            btn.textContent = 'Signing in...';
            btn.disabled = true;

            const isEmail = emailOrPhone.includes('@');
            const payload = {
                email: isEmail ? emailOrPhone : null,
                phone: isEmail ? null : emailOrPhone,
                password: password
            };

            const res = await fetch(`${API_BASE}/auth/login`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(payload)
            });

            const data = await res.json();

            if (res.ok) {
                this.state.token = data.accessToken;
                localStorage.setItem('accessToken', data.accessToken);
                this.showToast('Successfully signed in');
                await this.fetchProfile();
                this.navigate('dashboard');
            } else {
                throw new Error(data.message || 'Login failed');
            }
        } catch (err) {
            this.showToast(err.message, 'error');
        } finally {
            btn.textContent = 'Sign In';
            btn.disabled = false;
        }
    }

    async handleRegister(e) {
        e.preventDefault();
        const form = e.target;
        const btn = form.querySelector('button');

        try {
            btn.textContent = 'Creating Account...';
            btn.disabled = true;

            const payload = {
                email: form.email.value,
                password: form.password.value,
                displayName: form.displayName.value,
                requestedRole: form.requestedRole.value
            };

            const res = await fetch(`${API_BASE}/auth/register`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(payload)
            });

            const data = await res.json();

            if (res.ok) {
                this.state.token = data.accessToken;
                localStorage.setItem('accessToken', data.accessToken);
                this.showToast('Account created successfully');
                await this.fetchProfile();
                this.navigate('dashboard');
            } else {
                throw new Error(data.message || 'Registration failed');
            }
        } catch (err) {
            this.showToast(err.message, 'error');
        } finally {
            btn.textContent = 'Sign Up';
            btn.disabled = false;
        }
    }

    async fetchProfile() {
        try {
            const res = await fetch(`${API_BASE}/me/profile`, {
                headers: { 'Authorization': `Bearer ${this.state.token}` }
            });
            if (res.ok) {
                this.state.user = await res.json();
                return true;
            }
            return false;
        } catch (e) {
            return false;
        }
    }

    renderProfile() {
        if (!this.state.user) return;
        const u = this.state.user;
        document.getElementById('dispName').textContent = u.displayName;
        document.getElementById('dispEmail').textContent = u.emailMasked || '-';
        document.getElementById('dispPhone').textContent = u.phoneMasked || '-';
        document.getElementById('dispRoles').textContent = u.roles.join(', ');
        
        const statusEl = document.getElementById('dispStatus');
        statusEl.textContent = u.status;
        if (u.status !== 'ACTIVE') {
            statusEl.className = 'badge';
            statusEl.style.background = 'rgba(239, 68, 68, 0.1)';
            statusEl.style.color = 'var(--danger)';
            statusEl.style.borderColor = 'rgba(239, 68, 68, 0.2)';
        }
    }

    updateProfilePrompt() {
        this.showToast('Profile update feature coming soon!', 'success');
    }

    async requestAnonymization() {
        if (!confirm('Are you sure you want to request account anonymization? This process will remove your PII.')) {
            return;
        }

        try {
            const res = await fetch(`${API_BASE}/auth/anonymize/request`, {
                method: 'POST',
                headers: { 'Authorization': `Bearer ${this.state.token}` }
            });
            if (res.ok) {
                this.showToast('Anonymization requested successfully.');
            } else {
                const text = await res.text();
                this.showToast(text || 'Failed to request anonymization', 'error');
            }
        } catch (e) {
            this.showToast(e.message, 'error');
        }
    }

    logout(e) {
        if (e) e.preventDefault();
        this.state.token = null;
        this.state.user = null;
        localStorage.removeItem('accessToken');
        this.navigate('login');
        this.showToast('Signed out');
    }
}

// Initialize App
const app = new App();
