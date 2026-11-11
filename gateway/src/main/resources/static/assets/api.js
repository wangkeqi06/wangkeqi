/* ==========================================================================
   麒麟 · API 访问层
   说明：
   1. 所有请求统一走相对路径 /api/...（由 Spring Cloud Gateway 转发）
   2. 统一处理后端信封 { code, msg, data }
   3. code=250006 / 250008 时清理 token 并跳转登录页
   4. 不使用 ES Module，直接挂在 window.API 上，页面通过全局变量调用
   ========================================================================== */

(function () {
  "use strict";

  var TOKEN_KEY = "qilin_token";
  var AUTH_CODES = [250006, 250008];
  var redirecting = false;

  /** 业务异常：页面 catch 后可读取 message 展示友好提示 */
  function ApiError(message, code, detail) {
    this.name = "ApiError";
    this.message = message || "请求失败";
    this.code = code || 0;
    this.detail = detail || null;
  }
  ApiError.prototype = Object.create(Error.prototype);
  ApiError.prototype.constructor = ApiError;

  function getToken() {
    try {
      return localStorage.getItem(TOKEN_KEY) || "";
    } catch (e) {
      return "";
    }
  }

  function setToken(token) {
    try {
      localStorage.setItem(TOKEN_KEY, token || "");
    } catch (e) {
      /* 隐私模式下 localStorage 可能不可写，保持页面可用 */
    }
  }

  function clearToken() {
    try {
      localStorage.removeItem(TOKEN_KEY);
    } catch (e) {
      /* 忽略 */
    }
  }

  function isAuthPage() {
    var file = (location.pathname.split("/").pop() || "index.html").toLowerCase();
    return file === "login.html" || file === "register.html";
  }

  /** 登录失效：清 token，记录当前页作为回跳地址，然后去 login.html */
  function redirectToLogin() {
    clearToken();
    if (isAuthPage() || redirecting) {
      return;
    }
    redirecting = true;
    var current = location.pathname + location.search + location.hash;
    if (/\/index\.html$/.test(location.pathname) && !location.search) {
      current = location.pathname;
    }
    location.href = "/login.html?redirect=" + encodeURIComponent(current);
  }

  /** 拼 query：undefined / null 不发送，0 和 false 要发送 */
  function buildQuery(params) {
    var search = new URLSearchParams();
    if (!params) {
      return "";
    }
    Object.keys(params).forEach(function (key) {
      var value = params[key];
      if (value === undefined || value === null) {
        return;
      }
      search.append(key, String(value));
    });
    var text = search.toString();
    return text ? "?" + text : "";
  }

  /** 把后端错误广播给 ui.js，由 ui.js 统一弹 toast，避免每个页面重复写 */
  function emitApiError(error) {
    try {
      window.dispatchEvent(new CustomEvent("qilin:api-error", { detail: error }));
    } catch (e) {
      /* 老浏览器不支持 CustomEvent 构造器时忽略 */
    }
  }

  /**
   * 统一 request
   * @param {string} path  /api/...
   * @param {object} options { method, body, auth, silent }
   */
  async function request(path, options) {
    options = options || {};
    var method = options.method || "GET";
    var headers = { Accept: "application/json" };
    var token = getToken();

    if (token) {
      // 后端拦截器直接读取 Authorization 原始值，不加 Bearer 前缀
      headers.Authorization = token;
    }

    var fetchOptions = { method: method, headers: headers, credentials: "same-origin" };
    if (options.formData) {
      // 浏览器会自动生成 multipart boundary，不能手动设置 Content-Type
      fetchOptions.body = options.formData;
    } else if (options.body !== undefined && options.body !== null) {
      headers["Content-Type"] = "application/json";
      fetchOptions.body = JSON.stringify(options.body);
    }

    var response;
    try {
      response = await fetch(path, fetchOptions);
    } catch (e) {
      var networkError = new ApiError("网络连接失败，请确认后端服务已启动", 0, e);
      if (!options.silent) {
        emitApiError(networkError);
      }
      throw networkError;
    }

    var contentType = response.headers.get("content-type") || "";
    var payload = null;
    if (contentType.indexOf("application/json") >= 0 || contentType.indexOf("+json") >= 0) {
      try {
        payload = await response.json();
      } catch (e) {
        payload = null;
      }
    } else {
      // 少数网关错误页不是 JSON，尽量读出文本，避免用户只看到空白
      var text = "";
      try {
        text = await response.text();
      } catch (e) {
        text = "";
      }
      if (text && text.length < 300) {
        payload = { code: response.status, msg: text, data: null };
      }
    }

    // 正常业务信封
    if (payload && typeof payload.code !== "undefined") {
      var code = Number(payload.code);
      if (code === 200) {
        return payload.data;
      }

      if (AUTH_CODES.indexOf(code) >= 0) {
        redirectToLogin();
      }

      var bizError = new ApiError(payload.msg || "请求失败，请稍后重试", code, payload);
      if (!options.silent) {
        emitApiError(bizError);
      }
      throw bizError;
    }

    // 没有信封：按 HTTP 状态兜底
    if (!response.ok) {
      if (response.status === 401 || response.status === 403) {
        redirectToLogin();
      }
      var httpError = new ApiError(
        response.status === 404 ? "接口不存在（404）" : "服务暂时不可用（" + response.status + "）",
        response.status,
        null
      );
      if (!options.silent) {
        emitApiError(httpError);
      }
      throw httpError;
    }

    // 接口可能返回空响应（极少）
    return null;
  }

  /* ------------------------------ 认证与用户 ------------------------------ */

  var auth = {
    login: function (mail, pwd) {
      return request("/api/user/v1/login", {
        method: "POST",
        body: { mail: mail, pwd: pwd }
      });
    },
    register: function (data) {
      return request("/api/user/v1/register", { method: "POST", body: data });
    },
    logout: function () {
      return request("/api/user/v1/logout", { method: "POST" });
    },
    info: function (options) {
      return request("/api/user/v1/info", { silent: !!(options && options.silent) });
    }
  };

  /* ------------------------------ 收货地址 ------------------------------ */

  var address = {
    add: function (data) {
      return request("/api/user/v1/address/add", { method: "POST", body: data });
    },
    list: function () {
      return request("/api/user/v1/address/list");
    },
    update: function (data) {
      return request("/api/user/v1/address/update", { method: "PUT", body: data });
    },
    remove: function (ids) {
      var list = Array.isArray(ids) ? ids.join(",") : String(ids);
      return request("/api/user/v1/address/delete" + buildQuery({ idList: list }), {
        method: "DELETE"
      });
    }
  };

  /* ------------------------------ 商品 / 分类 ------------------------------ */

  var product = {
    list: function (params) {
      return request("/api/product/v1/list" + buildQuery(params));
    },
    page: function (params) {
      return request("/api/product/v1/page" + buildQuery(params));
    },
    detail: function (id) {
      return request("/api/product/v1/detail/" + encodeURIComponent(id));
    },
    adminDetail: function (id) {
      return request("/api/product/v1/admin/detail/" + encodeURIComponent(id));
    },
    categoryTree: function () {
      return request("/api/product/v1/category/tree");
    },
    save: function (data) {
      return request("/api/product/v1/save", { method: "POST", body: data });
    },
    update: function (data) {
      return request("/api/product/v1/update", { method: "PUT", body: data });
    },
    updateStatus: function (id, status) {
      return request(
        "/api/product/v1/status/" + encodeURIComponent(id) + buildQuery({ status: status }),
        { method: "PUT" }
      );
    },
    remove: function (id) {
      return request("/api/product/v1/delete/" + encodeURIComponent(id), { method: "DELETE" });
    },
    saveCategory: function (data) {
      return request("/api/product/v1/category/save", { method: "POST", body: data });
    },
    updateCategory: function (data) {
      return request("/api/product/v1/category/update", { method: "PUT", body: data });
    },
    removeCategory: function (id) {
      return request("/api/product/v1/category/delete/" + encodeURIComponent(id), {
        method: "DELETE"
      });
    }
  };

  /* ------------------------------ 购物车 ------------------------------ */

  var cart = {
    add: function (productId, skuId, num) {
      return request(
        "/api/product/v1/cart/add" + buildQuery({ productId: productId, skuId: skuId, num: num }),
        { method: "POST" }
      );
    },
    list: function () {
      return request("/api/product/v1/cart/list");
    },
    updateNum: function (itemKey, num) {
      return request(
        "/api/product/v1/cart/num" + buildQuery({ itemKey: itemKey, num: num }),
        { method: "PUT" }
      );
    },
    updateChecked: function (itemKey, checked) {
      return request(
        "/api/product/v1/cart/checked" +
          buildQuery({ itemKey: itemKey, checked: checked ? "true" : "false" }),
        { method: "PUT" }
      );
    },
    remove: function (itemKey) {
      return request("/api/product/v1/cart/remove" + buildQuery({ itemKey: itemKey }), {
        method: "DELETE"
      });
    },
    clear: function () {
      return request("/api/product/v1/cart/clear", { method: "DELETE" });
    },
    count: function (options) {
      return request("/api/product/v1/cart/count", { silent: !!(options && options.silent) });
    }
  };

  /* ------------------------------ 订单 ------------------------------ */

  var order = {
    create: function (data) {
      return request("/api/order/v1/create", { method: "POST", body: data });
    },
    list: function (params) {
      return request("/api/order/v1/list" + buildQuery(params));
    },
    detail: function (orderNo) {
      return request("/api/order/v1/detail/" + encodeURIComponent(orderNo));
    },
    cancel: function (orderNo) {
      return request("/api/order/v1/cancel/" + encodeURIComponent(orderNo), { method: "PUT" });
    },
    pay: function (orderNo) {
      return request("/api/order/v1/pay/" + encodeURIComponent(orderNo), { method: "POST" });
    },
    adminPage: function (params) {
      return request("/api/order/v1/admin/page" + buildQuery(params));
    },
    adminStats: function () {
      return request("/api/order/v1/admin/stats");
    }
  };

  /* ------------------------------ 收银台 ------------------------------ */

  var payment = {
    detail: function (payNo) {
      return request("/api/payment/v1/" + encodeURIComponent(payNo));
    },
    /** 模拟支付（仅 MOCK 渠道可用） */
    pay: function (payNo) {
      return request("/api/payment/v1/pay/" + encodeURIComponent(payNo), { method: "POST" });
    }
  };

  window.API = {
    request: request,
    tokenKey: TOKEN_KEY,
    getToken: getToken,
    setToken: setToken,
    clearToken: clearToken,
    buildQuery: buildQuery,
    ApiError: ApiError,
    auth: auth,
    address: address,
    product: product,
    cart: cart,
    order: order,
    payment: payment
  };
})();
