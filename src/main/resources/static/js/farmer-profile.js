(function () {
    'use strict';

    var ui = window.BuyerUi;
    var api = window.Yxnp;
    var profileForm = document.getElementById('profile-form');
    var realNameInput = document.getElementById('profile-real-name');
    var phoneInput = document.getElementById('profile-phone');
    var emailInput = document.getElementById('profile-email');
    var profileButton = document.getElementById('profile-submit');
    var passwordForm = document.getElementById('password-form');
    var passwordMessage = document.getElementById('password-message');
    var oldPasswordInput = document.getElementById('password-old');
    var newPasswordInput = document.getElementById('password-new');
    var confirmPasswordInput = document.getElementById('password-confirm');
    var passwordButton = document.getElementById('password-submit');

    function setText(id, value) {
        document.getElementById(id).textContent = ui.displayText(value);
    }

    function renderProfile(profile) {
        if (!profile) {
            return;
        }
        setText('profile-user-id', profile.userId);
        setText('profile-username', profile.username);
        setText('profile-role', profile.roleName || api.displayRoleName(profile.role));
        setText('profile-status', Number(profile.status) === 1 ? '正常' : '已禁用');
        realNameInput.value = profile.realName || '';
        phoneInput.value = profile.phone || '';
        emailInput.value = profile.email || '';
        api.updateAuthArea(profile);
    }

    async function loadProfile() {
        try {
            var body = await ui.requestJson('/api/auth/me');
            renderProfile(body.data);
        } catch (error) {
            ui.showError(error, '个人资料加载失败，请稍后重试。');
        }
    }

    profileForm.addEventListener('submit', async function (event) {
        event.preventDefault();
        ui.clearMessage();
        if (profileButton.disabled) {
            return;
        }
        var realName = realNameInput.value.trim();
        if (!realName) {
            ui.showMessage('真实姓名不能为空。', 'error');
            return;
        }
        var phone = phoneInput.value.trim();
        if (!api.isValidMobilePhone(phone)) {
            ui.showMessage('手机号格式不正确，请输入 11 位中国大陆手机号。', 'error');
            phoneInput.focus();
            return;
        }
        ui.setButtonBusy(profileButton, true, '保存中…');
        try {
            var body = await ui.requestJson('/api/auth/profile', {
                method: 'PUT',
                body: {
                    realName: realName,
                    phone: phone || null,
                    email: emailInput.value.trim() || null
                }
            });
            renderProfile(body.data);
            ui.showMessage('个人资料保存成功。', 'success');
        } catch (error) {
            ui.showError(error, '个人资料保存失败，请稍后重试。');
        } finally {
            ui.setButtonBusy(profileButton, false);
        }
    });

    passwordForm.addEventListener('submit', async function (event) {
        event.preventDefault();
        api.clearMessage(passwordMessage);
        if (passwordButton.disabled) {
            return;
        }
        var oldPassword = oldPasswordInput.value;
        var newPassword = newPasswordInput.value;
        var confirmPassword = confirmPasswordInput.value;
        if (!oldPassword) {
            api.showMessage(passwordMessage, '请输入当前密码。', 'error');
            return;
        }
        if (newPassword.length < 8 || newPassword.length > 50) {
            api.showMessage(passwordMessage, '新密码长度必须在 8 到 50 位之间。', 'error');
            return;
        }
        if (newPassword !== confirmPassword) {
            api.showMessage(passwordMessage, '两次输入的新密码不一致。', 'error');
            return;
        }
        ui.setButtonBusy(passwordButton, true, '修改中…');
        try {
            await ui.requestJson('/api/auth/password', {
                method: 'PUT',
                body: {oldPassword: oldPassword, newPassword: newPassword}
            });
            api.clearAuthState();
            api.showMessage(passwordMessage, '密码修改成功，当前登录已失效，正在返回登录页…', 'success');
            window.setTimeout(function () {
                window.location.assign('/login');
            }, 1200);
        } catch (error) {
            api.showMessage(passwordMessage, error && error.message
                ? error.message : '密码修改失败，请稍后重试。', 'error');
            ui.setButtonBusy(passwordButton, false);
        }
    });

    loadProfile();
}());
