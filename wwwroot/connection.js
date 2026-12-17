// Retry only reads and previews to avoid repeating a completed operation.
let connected = null, probing = false, lastReply = 0;
const reconnectHint = "Mất kết nối. Chạy lại BlockIQ.cmd và giữ tab này mở. Bạn vẫn có thể đặt khối.";
function connection(ok) {
  if (ok) lastReply = Date.now();
  if (ok === connected) return;
  const wasDown = connected === false;
  connected = ok;
  const badge = document.getElementById("online");
  badge.textContent = ok ? "Cục bộ" : "Ngoại tuyến";
  badge.classList.toggle("offline",!ok);
  badge.title = ok ? "Đã kết nối BlockIQ" : reconnectHint;
  if (ok && wasDown) tell("Đã kết nối lại. Bạn có thể phân tích tiếp.");
  if (!ok) tell(reconnectHint);
}
async function api(path, data, signal, probe = false) {
  const read = data === undefined;
  const repeat = !probe && (read || path === "solver/preview");
  const timeout = probe ? 2500 : path === "simulation/batch" ? 1800000 :
    path === "board/recognize" ? 55000 : path.startsWith("solver/") ?
    Math.max(15000, (data?.limit || 5000) + 10000) : 8000;
  const opts = {
    method: read ? "GET" : path === "settings/weights" ? "PUT" : "POST",
    headers: data instanceof Blob ? {} : {"Content-Type":"application/json"},
    body: data instanceof Blob ? data : JSON.stringify(data),
    cache: "no-store"
  };
  for (let attempt = 0; ; attempt++) {
    const abort = new AbortController();
    const cancel = () => abort.abort();
    signal?.throwIfAborted();
    signal?.addEventListener("abort", cancel, {once:true});
    const timer = setTimeout(cancel, timeout);
    const start = Date.now();
    let response, raw;
    try {
      response = await fetch("/api/" + path, {...opts, signal:abort.signal});
      raw = await response.text();
    } catch (error) {
      if (signal?.aborted) throw signal.reason;
      if (abort.signal.aborted)
        throw Error("Máy chủ phản hồi quá lâu. Hãy thử lại hoặc giảm độ sâu phân tích.");
      if (repeat && !attempt) { await wait(350); continue; }
      if (lastReply <= start) connection(false);
      throw Error(reconnectHint);
    } finally {
      clearTimeout(timer);
      signal?.removeEventListener("abort", cancel);
    }
    if (!attempt && repeat && [502,503,504].includes(response.status)) {
      await wait(400);
      continue;
    }
    let value;
    try { value = JSON.parse(raw); } catch { value = null; }
    if (!response.ok) {
      if (response.status === 413) throw Error("Ảnh quá lớn. Hãy chọn ảnh dưới 9,9 MB.");
      throw Error(value?.error || (response.status >= 500 ?
        "Máy chủ gặp lỗi ("+response.status+"). Vui lòng thử lại." :
        "Kiểm tra dữ liệu nhập ("+response.status+")."));
    }
    if (value == null || (path === "blocks" && !Array.isArray(value)))
      throw Error("Phản hồi không hợp lệ. Kiểm tra địa chỉ của BlockIQ.");
    connection(true);
    return value;
  }
}
async function probeServer() {
  if (probing || document.hidden || location.protocol === "file:") return;
  probing = true;
  const started = Date.now();
  try {
    await api("blocks", undefined, undefined, true);
  } catch {
    if (lastReply <= started) connection(false);
  } finally { probing = false; }
}
function monitorServer() {
  setInterval(() => {
    if (!connected || Date.now() - lastReply > 15000) probeServer();
  }, 5000);
  window.addEventListener("online", probeServer);
  document.addEventListener("visibilitychange", probeServer);
}
window.onunhandledrejection = (event) => {
  const error = event.reason;
  if (error?.name === "AbortError") { event.preventDefault(); return; }
  if (!(error instanceof Error) || error instanceof TypeError || error instanceof ReferenceError) return;
  event.preventDefault();
  if (!document.querySelector("dialog").open) return tell(error.message);
  const area = document.getElementById("body");
  const note = area.querySelector("[role=alert]") || document.createElement("p");
  note.setAttribute("role","alert");
  note.textContent = error.message;
  area.prepend(note);
};
