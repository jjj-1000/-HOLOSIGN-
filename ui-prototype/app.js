/* =============================================================
   holoSign — Login UI Prototype – JavaScript
   Screen navigation, form interactions, password toggle, ripples
   ============================================================= */

document.addEventListener('DOMContentLoaded', () => {
  // ---- Screen references ----
  const welcomeScreen = document.getElementById('welcomeScreen');
  const signinScreen  = document.getElementById('signinScreen');
  const signupScreen  = document.getElementById('signupScreen');

  // ---- Navigation helpers ----
  function showScreen(target, from) {
    // Determine direction
    from.classList.add('slide-left');
    from.classList.remove('active');

    target.classList.remove('slide-left');
    target.classList.add('active');
  }

  function goBack(target, from) {
    from.classList.remove('active');
    // slide current screen to the right (default transform)

    target.classList.remove('slide-left');
    target.classList.add('active');
  }

  // ---- Welcome → Sign In ----
  document.getElementById('btnSignIn').addEventListener('click', () => {
    showScreen(signinScreen, welcomeScreen);
  });

  // ---- Welcome → Sign Up ----
  document.getElementById('btnCreateAccount').addEventListener('click', () => {
    showScreen(signupScreen, welcomeScreen);
  });

  // ---- Sign In → Welcome (back) ----
  document.getElementById('signinBack').addEventListener('click', () => {
    goBack(welcomeScreen, signinScreen);
  });

  // ---- Sign Up → Welcome (back) ----
  document.getElementById('signupBack').addEventListener('click', () => {
    goBack(welcomeScreen, signupScreen);
  });

  // ---- Sign In screen → Sign Up ----
  document.getElementById('goToSignup').addEventListener('click', (e) => {
    e.preventDefault();
    showScreen(signupScreen, signinScreen);
  });

  // ---- Sign Up screen → Sign In ----
  document.getElementById('goToSignin').addEventListener('click', (e) => {
    e.preventDefault();
    showScreen(signinScreen, signupScreen);
  });

  // ---- Email login button on welcome → Sign In ----
  document.getElementById('emailLogin').addEventListener('click', () => {
    showScreen(signinScreen, welcomeScreen);
  });

  // ---- Google login placeholder ----
  document.getElementById('googleLogin').addEventListener('click', () => {
    showScreen(signinScreen, welcomeScreen);
  });

  // ---- Toggle Password Visibility ----
  document.querySelectorAll('.toggle-password').forEach((btn) => {
    btn.addEventListener('click', () => {
      const input = btn.parentElement.querySelector('input');
      const eyeOpen   = btn.querySelector('.eye-open');
      const eyeClosed = btn.querySelector('.eye-closed');

      if (input.type === 'password') {
        input.type = 'text';
        eyeOpen.style.display   = 'none';
        eyeClosed.style.display = 'block';
      } else {
        input.type = 'password';
        eyeOpen.style.display   = 'block';
        eyeClosed.style.display = 'none';
      }
    });
  });

  // ---- Form Submissions (demo only) ----
  document.getElementById('signinForm').addEventListener('submit', (e) => {
    e.preventDefault();
    const btn = e.target.querySelector('button[type="submit"]');
    btn.classList.add('success');
    btn.querySelector('span').textContent = '✓ Signed In!';
    setTimeout(() => {
      btn.classList.remove('success');
      btn.querySelector('span').textContent = 'Sign In';
    }, 2000);
  });

  document.getElementById('signupForm').addEventListener('submit', (e) => {
    e.preventDefault();
    const password = document.getElementById('signupPassword').value;
    const confirm  = document.getElementById('signupConfirm').value;

    if (password !== confirm) {
      const confirmInput = document.getElementById('signupConfirm');
      confirmInput.style.borderColor = '#ef4444';
      confirmInput.style.boxShadow  = '0 0 0 3px rgba(239,68,68,0.2)';
      setTimeout(() => {
        confirmInput.style.borderColor = '';
        confirmInput.style.boxShadow  = '';
      }, 2000);
      return;
    }

    const btn = e.target.querySelector('button[type="submit"]');
    btn.classList.add('success');
    btn.querySelector('span').textContent = '✓ Account Created!';
    setTimeout(() => {
      btn.classList.remove('success');
      btn.querySelector('span').textContent = 'Sign Up';
    }, 2000);
  });

  // ---- Ripple Effect on Buttons ----
  document.querySelectorAll('.btn').forEach((btn) => {
    btn.addEventListener('click', function (e) {
      const rect   = this.getBoundingClientRect();
      const ripple = document.createElement('span');
      ripple.className = 'ripple';
      const size = Math.max(rect.width, rect.height);
      ripple.style.width  = ripple.style.height = size + 'px';
      ripple.style.left   = e.clientX - rect.left - size / 2 + 'px';
      ripple.style.top    = e.clientY - rect.top  - size / 2 + 'px';
      this.appendChild(ripple);
      ripple.addEventListener('animationend', () => ripple.remove());
    });
  });

  // ---- Forgot Password (placeholder) ----
  document.getElementById('forgotPassword').addEventListener('click', (e) => {
    e.preventDefault();
    const link = e.target;
    link.textContent = 'Check your email ✓';
    link.style.color = '#34d399';
    setTimeout(() => {
      link.textContent = 'Forgot Password?';
      link.style.color = '';
    }, 2000);
  });
});
