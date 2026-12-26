(function () {
    'use strict';

    var form = document.getElementById('register-form');
    if (!form) {
        return;
    }
    var message = document.getElementById('register-message');
    var successPanel = document.getElementById('register-success');
    var usernameInput = document.getElementById('register-username');
    var passwordInput = document.getElementById('register-password');
    var confirmInput = document.getElementById('register-confirm-password');
    var realNameInput = document.getElementById('register-real-name');
    var roleInput = document.getElementById('register-role');
    var phoneInput = document.getElementById('register-phone');
    var emailInput = document.getElementById('register-email');
    var submitButton = document.getElementById('register-submit');
    var submitting = false;

    function setSubmitting(value) {
        submitting = value;
        submitButton.disabled = value;
        submitButton.textContent = value ? '提交中…' : '注册账号';
    }

    form.addEventListener('submit', async function (event) {
        event.preventDefault();
        if (submitting) {
            return;
        }
        window.Yxnp.clearMessage(message);
        if (successPanel) {
            successPanel.hidden = true;
        }
        if (passwordInput.value !== confirmInput.value) {
            window.Yxnp.showMessage(message, '两次输入的密码不一致，请重新确认。', 'error');
            confirmInput.focus();
            return;
        }
        var role = Number(roleInput.value);
        if (role !== 1 && role !== 2) {
            window.Yxnp.showMessage(message, '请选择农户或采购商身份。', 'error');
            roleInput.focus();
            return;
        }
        var phone = phoneInput.value.trim();
        if (!window.Yxnp.isValidMobilePhone(phone)) {
            window.Yxnp.showMessage(message, '手机号格式不正确，请输入 11 位中国大陆手机号。', 'error');
            phoneInput.focus();
            return;
        }

        setSubmitting(true);
        try {
            await window.Yxnp.requestJson('/api/auth/register', {
                method: 'POST',
                body: {
                    username: usernameInput.value.trim(),
                    password: passwordInput.value,
                    realName: realNameInput.value.trim(),
                    role: role,
                    phone: phone,
                    email: emailInput.value.trim()
                }
            });
            form.reset();
            window.Yxnp.showMessage(message, '注册成功，请使用新账号登录。', 'success');
            if (successPanel) {
                successPanel.hidden = false;
            }
            setSubmitting(false);
            usernameInput.focus();
        } catch (error) {
            window.Yxnp.showMessage(message,
                error && error.message ? error.message : '注册失败，请稍后重试。', 'error');
            setSubmitting(false);
        }
    });
}());
