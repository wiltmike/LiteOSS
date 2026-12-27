const state = { token: localStorage.getItem("liteoss.token"), user: null, buckets: [], activeBucketId: null, objects: [], nextBefore: null, authMode: "login" };
const $ = (selector) => document.querySelector(selector);
const workspace = $("#workspace");
let toastTimer;
let objectLoadSequence = 0;

async function api(path, options = {}, responseType = "auto") {
  const headers = new Headers(options.headers || {});
  if (state.token) headers.set("Authorization", `Bearer ${state.token}`);
  if (options.body && !(options.body instanceof FormData) && !headers.has("Content-Type")) {
    headers.set("Content-Type", "application/json");
  }
  const response = await fetch(path, { ...options, headers });
  if (!response.ok) {
    let message = `请求失败 (${response.status})`;
    try {
      const data = await response.json();
      message = data.detail || data.message || data.title || message;
    } catch (_) {}
    throw new Error(message);
  }
  if (response.status === 204) return null;
  if (responseType === "blob") return response.blob();
  if (response.headers.get("content-type")?.includes("json")) return response.json();
  return response.blob();
}

function showToast(message, isError = false) {
  const toast = $("#toast");
  toast.textContent = message;
  toast.classList.toggle("error", isError);
  toast.classList.remove("hidden");
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => toast.classList.add("hidden"), 3200);
}

function showAuth() {
  $("#authBackdrop").classList.remove("hidden");
  $("#logoutButton").classList.add("hidden");
  setAuthMode("login");
}
function hideAuth() {
  $("#authBackdrop").classList.add("hidden");
  $("#logoutButton").classList.remove("hidden");
}
function setAuthMode(mode) {
  state.authMode = mode;
  const register = mode === "register";
  $("#authTitle").textContent = register ? "创建 LiteOSS 账户" : "欢迎回来";
  $("#authSubtitle").textContent = register ? "创建账户，开始管理你的对象存储。" : "登录以访问你的对象存储空间。";
  $("#authSubmit").textContent = register ? "创建账户" : "登录";
  $("#authSwitchText").textContent = register ? "已经有账户？" : "还没有账户？";
  $("#authSwitch").textContent = register ? "返回登录" : "创建账户";
  $("#usernameField").classList.toggle("hidden", !register);
  $("#emailField").classList.toggle("hidden", !register);
  $("#loginNameField").classList.toggle("hidden", register);
  $("#loginNameField input").required = !register;
  $("#usernameField input").required = register;
  $("#emailField input").required = register;
  $("#authError").textContent = "";
}

function setAccount(user) {
  const name = user?.username || "LiteOSS 用户";
  $("#accountName").textContent = name;
  $("#avatar").textContent = name.slice(0, 1).toUpperCase();
}

async function bootstrap() {
  if (!state.token) return showAuth();
  try {
    state.user = await api("/api/users/me");
    setAccount(state.user);
    hideAuth();
    await loadBuckets();
  } catch (error) {
    localStorage.removeItem("liteoss.token");
    state.token = null;
    showAuth();
  }
}

async function loadBuckets() {
  state.buckets = await api("/api/buckets");
  if (!state.buckets.some(bucket => String(bucket.id) === String(state.activeBucketId))) {
    state.activeBucketId = state.buckets.length ? state.buckets[0].id : null;
  }
  renderSidebar();
  if (state.activeBucketId) await loadObjects(); else renderWorkspace();
}

async function loadObjects(before = null) {
  const id = state.activeBucketId;
  if (!id) return renderWorkspace();
  const sequence = ++objectLoadSequence;
  const cursor = before === null ? "" : `?before=${encodeURIComponent(before)}`;
  if (before === null) workspace.innerHTML = '<div class="loading-state">正在加载对象…</div>';
  try {
    const page = await api(`/api/buckets/${id}/objects/page${cursor}`);
    if (sequence !== objectLoadSequence || id !== state.activeBucketId) return;
    state.objects = before === null ? page.items : [...state.objects, ...page.items];
    state.nextBefore = page.nextBefore;
    renderSidebar();
    renderWorkspace();
  } catch (error) {
    if (sequence !== objectLoadSequence || id !== state.activeBucketId) return;
    if (before === null) {
      state.objects = [];
      state.nextBefore = null;
    }
    showToast(error.message, true);
    renderWorkspace();
  }
}

function renderSidebar() {
  const list = $("#bucketList");
  list.replaceChildren();
  if (!state.buckets.length) {
    const empty = document.createElement("div");
    empty.className = "sidebar-empty";
    empty.textContent = "还没有 bucket";
    list.append(empty);
    return;
  }
  for (const bucket of state.buckets) {
    const button = document.createElement("button");
    button.className = `bucket-entry${String(bucket.id) === String(state.activeBucketId) ? " selected" : ""}`;
    button.dataset.bucketId = bucket.id;
    const icon = document.createElement("span");
    icon.className = "bucket-symbol";
    icon.textContent = "▱";
    const name = document.createElement("span");
    name.className = "bucket-entry-name";
    name.textContent = bucket.name;
    button.append(icon, name);
    list.append(button);
  }
}

function renderWorkspace() {
  const active = state.buckets.find(bucket => String(bucket.id) === String(state.activeBucketId));
  if (active) return renderBucket(active);
  renderOverview();
}

function setBreadcrumb(bucketName) {
  const crumb = $("#breadcrumbs");
  crumb.replaceChildren();
  const first = document.createElement("span"); first.textContent = "LiteOSS";
  const sep = document.createElement("span"); sep.className = "crumb-sep"; sep.textContent = "/";
  const last = document.createElement("strong"); last.textContent = bucketName;
  crumb.append(first, sep, last);
}

function renderOverview() {
  setBreadcrumb("概览");
  workspace.replaceChildren();
  const welcome = document.createElement("div");
  welcome.className = "welcome";
  welcome.innerHTML = '<div class="eyebrow">你的对象存储工作区</div><h1 class="page-title">文件，井然有序。</h1><p class="page-subtitle">创建 bucket 来整理对象。上传的文件保存在本地磁盘，对象信息由 LiteOSS 管理。</p>';
  workspace.append(welcome);

  const grid = document.createElement("div");
  grid.className = "summary-grid";
  grid.append(
    summaryCard("存储空间", String(state.buckets.length), "个 bucket"),
    summaryCard("对象总数", String(state.buckets.reduce((sum, bucket) => sum + (String(bucket.id) === String(state.activeBucketId) ? state.objects.length : 0), 0)), "当前 bucket"),
    summaryCard("存储方式", "本地磁盘", "可后续扩展")
  );
  workspace.append(grid);

  const head = document.createElement("div");
  head.className = "section-heading";
  head.innerHTML = '<div><h2>你的 buckets</h2><p>每个 bucket 用于组织一组对象。</p></div>';
  const add = document.createElement("button");
  add.className = "primary-button";
  add.innerHTML = '<span class="button-icon">＋</span>新建 bucket';
  add.addEventListener("click", openCreateBucket);
  head.append(add);
  workspace.append(head);

  if (!state.buckets.length) {
    const empty = document.createElement("div");
    empty.className = "empty-card";
    empty.innerHTML = '<div class="empty-icon">▱</div><div class="empty-copy"><strong>创建你的第一个 bucket</strong><p>bucket 就像一个独立的文件空间，之后可以在其中上传对象。</p></div>';
    const button = document.createElement("button"); button.className = "primary-button"; button.textContent = "创建 bucket"; button.addEventListener("click", openCreateBucket);
    empty.append(button);
    workspace.append(empty);
  } else {
    const cards = document.createElement("div");
    cards.className = "bucket-cards";
    for (const bucket of state.buckets) {
      const card = document.createElement("button");
      card.className = "bucket-card";
      card.innerHTML = '<span class="bucket-card-icon">▱</span>';
      const copy = document.createElement("span"); copy.className = "bucket-card-copy";
      const title = document.createElement("strong"); title.textContent = bucket.name;
      const date = document.createElement("small"); date.textContent = `创建于 ${formatDate(bucket.createdAt)}`;
      copy.append(title, date);
      const arrow = document.createElement("span"); arrow.className = "arrow"; arrow.textContent = "›";
      card.append(copy, arrow);
      card.addEventListener("click", () => selectBucket(bucket.id));
      cards.append(card);
    }
    workspace.append(cards);
  }
}

function summaryCard(label, value, note) {
  const card = document.createElement("div"); card.className = "summary-card";
  const l = document.createElement("div"); l.className = "summary-label"; l.textContent = label;
  const v = document.createElement("div"); v.className = "summary-value"; v.textContent = value;
  const n = document.createElement("div"); n.className = "summary-note"; n.textContent = note;
  card.append(l, v, n); return card;
}

function renderBucket(bucket) {
  setBreadcrumb(bucket.name);
  workspace.replaceChildren();
  const header = document.createElement("div"); header.className = "bucket-head";
  const left = document.createElement("div");
  const titleRow = document.createElement("div"); titleRow.className = "bucket-heading";
  const icon = document.createElement("span"); icon.className = "bucket-card-icon"; icon.textContent = "▱";
  const title = document.createElement("h1"); title.className = "page-title"; title.textContent = bucket.name;
  titleRow.append(icon, title);
  const meta = document.createElement("div"); meta.className = "bucket-meta";
  meta.innerHTML = `<span>已加载 ${state.objects.length} 个对象</span><span class="dot-sep">·</span><span>创建于 ${escapeHtml(formatDate(bucket.createdAt))}</span>`;
  left.append(titleRow, meta);
  const actions = document.createElement("div"); actions.className = "bucket-actions";
  const removeBucket = document.createElement("button"); removeBucket.className = "danger-button"; removeBucket.textContent = "删除 bucket"; removeBucket.addEventListener("click", () => deleteBucket(bucket));
  const upload = document.createElement("button"); upload.className = "primary-button"; upload.innerHTML = '<span class="button-icon">↑</span>上传对象'; upload.addEventListener("click", () => openUpload(bucket));
  actions.append(removeBucket, upload);
  header.append(left, actions); workspace.append(header);

  const panel = document.createElement("div"); panel.className = "objects-panel";
  const toolbar = document.createElement("div"); toolbar.className = "objects-toolbar";
  const label = document.createElement("strong"); label.textContent = "对象";
  const refresh = document.createElement("button"); refresh.className = "text-button"; refresh.textContent = "刷新"; refresh.addEventListener("click", () => loadObjects());
  toolbar.append(label, refresh); panel.append(toolbar);
  if (!state.objects.length) {
    const empty = document.createElement("div"); empty.className = "table-empty";
    empty.innerHTML = '<strong>这个 bucket 还是空的</strong>选择一个文件开始上传。';
    const uploadEmpty = document.createElement("button"); uploadEmpty.className = "secondary-button"; uploadEmpty.style.marginTop = "14px"; uploadEmpty.textContent = "选择文件"; uploadEmpty.addEventListener("click", () => openUpload(bucket));
    empty.append(uploadEmpty); panel.append(empty);
  } else {
    const table = document.createElement("table"); table.className = "object-table";
    table.innerHTML = '<thead><tr><th>名称</th><th>大小</th><th>类型</th><th>上传时间</th><th></th></tr></thead>';
    const body = document.createElement("tbody");
    for (const object of state.objects) {
      const row = document.createElement("tr");
      const name = document.createElement("td"); name.className = "object-name-cell";
      const fileIcon = document.createElement("span"); fileIcon.className = "file-icon"; fileIcon.textContent = fileGlyph(object.key);
      const fileName = document.createElement("span"); fileName.textContent = object.key;
      name.append(fileIcon, fileName);
      const size = document.createElement("td"); size.textContent = formatSize(object.sizeBytes);
      const type = document.createElement("td"); type.textContent = object.contentType || "未知";
      const date = document.createElement("td"); date.textContent = formatDate(object.createdAt);
      const action = document.createElement("td"); action.className = "table-actions";
      const download = document.createElement("button"); download.className = "mini-button"; download.title = "下载"; download.setAttribute("aria-label", "下载"); download.textContent = "↓"; download.addEventListener("click", () => downloadObject(bucket, object));
      const del = document.createElement("button"); del.className = "mini-button delete"; del.title = "删除"; del.setAttribute("aria-label", "删除"); del.textContent = "×"; del.addEventListener("click", () => deleteObject(bucket, object));
      action.append(download, del); row.append(name, size, type, date, action); body.append(row);
    }
    table.append(body); panel.append(table);
  }
  if (state.nextBefore !== null) {
    const footer = document.createElement("div");
    footer.className = "objects-toolbar";
    const more = document.createElement("button");
    more.className = "secondary-button";
    more.textContent = "加载更多";
    more.addEventListener("click", () => {
      more.disabled = true;
      loadObjects(state.nextBefore);
    });
    footer.append(more);
    panel.append(footer);
  }
  workspace.append(panel);
}

function selectBucket(id) {
  state.activeBucketId = id;
  renderSidebar();
  loadObjects();
}

function showModal(content) {
  $("#modalContent").replaceChildren(content);
  $("#modalBackdrop").classList.remove("hidden");
}
function closeModal() { $("#modalBackdrop").classList.add("hidden"); }
function modalTitle(title, subtitle) {
  const wrap = document.createElement("div");
  const h = document.createElement("h2"); h.id = "modalTitle"; h.textContent = title;
  const p = document.createElement("p"); p.className = "modal-intro"; p.textContent = subtitle;
  wrap.append(h, p); return wrap;
}
function openCreateBucket() {
  const content = document.createElement("div"); content.append(modalTitle("新建 bucket", "名称使用 3–63 位小写字母、数字、点或连字符。"));
  const form = document.createElement("form"); form.className = "form-stack";
  form.innerHTML = '<label class="field">Bucket 名称<input name="name" placeholder="例如：design-assets" minlength="3" maxlength="63" pattern="[a-z0-9][a-z0-9.-]{1,61}[a-z0-9]" required></label><p class="form-error"></p><button class="primary-button full-width" type="submit">创建 bucket</button>';
  form.addEventListener("submit", async event => {
    event.preventDefault();
    const button = form.querySelector("button[type=submit]"); button.disabled = true;
    try {
      const name = new FormData(form).get("name").trim();
      const bucket = await api("/api/buckets", { method: "POST", body: JSON.stringify({ name }) });
      state.buckets.unshift(bucket); state.activeBucketId = bucket.id; state.objects = [];
      closeModal(); renderSidebar(); renderWorkspace(); showToast("Bucket 已创建");
    } catch (error) { form.querySelector(".form-error").textContent = error.message; button.disabled = false; }
  });
  content.append(form); showModal(content); form.querySelector("input").focus();
}
function openUpload(bucket) {
  const content = document.createElement("div"); content.append(modalTitle("上传对象", `上传到 ${bucket.name}。对象 key 可以包含目录层级。`));
  const form = document.createElement("form"); form.className = "form-stack";
  form.innerHTML = '<label class="field">对象 key<input name="key" placeholder="例如：images/photo.png" maxlength="512" required></label><label class="field">选择文件<input name="file" type="file" required></label><p class="form-error"></p><button class="primary-button full-width" type="submit">开始上传</button>';
  const fileInput = form.querySelector('input[type="file"]');
  fileInput.addEventListener("change", () => { const key = form.elements.key; if (fileInput.files[0] && !key.value) key.value = fileInput.files[0].name; });
  form.addEventListener("submit", async event => {
    event.preventDefault();
    const button = form.querySelector("button[type=submit]"); button.disabled = true; button.textContent = "正在上传…";
    try {
      const key = form.elements.key.value.trim();
      const data = new FormData(); data.append("file", fileInput.files[0]);
      await api(`/api/buckets/${bucket.id}/objects?key=${encodeURIComponent(key)}`, { method: "POST", body: data });
      closeModal(); await loadObjects(); showToast("对象上传完成");
    } catch (error) { form.querySelector(".form-error").textContent = error.message; button.disabled = false; button.textContent = "开始上传"; }
  });
  content.append(form); showModal(content);
}
async function downloadObject(bucket, object) {
  try {
    const blob = await api(`/api/buckets/${bucket.id}/objects/content?key=${encodeURIComponent(object.key)}`, {}, "blob");
    const url = URL.createObjectURL(blob); const link = document.createElement("a"); link.href = url; link.download = object.key.split("/").pop() || object.key; document.body.append(link); link.click(); link.remove(); setTimeout(() => URL.revokeObjectURL(url), 1000);
  } catch (error) { showToast(error.message, true); }
}
async function deleteObject(bucket, object) {
  if (!confirm(`删除对象“${object.key}”？`)) return;
  try { await api(`/api/buckets/${bucket.id}/objects?key=${encodeURIComponent(object.key)}`, { method: "DELETE" }); await loadObjects(); showToast("对象已删除"); }
  catch (error) { showToast(error.message, true); }
}
async function deleteBucket(bucket) {
  if (!confirm(`删除 bucket“${bucket.name}”？bucket 必须为空才能删除。`)) return;
  try { await api(`/api/buckets/${bucket.id}`, { method: "DELETE" }); state.buckets = state.buckets.filter(item => item.id !== bucket.id); state.activeBucketId = null; state.objects = []; state.nextBefore = null; renderSidebar(); renderWorkspace(); showToast("Bucket 已删除"); }
  catch (error) { showToast(error.message, true); }
}

function formatSize(size) {
  if (size === 0) return "0 B";
  const units = ["B", "KB", "MB", "GB", "TB"]; const index = Math.min(Math.floor(Math.log(size) / Math.log(1024)), units.length - 1);
  return `${(size / Math.pow(1024, index)).toFixed(index ? 1 : 0)} ${units[index]}`;
}
function formatDate(value) {
  if (!value) return "—";
  const date = new Date(value); return Number.isNaN(date.getTime()) ? "—" : new Intl.DateTimeFormat("zh-CN", { year: "numeric", month: "short", day: "numeric" }).format(date);
}
function fileGlyph(key) { const extension = key.split(".").pop()?.toLowerCase(); return ({png:"▧",jpg:"▧",jpeg:"▧",gif:"▧",pdf:"P",zip:"Z",txt:"T",md:"M"})[extension] || "·"; }
function escapeHtml(value) { return String(value).replace(/[&<>"']/g, char => ({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;", "'":"&#39;"})[char]); }

$("#authSwitch").addEventListener("click", () => setAuthMode(state.authMode === "login" ? "register" : "login"));
$("#authForm").addEventListener("submit", async event => {
  event.preventDefault();
  const form = event.currentTarget; const values = new FormData(form); const error = $("#authError"); error.textContent = "";
  const button = $("#authSubmit"); button.disabled = true;
  try {
    if (state.authMode === "register") {
      await api("/api/users", { method: "POST", body: JSON.stringify({ username: values.get("username"), email: values.get("email"), password: values.get("password") }) });
    }
    const username = state.authMode === "register" ? values.get("username") : values.get("loginName");
    const result = await api("/api/auth/login", { method: "POST", body: JSON.stringify({ username, password: values.get("password") }) });
    state.token = result.accessToken; localStorage.setItem("liteoss.token", state.token);
    state.user = await api("/api/users/me"); setAccount(state.user); hideAuth(); await loadBuckets(); showToast("登录成功");
  } catch (err) { error.textContent = err.message; }
  finally { button.disabled = false; }
});
$("#newBucketButton").addEventListener("click", openCreateBucket);
$("#overviewButton").addEventListener("click", () => { state.activeBucketId = null; state.objects = []; state.nextBefore = null; renderSidebar(); renderWorkspace(); });
$("#bucketList").addEventListener("click", event => { const button = event.target.closest("[data-bucket-id]"); if (button) selectBucket(button.dataset.bucketId); });
$("#modalClose").addEventListener("click", closeModal);
$("#modalBackdrop").addEventListener("click", event => { if (event.target === $("#modalBackdrop")) closeModal(); });
$("#logoutButton").addEventListener("click", async () => {
  try { await api("/api/auth/logout", { method: "POST" }); } catch (_) {}
  state.token = null; state.user = null; state.buckets = []; state.activeBucketId = null; state.objects = []; state.nextBefore = null; localStorage.removeItem("liteoss.token"); showAuth();
});
$("#accountButton").addEventListener("click", () => { if (state.token) showToast(`当前账户：${state.user?.username || "LiteOSS 用户"}`); });
bootstrap();
