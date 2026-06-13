/**
 * KTBMS IAM - Controllers
 * Business logic for different UI views.
 */

// --- Auth Controller (UC-AUTH-01/02) ---
const AuthCtrl = {
    async login() {
        const emailOrPhone = document.getElementById('login-email').value;
        const password = document.getElementById('login-password').value;
        
        if (!emailOrPhone || !password) return App.toast('Vui lòng nhập đầy đủ thông tin', 'error');

        try {
            const res = await App.api('POST', '/auth/login', {
                emailOrPhone,
                password,
                deviceInfo: navigator.userAgent
            }, false);

            App.setSession(res.data);
            App.toast('Đăng nhập thành công!', 'success');
            App.navigate('dashboard');
        } catch (e) {
            // App.api already toasts the error
        }
    },

    async register() {
        const payload = {
            displayName: document.getElementById('reg-name').value,
            email: document.getElementById('reg-email').value || null,
            phone: document.getElementById('reg-phone').value || null,
            password: document.getElementById('reg-password').value,
            requestedRole: document.getElementById('reg-role').value,
            invitationToken: document.getElementById('reg-invitation').value || null
        };

        if (!payload.displayName || !payload.password) {
            return App.toast('Tên và mật khẩu không được để trống', 'error');
        }

        try {
            const res = await App.api('POST', '/auth/register', payload, false);
            App.setSession(res.data);
            App.toast('Đăng ký tài khoản thành công!', 'success');
            App.navigate('dashboard');
        } catch (e) {}
    },

    async logout() {
        if (!App.state.user?.id) return App.clearSession();
        
        try {
            // To properly logout we need sessionId, but our API spec for logout
            // requires `POST /api/v1/auth/logout/{sessionId}`. 
            // In a real app we'd get sessionId from token or login response.
            // For now, we just clear local state to logout from the frontend.
            App.clearSession();
            App.toast('Đã đăng xuất', 'info');
        } catch (e) {
            App.clearSession();
        }
    }
};

// --- Profile Controller (UC-AUTH-05/06) ---
const ProfileCtrl = {
    async loadProfile() {
        try {
            const res = await App.api('GET', '/me/profile');
            const data = res.data;
            
            // Populate Form
            document.getElementById('prof-name').value = data.displayName || '';
            document.getElementById('prof-email').value = data.email || '';
            document.getElementById('prof-phone').value = data.phone || '';
            
            // Populate Header
            document.getElementById('header-name').textContent = data.displayName || 'User';
            document.getElementById('header-role').textContent = App.state.user?.roles?.join(', ') || 'ROLE';
            document.getElementById('header-avatar').textContent = (data.displayName || 'U').charAt(0).toUpperCase();

            // Status Badge
            const statusEl = document.getElementById('prof-status');
            const indicator = document.querySelector('.status-indicator');
            
            statusEl.textContent = data.status || 'ACTIVE';
            
            if (data.status !== 'ACTIVE') {
                indicator.classList.remove('active');
                indicator.style.background = 'var(--danger)';
            } else {
                indicator.classList.add('active');
            }

        } catch (e) {}
    },

    async updateProfile() {
        const payload = {};
        const name = document.getElementById('prof-name').value;
        const email = document.getElementById('prof-email').value;
        const phone = document.getElementById('prof-phone').value;

        if (name) payload.displayName = name;
        if (email && !email.includes('***')) payload.email = email;
        if (phone && !phone.includes('***')) payload.phone = phone;

        try {
            await App.api('PATCH', '/me/profile', payload);
            App.toast('Cập nhật hồ sơ thành công', 'success');
            this.loadProfile();
        } catch (e) {}
    }
};

// --- Admin Controller (UC-AUTH-03/04 & UC-AUTH-07) ---
const AdminCtrl = {
    async lockAccount() {
        const targetId = document.getElementById('adm-target').value;
        const reason = document.getElementById('adm-reason').value;
        
        if (!targetId || !reason) return App.toast('Nhập đủ UUID và lý do', 'error');

        try {
            await App.api('POST', `/admin/accounts/${targetId}/lock`, { reason });
            App.toast('Tài khoản đã bị khóa', 'success');
        } catch (e) {}
    },

    async unlockAccount() {
        const targetId = document.getElementById('adm-target').value;
        const reason = document.getElementById('adm-reason').value;
        
        if (!targetId || !reason) return App.toast('Nhập đủ UUID và lý do', 'error');

        try {
            await App.api('POST', `/admin/accounts/${targetId}/unlock`, { reason });
            App.toast('Đã mở khóa tài khoản', 'success');
        } catch (e) {}
    },

    async approveAnonymization() {
        const reqId = document.getElementById('adm-req-id').value;
        if (!reqId) return App.toast('Nhập Request ID', 'error');

        try {
            await App.api('POST', `/privacy/anonymization-requests/${reqId}/approve`);
            App.toast('Đã duyệt yêu cầu ẩn danh', 'success');
        } catch (e) {}
    },

    async processAnonymization() {
        const reqId = document.getElementById('adm-req-id').value;
        if (!reqId) return App.toast('Nhập Request ID', 'error');

        if (!confirm('HÀNH ĐỘNG NGUY HIỂM: Bạn có chắc chắn muốn xóa vĩnh viễn PII của tài khoản này? KHÔNG THỂ HOÀN TÁC.')) return;

        try {
            await App.api('POST', `/privacy/anonymization-requests/${reqId}/process`);
            App.toast('Xóa dữ liệu (Anonymization) thành công', 'success');
        } catch (e) {}
    }
};

// --- Privacy Controller (UC-AUTH-07) ---
const PrivacyCtrl = {
    async requestAnonymization() {
        const reason = document.getElementById('anon-reason').value;
        const scope = document.getElementById('anon-scope').value;
        
        if (!reason) return App.toast('Vui lòng nhập lý do', 'error');

        try {
            const res = await App.api('POST', '/privacy/anonymization-requests', {
                targetUserId: App.state.user.id,
                scope,
                reason
            });
            
            App.toast(`Yêu cầu đã gửi (ID: ${res.data.requestId}). Trạng thái: ${res.data.status}`, 'success');
            document.getElementById('anon-reason').value = '';
        } catch (e) {}
    }
};
