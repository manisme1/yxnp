(function () {
    'use strict';

    var form = document.getElementById('login-form');
    if (!form) {
        return;
    }
    var message = document.getElementById('login-message');
    var usernameInput = document.getElementById('login-username');
    var passwordInput = document.getElementById('login-password');
    var submitButton = document.getElementById('login-submit');
    var submitting = false;

    function setSubmitting(value) {
        submitting = value;
        submitButton.disabled = value;
        submitButton.textContent = value ? '登录中…' : '登录';
    }

    var query = new URLSearchParams(window.location.search);
    if (query.get('registered') === '1') {
        window.Yxnp.showMessage(message, '注册成功，请使用新账号登录。', 'success');
    } else if (query.get('reset') === '1') {
        window.Yxnp.showMessage(message, '密码重置成功，请使用新密码登录。', 'success');
    }

    form.addEventListener('submit', async function (event) {
        event.preventDefault();
        if (submitting) {
            return;
        }
        window.Yxnp.clearMessage(message);
        var username = usernameInput.value.trim();
        var password = passwordInput.value;
        if (!username) {
            window.Yxnp.showMessage(message, '请输入用户名。', 'error');
            usernameInput.focus();
            return;
        }
        if (!password) {
            window.Yxnp.showMessage(message, '请输入密码。', 'error');
            passwordInput.focus();
            return;
        }

        setSubmitting(true);
        try {
            var body = await window.Yxnp.requestJson('/api/auth/login', {
                method: 'POST',
                body: {username: username, password: password}
            });
            window.Yxnp.clearAuthState();
            form.reset();
            var role = body.data ? body.data.role : null;
            window.location.assign(window.Yxnp.destinationForRole(role));
        } catch (error) {
            window.Yxnp.showMessage(message,
                error && error.message ? error.message : '登录失败，请稍后重试。', 'error');
            passwordInput.focus();
            setSubmitting(false);
        }
    });
}());
