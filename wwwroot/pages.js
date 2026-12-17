function tune() {
  let w = (
    $("mode").value == "custom" ? weights : modes[$("mode").value]
  ).slice();
  modal(
    "Trọng số Fitness",
    "<p>Trọng số được chuẩn hóa theo tổng khi phân tích.</p>" +
      [
        "Điểm",
        "Combo",
        "Dòng xóa",
        "Ô trống",
        "Dọn sạch",
        "Linh hoạt",
        "Tiềm năng combo",
        "Vùng trống lớn",
        "Phạt ô cô lập",
        "Phạt phân mảnh",
        "Phạt rủi ro",
      ]
        .map(
          (k, i) =>
            "<label>" +
            k +
            " <output>" +
            Math.round(w[i]) +
            '</output><input type="range" min="0" max="100" value="' +
            Math.round(w[i]) +
            '"></label>',
        )
        .join("") +
      '<button class="primary wide" id="save">Lưu và sử dụng</button>',
  );
  let sliders = [...$("body").querySelectorAll("input")];
  sliders.forEach(
    (s) => (s.oninput = () => (s.previousElementSibling.value = s.value)),
  );
  $("save").onclick = async () => {
    weights = await api(
      "settings/weights",
      sliders.map((s) => +s.value),
    );
    $("mode").value = "custom";
    closeModal();
    invalidate();
  };
}
$("tune").onclick = tune;
function numberField(label, id, value, min, max) {
  return (
    "<label>" +
    label +
    '<input type="number" required id="' +
    id +
    '" min="' +
    min +
    '" max="' +
    max +
    '" value="' +
    value +
    '"></label>'
  );
}
$("settings").onclick = () => {
  modal(
    "Cài đặt luật chơi",
    '<form id="config">' +
      numberField(
        "Số lần không xóa làm mất combo",
        "break",
        rules.break,
        1,
        10,
      ) +
      numberField("Điểm mỗi ô", "cell", rules.cell, 0, 100) +
      numberField("Điểm dòng × số dòng² × combo", "line", rules.line, 0, 100) +
      numberField("Thưởng dọn sạch", "clear", rules.clear, 0, 10000) +
      numberField(
        "Giới hạn phân tích (ms)",
        "limit",
        localStorage.limit || 5000,
        100,
        30000,
      ) +
      '<button class="primary wide">Lưu cài đặt</button></form>',
  );
  $("config").onsubmit = (e) => {
    e.preventDefault();
    rules = {
      break: num("break"),
      line: num("line"),
      cell: num("cell"),
      clear: num("clear"),
    };
    localStorage.rules = JSON.stringify(rules);
    localStorage.limit = num("limit");
    closeModal();
    invalidate();
  };
};
function page(game) {
  stop();
  sim = game;
  selected = -1;
  $("manual").hidden = game;
  $("game").hidden = !game;
  $("demo").hidden = game;
  $("solver").classList.toggle("active", !game);
  $("sim").classList.toggle("active", game);

  $("help").textContent = game
    ? "Chọn khối và ô neo, hoặc kéo khối lên bàn."
    : "Nhập bàn cờ và ba khối để tìm thứ tự đặt phù hợp.";
  $("hint").textContent = game ? "Chọn rồi đặt" : "Chọn để đổi hình";
}
let saved;
async function switchPage(game) {
  if (game && !sim)
    saved = structuredClone({
      ...input(),
      colors,
      uncertain,
      unsure,
      confirmed,
      result,
      cursor,
      undo,
    });
  page(game);
  if (game) return newGame();
  if (saved) {
    ({
      board,
      blocks,
      colors,
      uncertain,
      unsure,
      confirmed,
      result,
      cursor,
      undo,
    } = saved);
    fields(saved);
    $("mode").value = saved.mode;
    $("depth").value = saved.depth;
    selected = -1;
    saved = null;
    render();
  } else {
    init(true);
  }
}
async function newGame() {
  init(false);
  draw();
  render();
}
$("fresh").onclick = $("seed").onchange = newGame;
$("solver").onclick = () => {
  if (sim) switchPage(false);
  else if (current()) invalidate();
};
$("sim").onclick = () => {
  if (!sim) switchPage(true);
};
$("bot").onclick = async () => {
  if (bot) {
    invalidate();
    return;
  }
  invalidate();
  bot = true;
  $("bot").textContent = "Dừng";
  const id = epoch;
  controller = new AbortController();
  try {
    while (id == epoch) {
      const res = await api("solver/analyze", input(), controller.signal);
      if (id != epoch) break;
      result = res;
      render();
      if (!current()) break;
      const steps = current().steps;
      for (cursor = 0; cursor < steps.length; cursor++) {
        render();
        await wait(num("speed"));
        if (id != epoch) return;
        paint(active().placed, active(), true);
        await wait(380);
        if (id != epoch) return;
      }
      await applySteps(steps, true);
    }
  } finally {
    if (id == epoch) {
      stop();
      render();
    }
  }
};
const fmt = (x) => Number(x.toFixed(2)).toLocaleString("vi");
function report(b) {
  return (
    "<p><b>" +
    ($("mode").querySelector('[value="' + b.config.mode + '"]')?.textContent ||
      "Khác") +
    " · Seed " +
    b.config.seed +
    " · " +
    b.config.games +
    " ván × tối đa " +
    b.config.turns +
    " lượt</b><br>Trung bình " +
    fmt(b.avg) +
    " điểm · Cao nhất " +
    b.max +
    "<br>" +
    fmt(b.hands) +
    " lượt hoàn tất · " +
    fmt(b.lines) +
    " dòng mỗi ván<br>Combo TB " +
    fmt(b.combo) +
    " · Dài nhất " +
    b.peak +
    " · Dọn sạch " +
    b.clears +
    " lần</p>"
  );
}
$("stats").onclick = async () => {
  let s = await api("statistics");
  modal(
    "Thống kê phiên hiện tại",
    "<p>" +
      s.count +
      " lần phân tích · " +
      fmt(s.ms) +
      " ms trung bình<br>" +
      fmt(s.states) +
      " trạng thái · Điểm dự kiến cao nhất " +
      s.max +
      "<br>" +
      fmt(s.complete * 100) +
      "% lượt đặt hết khối</p>",
  );
};
$("batch").onclick = () => {
  stop();
  modal(
    "So sánh chiến thuật",
    '<form id="compare">' +
      numberField("Số ván", "games", 2, 1, 30) +
      numberField("Giới hạn lượt mỗi ván", "turns", 6, 1, 100) +
      "<p>Chạy nhanh với cùng seed cho các chiến thuật đã chọn.</p>" +
      [...$("mode").options]
        .map(
          (o) =>
            '<label><input style="width:auto" type="checkbox" value="' +
            o.value +
            '" ' +
            (["balanced", "survival"].includes(o.value) ? "checked" : "") +
            "> " +
            o.textContent +
            "</label>",
        )
        .join("") +
      '<button class="primary wide">Bắt đầu</button></form><div id="reports"></div>',
  );
  $("compare").onsubmit = async (e) => {
    e.preventDefault();
    const f = $("compare"),
      r = $("reports"),
      c = new AbortController();
    document
      .querySelector("dialog")
      .addEventListener("close", () => c.abort(), { once: true });
    f.querySelector("button").disabled = true;
    r.innerHTML = "<progress></progress>";
    try {
      for (let o of f.querySelectorAll(":checked")) {
        let b = await api(
          "simulation/batch",
          {
            seed: num("seed"),
            games: num("games"),
            turns: num("turns"),
            mode: o.value,
            weights,
            rules,
          },
          c.signal,
        );
        r.insertAdjacentHTML("beforeend", report(b));
      }
    } finally {
      r.querySelector("progress")?.remove();
      f.querySelector("button").disabled = false;
    }
  };
};
async function recognize(file) {
  if (!file || sim) return;
  if (file.size > 9900000) return tell("Ảnh cần nhỏ hơn 9,9 MB.");
  invalidate();
  let id = epoch;
  controller = new AbortController();
  const previewUrl = URL.createObjectURL(file);
  $("preview").src = previewUrl;
  $("scanning").hidden = false;
  $("solve").textContent = "Hủy đọc ảnh";
  $("result").innerHTML = "<progress></progress><p>Đang đọc ảnh trên máy…</p>";
  try {
    let d = await api("board/recognize", file, controller.signal);
    if (epoch != id) return;
    const slots = [0, 1, 2].filter((i) => !d.empty?.includes(i));
    if (
      !slots.length ||
      slots.some((i) => !d.blocks[i]) ||
      d.uncertain.length > 12
    )
      throw Error(
        "Chưa đọc rõ bàn hoặc khối. Chọn ảnh dọc có cả bàn và khay khối.",
      );
    snapshot();
    board = d.board;
    colors = Array(64).fill(0);
    blocks = slots.map((i) => d.blocks[i]);
    uncertain = d.uncertain;
    unsure = slots.flatMap((slot, i) => (d.unsure.includes(slot) ? [i] : []));
    confirmed = blocks.map((_, i) => !unsure.includes(i));
    fields(d);
  } finally {
    URL.revokeObjectURL(previewUrl);
    if (id == epoch) {
      stop();
      render();
    }
  }
  await solve();
  if (unsure.length || uncertain.length)
    tell("Kiểm tra phần viền cam nếu gợi ý chưa khớp.");
}
$("file").onchange = (e) => {
  recognize(e.target.files[0]);
  e.target.value = "";
};
window.ondragover = (e) => e.preventDefault();
window.ondrop = (e) => {
  e.preventDefault();
  recognize(e.dataTransfer.files[0]);
};
window.onpaste = (e) => {
  if (e.clipboardData.files.length) recognize(e.clipboardData.files[0]);
};
async function boot() {
  $("board").innerHTML = Array.from(
    { length: 64 },
    (_, i) =>
      '<div class="cell" data-cell="' +
      i +
      '" title="H' +
      ((i >> 3) + 1) +
      " C" +
      ((i % 8) + 1) +
      '"></div>',
  ).join("");
  if (location.protocol === "file:") {
    $("help").hidden = false;
    $("online").textContent = "Chưa kết nối";
    $("help").textContent =
      "Chạy BlockIQ.cmd rồi mở http://localhost:5023 để sử dụng ứng dụng.";
    return;
  }
  [...$("board").children].forEach((c, i) => {
    c.tabIndex = i === 0 ? 0 : -1;
    c.setAttribute("role", "button");
  });
  let cache;
  try {
    cache = JSON.parse(localStorage.getItem("blockiq.boot"));
  } catch {}
  const [shapes, presets, stored] = await Promise.allSettled(
    ["blocks", "strategies", "settings/weights"].map((path) => api(path)),
  );
  library = shapes.value ?? cache?.library;
  modes = presets.value ?? cache?.modes;
  if (!library || !modes) {
    $("help").hidden = false;
    $("online").textContent = "Đang thử lại";
    $("help").textContent = "Đang tải thư viện khối. Hãy kiểm tra BlockIQ.cmd.";
    setTimeout(boot, 4500);
    return;
  }
  weights = stored.value?.[0]?.data ?? cache?.weights ?? modes.balanced;
  try {
    localStorage.setItem(
      "blockiq.boot",
      JSON.stringify({ library, modes, weights }),
    );
  } catch {}
  $("help").hidden = true;
  monitorServer();
  await switchPage(false);
}
boot();
