/* 校园综合服务平台 · 门户交互脚本（无第三方依赖，Bootstrap JS 仅用于可选组件） */
(function () {
  'use strict';

  // 移动端导航展开/收起
  var toggle = document.querySelector('.portal-nav-toggle');
  var nav = document.querySelector('.portal-nav');
  if (toggle && nav) {
    toggle.addEventListener('click', function () {
      var open = nav.classList.toggle('open');
      toggle.setAttribute('aria-expanded', open ? 'true' : 'false');
    });
  }

  // 首屏 Banner 轮播
  var hero = document.querySelector('[data-hero]');
  if (hero) {
    var track = hero.querySelector('.hero-track');
    var slides = hero.querySelectorAll('.hero-slide');
    var dots = hero.querySelectorAll('.hero-dots button');
    var index = 0;
    var timer = null;
    function go(i) {
      if (!slides.length) return;
      index = (i + slides.length) % slides.length;
      track.style.transform = 'translateX(-' + index * 100 + '%)';
      dots.forEach(function (d, k) { d.classList.toggle('active', k === index); });
    }
    function start() {
      if (slides.length <= 1) return;
      stop();
      timer = setInterval(function () { go(index + 1); }, 5000);
    }
    function stop() { if (timer) { clearInterval(timer); timer = null; } }
    dots.forEach(function (d, k) { d.addEventListener('click', function () { go(k); start(); }); });
    var prev = hero.querySelector('.hero-arrow.prev');
    var next = hero.querySelector('.hero-arrow.next');
    if (prev) prev.addEventListener('click', function () { go(index - 1); start(); });
    if (next) next.addEventListener('click', function () { go(index + 1); start(); });
    hero.addEventListener('mouseenter', stop);
    hero.addEventListener('mouseleave', start);
    go(0);
    start();
  }

  // 图片加载失败兜底
  document.querySelectorAll('img[data-fallback]').forEach(function (img) {
    img.addEventListener('error', function () {
      if (img.dataset.fallbackApplied) return;
      img.dataset.fallbackApplied = '1';
      img.src = img.dataset.fallback;
    });
  });

  // 在线留言：AJAX 提交（失败时回退到原生表单提交），提交成功刷新验证码
  var form = document.querySelector('[data-lead-form]');
  if (form) {
    form.addEventListener('submit', function (e) {
      if (!window.fetch || !window.FormData) return;
      e.preventDefault();
      var tip = form.querySelector('[data-form-tip]');
      var btn = form.querySelector('[data-submit-btn]');
      var data = {};
      new FormData(form).forEach(function (v, k) { data[k] = v; });
      if (tip) { tip.className = 'alert-business ok mb-3'; tip.textContent = '正在提交…'; tip.hidden = false; }
      if (btn) btn.disabled = true;
      fetch('/api/public/leads', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(data)
      }).then(function (r) { return r.json(); }).then(function (res) {
        if (res && res.code === 0) {
          form.reset();
          if (tip) {
            tip.className = 'alert-business ok mb-3';
            tip.innerHTML = '留言已提交，我们会尽快与您联系。' +
              (res.data && res.data.feedbackNo ? '<br>反馈单号：<strong>' + res.data.feedbackNo + '</strong>' : '');
            tip.hidden = false;
            tip.scrollIntoView({ behavior: 'smooth', block: 'center' });
          }
          refreshCaptcha();
        } else {
          if (tip) { tip.className = 'alert-business err mb-3'; tip.textContent = (res && res.msg) || '提交未成功，请稍后重试'; tip.hidden = false; }
          refreshCaptcha();
        }
      }).catch(function () {
        if (tip) { tip.className = 'alert-business err mb-3'; tip.textContent = '网络异常，请检查网络后重试'; tip.hidden = false; }
      }).finally(function () {
        if (btn) btn.disabled = false;
      });
    });
  }

  function refreshCaptcha() {
    var img = document.querySelector('[data-captcha-img]');
    var idInput = document.querySelector('[data-captcha-id]');
    if (!img || !window.fetch) return;
    fetch('/api/public/captcha').then(function (r) { return r.json(); }).then(function (res) {
      if (res && res.code === 0 && res.data) {
        img.src = res.data.image;
        if (idInput) idInput.value = res.data.captchaId;
      }
    }).catch(function () {});
  }
  var captchaImg = document.querySelector('[data-captcha-img]');
  if (captchaImg) captchaImg.addEventListener('click', refreshCaptcha);

  // 表单未保存离开提醒（仅长表单）
  document.querySelectorAll('form[data-warn-leave]').forEach(function (f) {
    var dirty = false;
    f.addEventListener('input', function () { dirty = true; });
    f.addEventListener('submit', function () { dirty = false; });
    window.addEventListener('beforeunload', function (e) {
      if (!dirty) return;
      e.preventDefault();
      e.returnValue = '';
    });
  });
})();
