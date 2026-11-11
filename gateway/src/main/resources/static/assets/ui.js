/* ==========================================================================
   麒麟 · 公共 UI 工具
   包含：统一导航、toast、金额/日期格式化、登录判断、弹窗、分页、空状态
   依赖：api.js（必须先加载）
   ========================================================================== */

(function () {
  "use strict";

  var UI = {};
  var PLACEHOLDER_SVG =
    '<svg xmlns="http://www.w3.org/2000/svg" width="400" height="400" viewBox="0 0 400 400">' +
    '<defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1">' +
    '<stop offset="0" stop-color="#fffaf5"/><stop offset=".55" stop-color="#f8eadf"/>' +
    '<stop offset="1" stop-color="#efd9c8"/></linearGradient>' +
    '<radialGradient id="h" cx=".5" cy=".35" r=".58"><stop offset="0" stop-color="#f47a51" stop-opacity=".3"/>' +
    '<stop offset="1" stop-color="#f47a51" stop-opacity="0"/></radialGradient></defs>' +
    '<rect width="400" height="400" fill="url(#g)"/>' +
    '<circle cx="200" cy="160" r="138" fill="url(#h)"/>' +
    '<rect x="94" y="102" width="212" height="212" rx="48" fill="#fffaf5" stroke="#ead9ca" stroke-width="2"/>' +
    '<path d="M124 164h152l-11 112H135z" fill="#2b2420" opacity=".92"/>' +
    '<path d="M164 169v-14a36 36 0 0 1 72 0v14" fill="none" stroke="#2b2420" stroke-width="9" stroke-linecap="round"/>' +
    '<circle cx="177" cy="211" r="5" fill="#f59a74"/><circle cx="223" cy="211" r="5" fill="#f59a74"/>' +
    '<path d="M169 235c15 13 47 13 62 0" fill="none" stroke="#f59a74" stroke-width="6" stroke-linecap="round"/>' +
    '<text x="200" y="292" text-anchor="middle" font-family="Arial,sans-serif" font-size="11" font-weight="700" ' +
    'letter-spacing="4" fill="#8d7e72">QILIN SELECT</text>' +
    "</svg>";

  UI.placeholder = "data:image/svg+xml;charset=UTF-8," + encodeURIComponent(PLACEHOLDER_SVG);
  UI.user = null;

  /* ------------------------------ 基础工具 ------------------------------ */

  function escapeHtml(value) {
    return String(value === undefined || value === null ? "" : value)
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#39;");
  }

  /**
   * 商品详情允许使用基础排版 HTML，但必须移除脚本、事件属性和危险链接。
   * 使用浏览器自带 DOMParser，不依赖 CDN 或第三方库。
   */
  function safeHtml(value) {
    if (!value) {
      return "";
    }
    var template = document.createElement("template");
    template.innerHTML = String(value);

    var allowedTags = {
      P: true, BR: true, STRONG: true, B: true, EM: true, I: true, U: true,
      UL: true, OL: true, LI: true, H2: true, H3: true, H4: true,
      BLOCKQUOTE: true, SPAN: true, DIV: true, HR: true,
      TABLE: true, THEAD: true, TBODY: true, TR: true, TH: true, TD: true,
      A: true, IMG: true
    };
    var droppedTags = {
      SCRIPT: true, STYLE: true, IFRAME: true, OBJECT: true, EMBED: true,
      LINK: true, META: true, FORM: true, INPUT: true, BUTTON: true,
      TEXTAREA: true, SELECT: true, OPTION: true, SVG: true, MATH: true,
      VIDEO: true, AUDIO: true, SOURCE: true
    };
    var allowedAttributes = {
      class: true, title: true, colspan: true, rowspan: true,
      width: true, height: true
    };

    function safeUrl(raw, allowImageData) {
      var url = String(raw || "").trim().replace(/[\u0000-\u001F\u007F\s]+/g, "");
      if (!url) {
        return "";
      }
      if (/^(https?:\/\/|\/(?!\/)|\.{1,2}\/|#)/i.test(url)) {
        return url;
      }
      if (allowImageData && /^data:image\/(?:png|jpe?g|gif|webp);base64,/i.test(url)) {
        return url;
      }
      return "";
    }

    function cleanNode(parent) {
      Array.prototype.slice.call(parent.childNodes).forEach(function (node) {
        if (node.nodeType === 8) {
          parent.removeChild(node);
          return;
        }
        if (node.nodeType !== 1) {
          return;
        }

        var tag = node.tagName.toUpperCase();
        if (droppedTags[tag]) {
          parent.removeChild(node);
          return;
        }

        cleanNode(node);

        if (!allowedTags[tag]) {
          while (node.firstChild) {
            parent.insertBefore(node.firstChild, node);
          }
          parent.removeChild(node);
          return;
        }

        Array.prototype.slice.call(node.attributes).forEach(function (attribute) {
          var name = attribute.name.toLowerCase();
          if ((name === "href" && tag !== "A") ||
              (name === "src" && tag !== "IMG") ||
              (!allowedAttributes[name] && name !== "href" && name !== "src")) {
            node.removeAttribute(attribute.name);
          }
        });

        if (tag === "A") {
          var href = safeUrl(node.getAttribute("href"), false);
          if (!href) {
            node.removeAttribute("href");
          } else {
            node.setAttribute("href", href);
          }
          node.removeAttribute("target");
          node.setAttribute("rel", "noopener noreferrer");
        }

        if (tag === "IMG") {
          var src = safeUrl(node.getAttribute("src"), true);
          if (!src) {
            parent.removeChild(node);
            return;
          }
          node.setAttribute("src", src);
          node.setAttribute("loading", "lazy");
        }
      });
    }

    cleanNode(template.content);
    return template.innerHTML;
  }

  function toNumber(value) {
    var n = Number(value);
    return Number.isFinite(n) ? n : 0;
  }

  /** 金额统一显示：￥ + 两位小数 */
  function money(value) {
    return "￥" + toNumber(value).toFixed(2);
  }

  function roundMoney(value) {
    return Math.round((toNumber(value) + Number.EPSILON) * 100) / 100;
  }

  function pad(value) {
    return value < 10 ? "0" + value : String(value);
  }

  /** 兼容后端返回 ISO 字符串、空格日期、时间戳 */
  function toDate(value) {
    if (!value && value !== 0) {
      return null;
    }
    if (value instanceof Date) {
      return isNaN(value.getTime()) ? null : value;
    }
    if (typeof value === "number") {
      var d1 = new Date(value);
      return isNaN(d1.getTime()) ? null : d1;
    }
    var text = String(value).trim();
    if (!text) {
      return null;
    }
    // Safari 对 "2026-01-01 10:00:00" 支持不好，统一换成 T
    var d2 = new Date(text.replace(" ", "T"));
    if (isNaN(d2.getTime())) {
      d2 = new Date(text);
    }
    return isNaN(d2.getTime()) ? null : d2;
  }

  function date(value, withTime) {
    var d = toDate(value);
    if (!d) {
      return "--";
    }
    var base = d.getFullYear() + "-" + pad(d.getMonth() + 1) + "-" + pad(d.getDate());
    return withTime === false ? base : base + " " + pad(d.getHours()) + ":" + pad(d.getMinutes());
  }

  function dateTime(value) {
    return date(value, true);
  }

  /** 秒数/毫秒数格式化为倒计时 */
  function countdown(ms) {
    var total = Math.max(0, Math.floor(toNumber(ms) / 1000));
    var days = Math.floor(total / 86400);
    var hours = Math.floor((total % 86400) / 3600);
    var minutes = Math.floor((total % 3600) / 60);
    var seconds = total % 60;
    if (days > 0) {
      return days + "天 " + pad(hours) + ":" + pad(minutes) + ":" + pad(seconds);
    }
    return pad(hours) + ":" + pad(minutes) + ":" + pad(seconds);
  }

  function getQuery(name) {
    return new URLSearchParams(location.search).get(name);
  }

  function currentUrl() {
    return location.pathname + location.search + location.hash;
  }

  /** 只允许站内跳转，防止 ?redirect=javascript:... 之类的钓鱼跳转 */
  function safeRedirect(value, fallback) {
    var target = value || fallback || "/index.html";
    if (typeof target !== "string" || !target) {
      return fallback || "/index.html";
    }
    if (/^(javascript|data|vbscript):/i.test(target) || /^\/\//.test(target)) {
      return fallback || "/index.html";
    }
    if (/^https?:\/\//i.test(target)) {
      try {
        var parsed = new URL(target);
        if (parsed.origin !== location.origin) {
          return fallback || "/index.html";
        }
        return parsed.pathname + parsed.search + parsed.hash;
      } catch (e) {
        return fallback || "/index.html";
      }
    }
    if (target.charAt(0) !== "/") {
      target = "/" + target.replace(/^\.?\//, "");
    }
    return target;
  }

  function image(src, alt, className) {
    var realSrc = src ? String(src) : UI.placeholder;
    return (
      '<img class="' +
      escapeHtml(className || "") +
      '" src="' +
      escapeHtml(realSrc) +
      '" alt="' +
      escapeHtml(alt || "商品图片") +
      '" loading="lazy">'
    );
  }

  /** 规格既可能是对象，也可能是后端存的 JSON 字符串 */
  function specs(value) {
    if (!value) {
      return "";
    }
    if (typeof value === "object") {
      if (Array.isArray(value)) {
        return value.join(" / ");
      }
      return Object.keys(value)
        .map(function (key) {
          return key + "：" + value[key];
        })
        .join(" / ");
    }
    var text = String(value);
    try {
      var parsed = JSON.parse(text);
      if (parsed && typeof parsed === "object") {
        return specs(parsed);
      }
    } catch (e) {
      /* 不是 JSON 就按普通文本展示 */
    }
    return text;
  }

  function firstChar(name) {
    var text = String(name || "麒麟").trim();
    return text ? text.charAt(0).toUpperCase() : "麒";
  }

  function debounce(fn, wait) {
    var timer = null;
    return function () {
      var args = arguments;
      var self = this;
      clearTimeout(timer);
      timer = setTimeout(function () {
        fn.apply(self, args);
      }, wait || 300);
    };
  }

  /* ------------------------------ Toast ------------------------------ */

  function toast(message, type, duration) {
    var text = message || "操作完成";
    var container = document.getElementById("toast-container");
    if (!container) {
      container = document.createElement("div");
      container.id = "toast-container";
      container.className = "toast-container";
      document.body.appendChild(container);
    }

    // 相同文案在 900ms 内去重，避免多个并行请求失败时刷屏
    var now = Date.now();
    var last = container.__last || {};
    if (last.text === text && now - last.time < 900) {
      return;
    }
    container.__last = { text: text, time: now };

    var el = document.createElement("div");
    el.className = "toast" + (type ? " " + type : "");
    var icon = type === "success" ? "✅" : type === "error" ? "⚠️" : type === "warning" ? "⏰" : "💬";
    el.textContent = icon + " " + text;
    container.appendChild(el);

    var ttl = duration || (type === "error" ? 4200 : 2600);
    setTimeout(function () {
      el.classList.add("hide");
      setTimeout(function () {
        if (el.parentNode) {
          el.parentNode.removeChild(el);
        }
      }, 240);
    }, ttl);
  }

  window.addEventListener("qilin:api-error", function (event) {
    var error = event.detail;
    if (error && error.message) {
      toast(error.message, "error");
    }
  });

  /* ------------------------------ 统一导航 ------------------------------ */

  var NAV_ITEMS = [
    { key: "home", label: "首页", href: "/index.html" },
    { key: "cart", label: "购物车", href: "/cart.html", cart: true },
    { key: "orders", label: "我的订单", href: "/orders.html" },
    { key: "mine", label: "我的", href: "/mine.html" }
  ];

  function navLink(item, active) {
    return (
      '<a class="nav-link' +
      (active === item.key ? " active" : "") +
      '" href="' +
      item.href +
      '" data-nav="' +
      item.key +
      '">' +
      escapeHtml(item.label) +
      (item.cart ? ' <span class="nav-badge" id="cart-badge"></span>' : "") +
      "</a>"
    );
  }

  function renderNavShell(active) {
    var header = document.getElementById("site-header");
    if (!header) {
      return;
    }
    var links = NAV_ITEMS.map(function (item) {
      return navLink(item, active);
    }).join("");

    header.innerHTML =
      '<div class="nav-inner container">' +
      '<a class="brand" href="/index.html" aria-label="麒麟首页">' +
      '<span class="brand-mark" aria-hidden="true">麟</span>' +
      '<span class="brand-copy"><b>麒麟</b><small>QILIN SELECT</small></span>' +
      "</a>" +
      '<button class="nav-toggle" id="nav-toggle" type="button" aria-label="打开导航" aria-expanded="false">☰</button>' +
      '<nav class="main-nav" id="main-nav" aria-label="主导航">' +
      links +
      "</nav>" +
      '<div class="nav-user" id="nav-user">' +
      '<a class="nav-login" href="/login.html">登录</a>' +
      '<a class="nav-register" href="/register.html">注册</a>' +
      "</div>" +
      "</div>";

    var toggle = document.getElementById("nav-toggle");
    var menu = document.getElementById("main-nav");
    if (toggle && menu) {
      toggle.addEventListener("click", function () {
        var open = menu.classList.toggle("open");
        toggle.setAttribute("aria-expanded", open ? "true" : "false");
        toggle.textContent = open ? "✕" : "☰";
      });
      // 移动端点击导航项后自动收起
      menu.addEventListener("click", function (event) {
        if (event.target.closest("a")) {
          menu.classList.remove("open");
          toggle.setAttribute("aria-expanded", "false");
          toggle.textContent = "☰";
        }
      });
    }

    // 点击页面其他区域收起菜单
    document.addEventListener("click", function (event) {
      if (!menu || !toggle || !menu.classList.contains("open")) {
        return;
      }
      if (!menu.contains(event.target) && !toggle.contains(event.target)) {
        menu.classList.remove("open");
        toggle.setAttribute("aria-expanded", "false");
        toggle.textContent = "☰";
      }
    });
  }

  function renderUserArea(user) {
    var box = document.getElementById("nav-user");
    if (!box) {
      return;
    }
    if (!user) {
      box.innerHTML =
        '<a class="nav-login" href="/login.html">登录</a>' +
        '<a class="nav-register" href="/register.html">注册</a>';
      return;
    }

    var avatar = user.headImg
      ? '<span class="avatar-dot" style="padding:0;overflow:hidden">' +
        image(user.headImg, user.name || "用户头像", "avatar-img") +
        "</span>"
      : '<span class="avatar-dot">' + escapeHtml(firstChar(user.name)) + "</span>";

    box.innerHTML =
      '<a class="nav-hello" href="/mine.html" title="' +
      escapeHtml(user.name || "个人中心") +
      '">' +
      avatar +
      "<span>" +
      escapeHtml(user.name || "用户") +
      "</span></a>" +
      '<button class="btn btn-ghost btn-sm" id="nav-logout" type="button">退出</button>';

    var logoutBtn = document.getElementById("nav-logout");
    if (logoutBtn) {
      logoutBtn.addEventListener("click", async function () {
        UI.setLoading(logoutBtn, true, "退出中");
        try {
          await API.auth.logout();
        } catch (e) {
          // 即使服务端退出失败，本地 token 也必须清掉
        } finally {
          API.clearToken();
          UI.user = null;
          toast("已退出登录", "success");
          setTimeout(function () {
            location.href = "/index.html";
          }, 350);
        }
      });
    }

    // 管理员才显示的入口
    if (Number(user.role) === 1) {
      var nav = document.getElementById("main-nav");
      if (nav && !nav.querySelector('[data-nav="admin"]')) {
        var adminLink = document.createElement("a");
        adminLink.className = "nav-link" + (location.pathname.indexOf("admin.html") >= 0 ? " active" : "");
        adminLink.href = "/admin.html";
        adminLink.setAttribute("data-nav", "admin");
        adminLink.textContent = "后台管理";
        nav.appendChild(adminLink);
      }
    }
  }

  function updateCartBadge(count) {
    var badge = document.getElementById("cart-badge");
    if (!badge) {
      return;
    }
    var n = Number(count) || 0;
    badge.textContent = n > 99 ? "99+" : n > 0 ? String(n) : "";
  }

  async function refreshCartBadge() {
    if (!API.getToken()) {
      updateCartBadge(0);
      return;
    }
    try {
      var count = await API.cart.count({ silent: true });
      updateCartBadge(count);
    } catch (e) {
      updateCartBadge(0);
    }
  }

  /**
   * 初始化全站导航
   * @param {string} active 首页 home / 秒杀 seckill / 购物车 cart / 订单 orders / 我的 mine
   */
  async function initNav(active) {
    renderNavShell(active || "");
    if (!API.getToken()) {
      renderUserArea(null);
      updateCartBadge(0);
      return null;
    }
    try {
      var user = await API.auth.info({ silent: true });
      UI.user = user || null;
      renderUserArea(user || null);
      if (user) {
        await refreshCartBadge();
      }
      return user;
    } catch (e) {
      renderUserArea(null);
      return null;
    }
  }

  function requireLogin() {
    if (API.getToken()) {
      return true;
    }
    location.href = "/login.html?redirect=" + encodeURIComponent(currentUrl());
    return false;
  }

  function isAdmin() {
    return !!(UI.user && Number(UI.user.role) === 1);
  }

  /* ------------------------------ 状态 / 提示 ------------------------------ */

  var ORDER_STATUS = {
    0: { text: "待支付", cls: "tag-orange", icon: "○" },
    1: { text: "已支付", cls: "tag-green", icon: "●" },
    2: { text: "已取消", cls: "tag-gray", icon: "—" },
    3: { text: "已完成", cls: "tag-blue", icon: "✓" }
  };

  function orderStatus(status) {
    return ORDER_STATUS[Number(status)] || { text: "未知状态", cls: "tag-gray", icon: "❔" };
  }

  function loadingState(text) {
    return (
      '<div class="loading-state"><span class="spinner"></span><span>' +
      escapeHtml(text || "加载中…") +
      "</span></div>"
    );
  }

  function emptyState(icon, title, desc, actionHtml) {
    return (
      '<div class="empty-state">' +
      '<div class="empty-icon">' +
      escapeHtml(icon || "📦") +
      "</div>" +
      "<h3>" +
      escapeHtml(title || "暂无数据") +
      "</h3>" +
      "<p>" +
      escapeHtml(desc || "换个条件再看看吧") +
      "</p>" +
      (actionHtml || "") +
      "</div>"
    );
  }

  function errorState(message, retryId) {
    return (
      '<div class="error-state"><strong>加载失败</strong><div>' +
      escapeHtml(message || "请稍后重试") +
      "</div>" +
      (retryId
        ? '<button class="btn btn-soft btn-sm mt-12" type="button" id="' +
          escapeHtml(retryId) +
          '">重新加载</button>'
        : "") +
      "</div>"
    );
  }

  function skeletonGrid(count) {
    var html = "";
    for (var i = 0; i < (count || 8); i++) {
      html +=
        '<div class="skeleton-card"><div class="skeleton skeleton-thumb"></div>' +
        '<div class="skeleton skeleton-line"></div>' +
        '<div class="skeleton skeleton-line short"></div></div>';
    }
    return html;
  }

  /* ------------------------------ 按钮 loading ------------------------------ */

  function setLoading(button, loading, loadingText) {
    if (!button) {
      return;
    }
    if (loading) {
      if (!button.dataset.originalText) {
        button.dataset.originalText = button.textContent;
      }
      button.disabled = true;
      button.classList.add("is-loading");
      button.setAttribute("aria-busy", "true");
      button.textContent = loadingText || "处理中…";
    } else {
      button.disabled = false;
      button.classList.remove("is-loading");
      button.removeAttribute("aria-busy");
      if (button.dataset.originalText) {
        button.textContent = button.dataset.originalText;
        delete button.dataset.originalText;
      }
    }
  }

  /* ------------------------------ 弹窗 ------------------------------ */

  function openModal(target) {
    var el = typeof target === "string" ? document.getElementById(target) : target;
    if (!el) {
      return;
    }
    el.classList.add("open");
    el.setAttribute("aria-hidden", "false");
    document.body.style.overflow = "hidden";
    var focusable = el.querySelector("input, select, textarea");
    if (!focusable) {
      focusable = el.querySelector("button");
    }
    if (focusable) {
      setTimeout(function () {
        focusable.focus();
      }, 80);
    }
  }

  function closeModal(target) {
    var el = typeof target === "string" ? document.getElementById(target) : target;
    if (!el) {
      return;
    }
    el.classList.remove("open");
    el.setAttribute("aria-hidden", "true");
    if (!document.querySelector(".modal-backdrop.open")) {
      document.body.style.overflow = "";
    }
  }

  function closeAllModals() {
    document.querySelectorAll(".modal-backdrop.open").forEach(function (el) {
      el.classList.remove("open");
      el.setAttribute("aria-hidden", "true");
    });
    document.body.style.overflow = "";
  }

  // 全局绑定遮罩关闭、按钮关闭、Esc 关闭
  document.addEventListener("click", function (event) {
    var closeBtn = event.target.closest("[data-modal-close]");
    if (closeBtn) {
      closeModal(closeBtn.closest(".modal-backdrop"));
      return;
    }
    if (event.target.classList && event.target.classList.contains("modal-backdrop")) {
      closeModal(event.target);
    }
  });

  document.addEventListener("keydown", function (event) {
    if (event.key === "Escape") {
      closeAllModals();
    }
  });

  /* ------------------------------ 分页 ------------------------------ */

  function renderPagination(container, info, onGo) {
    if (!container) {
      return;
    }
    var page = Math.max(1, Number(info.page) || 1);
    var pages = Math.max(1, Number(info.pages) || 1);
    var total = Number(info.total) || 0;
    if (total === 0) {
      container.innerHTML = "";
      return;
    }

    var html =
      '<button class="page-btn" type="button" data-page="' +
      (page - 1) +
      '"' +
      (page <= 1 ? " disabled" : "") +
      ">上一页</button>";

    var start = Math.max(1, page - 2);
    var end = Math.min(pages, page + 2);
    if (start > 1) {
      html += '<button class="page-btn" type="button" data-page="1">1</button>';
      if (start > 2) {
        html += '<span class="page-info">…</span>';
      }
    }
    for (var i = start; i <= end; i++) {
      html +=
        '<button class="page-btn' +
        (i === page ? " active" : "") +
        '" type="button" data-page="' +
        i +
        '">' +
        i +
        "</button>";
    }
    if (end < pages) {
      if (end < pages - 1) {
        html += '<span class="page-info">…</span>';
      }
      html += '<button class="page-btn" type="button" data-page="' + pages + '">' + pages + "</button>";
    }

    html +=
      '<button class="page-btn" type="button" data-page="' +
      (page + 1) +
      '"' +
      (page >= pages ? " disabled" : "") +
      ">下一页</button>" +
      '<span class="page-info">第 ' +
      page +
      " / " +
      pages +
      " 页 · 共 " +
      total +
      " 条</span>";

    container.innerHTML = html;
    container.querySelectorAll("[data-page]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        var target = Number(btn.getAttribute("data-page"));
        if (!btn.disabled && target >= 1 && target <= pages && target !== page) {
          onGo(target);
        }
      });
    });
  }

  /* ------------------------------ 轻提示（跨页） ------------------------------ */

  function flash(message, type) {
    try {
      sessionStorage.setItem("qilin_flash", JSON.stringify({ message: message, type: type || "success" }));
    } catch (e) {
      /* 忽略 */
    }
  }

  function readFlash() {
    try {
      var raw = sessionStorage.getItem("qilin_flash");
      if (!raw) {
        return null;
      }
      sessionStorage.removeItem("qilin_flash");
      return JSON.parse(raw);
    } catch (e) {
      return null;
    }
  }

  // 图片加载失败时统一换成内置占位图，避免破图
  document.addEventListener(
    "error",
    function (event) {
      var target = event.target;
      if (target && target.tagName === "IMG" && !target.dataset.fallback) {
        target.dataset.fallback = "1";
        target.src = UI.placeholder;
      }
    },
    true
  );

  // 暴露工具
  UI.escape = escapeHtml;
  UI.safeHtml = safeHtml;
  UI.money = money;
  UI.roundMoney = roundMoney;
  UI.toNumber = toNumber;
  UI.date = date;
  UI.dateTime = dateTime;
  UI.toDate = toDate;
  UI.countdown = countdown;
  UI.getQuery = getQuery;
  UI.currentUrl = currentUrl;
  UI.safeRedirect = safeRedirect;
  UI.image = image;
  UI.specs = specs;
  UI.firstChar = firstChar;
  UI.debounce = debounce;
  UI.toast = toast;
  UI.initNav = initNav;
  UI.updateCartBadge = updateCartBadge;
  UI.refreshCartBadge = refreshCartBadge;
  UI.requireLogin = requireLogin;
  UI.isAdmin = isAdmin;
  UI.orderStatus = orderStatus;
  UI.loadingState = loadingState;
  UI.emptyState = emptyState;
  UI.errorState = errorState;
  UI.skeletonGrid = skeletonGrid;
  UI.setLoading = setLoading;
  UI.openModal = openModal;
  UI.closeModal = closeModal;
  UI.closeAllModals = closeAllModals;
  UI.renderPagination = renderPagination;
  UI.flash = flash;
  UI.readFlash = readFlash;

  window.UI = UI;

})();
