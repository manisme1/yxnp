(function () {
    'use strict';

    var codeForm = document.getElementById('password-reset-code-form');
    var resetForm = document.getElementById('password-reset-form');
    if (!codeForm || !resetForm) {
        return;
    }

    var message = document.getElementById('password-reset-message');
    var usernameInput = document.getElementById('password-reset-username');
    var phoneInput = document.getElementById('password-reset-phone');
    var codeSubmit = document.getElementById('password-reset-code-submit');
    var codePanel = document.getElementById('password-reset-code-panel');
    var codeDisplay = document.getElementById('password-reset-code');
    var codeInput = document.getElementById('password-reset-verification-code');
    var newPasswordInput = document.getElementById('password-reset-new-password');
    var confirmPasswordInput = document.getElementById('password-reset-confirm-password');
    var resetSubmit = document.getElementById('password-reset-submit');
    var requestingCode = false;
    var resetting = false;
    var resetUsername = '';
    var resetPhone = '';

    function setRequesting(value) {
        requestingCode = value;
        codeSubmit.disabled = value;
        codeSubmit.textContent = value ? '正在生成…' : '获取演示验证码';
    }

    function setResetting(value) {
        resetting = value;
        resetSubmit.disabled = value;
        resetSubmit.textContent = value ? '正在重置…' : '重置密码';
    }

    function errorMessage(error, fallback) {
        return error && error.message ? error.message : fallback;
    }

    codeForm.addEventListener('submit', async function (event) {
        event.preventDefault();
        if (requestingCode) {
            return;
        }
        window.Yxnp.clearMessage(message);
        var username = usernameInput.value.trim();
        var phone = phoneInput.value.trim();
        if (!username) {
            window.Yxnp.showMessage(message, '请输入用户名。', 'error');
            usernameInput.focus();
            return;
        }
        if (!phone) {
            window.Yxnp.showMessage(message, '请输入手机号。', 'error');
            phoneInput.focus();
            return;
        }
        if (!window.Yxnp.isValidMobilePhone(phone)) {
            window.Yxnp.showMessage(message, '手机号格式不正确，请输入 11 位中国大陆手机号。', 'error');
            phoneInput.focus();
            return;
        }

        setRequesting(true);
        try {
            var body = await window.Yxnp.requestJson('/api/auth/password-reset/code', {
                method: 'POST',
                body: {username: username, phone: phone}
            });
            var data = body && body.data;
            var code = data && data.code;
            if (typeof code !== 'string' || !/^\d{6}$/.test(code)) {
                throw new Error('验证码生成失败，请稍后重试。');
            }
            resetUsername = username;
            resetPhone = phone;
            codeDisplay.textContent = code;
            codePanel.hidden = false;
            resetForm.reset();
            resetForm.hidden = false;
            window.Yxnp.showMessage(message, '演示验证码已生成，请在 5 分钟内完成密码重置。', 'success');
            codeInput.focus();
        } catch (error) {
            window.Yxnp.showMessage(message,
                errorMessage(error, '获取验证码失败，请稍后重试。'), 'error');
        } finally {
            setRequesting(false);
        }
    });

    resetForm.addEventListener('submit', async function (event) {
        event.preventDefault();
        if (resetting) {
            return;
        }
        window.Yxnp.clearMessage(message);
        var code = codeInput.value.trim();
        var newPassword = newPasswordInput.value;
        var confirmPassword = confirmPasswordInput.value;
        if (!/^\d{6}$/.test(code)) {
            window.Yxnp.showMessage(message, '请输入 6 位数字演示验证码。', 'error');
            codeInput.focus();
            return;
        }
        if (!newPassword) {
            window.Yxnp.showMessage(message, '请输入新密码。', 'error');
            newPasswordInput.focus();
            return;
        }
        if (newPassword.length < 8 || newPassword.length > 50) {
            window.Yxnp.showMessage(message, '新密码长度必须为 8 至 50 个字符。', 'error');
            newPasswordInput.focus();
            return;
        }
        if (!confirmPassword) {
            window.Yxnp.showMessage(message, '请再次输入新密码。', 'error');
            confirmPasswordInput.focus();
            return;
        }
        if (newPassword !== confirmPassword) {
            window.Yxnp.showMessage(message, '两次输入的新密码不一致，请重新确认。', 'error');
            confirmPasswordInput.focus();
            return;
        }

        setResetting(true);
        try {
            await window.Yxnp.requestJson('/api/auth/password-reset', {
                method: 'POST',
                body: {
                    username: resetUsername,
                    phone: resetPhone,
                    verificationCode: code,
                    newPassword: newPassword,
                    confirmPassword: confirmPassword
                }
            });
            window.Yxnp.clearAuthState();
            window.location.assign('/login?reset=1');
        } catch (error) {
            window.Yxnp.showMessage(message,
                errorMessage(error, '密码重置失败，请稍后重试。'), 'error');
            setResetting(false);
        }
    });
}());
