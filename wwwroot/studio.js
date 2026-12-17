const abc = "ABCDEFGH",
  coordinate = (m) => abc[m.col - 1] + m.row;
let heat = false;
const strategyStyles = {
  balanced: ["Cân bằng giữa điểm, combo và khoảng trống.", "#3459e6"],
  combo: ["Ưu tiên duy trì chuỗi xóa dòng.", "#c34713"],
  score: ["Tập trung vào số điểm dự kiến.", "#976300"],
  survival: ["Giữ chỗ cho các khối tiếp theo.", "#087452"],
  custom: ["Điều chỉnh 11 trọng số đánh giá.", "#7740ce"],
};
$("letters").innerHTML = [...abc].map((x) => "<span>" + x + "</span>").join("");
$("numbers").innerHTML = [..."12345678"]
  .map((x) => "<span>" + x + "</span>")
  .join("");
$("drop").onclick = () => $("file").click();
$("points").onclick = () => {
  modal(
    "Trạng thái lượt",
    '<form id="scores">' +
      numberField("Điểm hiện tại", "newScore", num("score"), 0, 1e12) +
      numberField("Combo", "newCombo", num("combo"), 0, 100000) +
      numberField(
        "Số lần liên tiếp chưa xóa dòng",
        "newMiss",
        num("miss"),
        0,
        10,
      ) +
      '<button class="primary wide">Cập nhật</button></form>',
  );
  $("scores").onsubmit = (e) => {
    e.preventDefault();
    snapshot();
    fields({
      score: num("newScore"),
      combo: num("newCombo"),
      miss: num("newMiss"),
    });
    closeModal();
    invalidate();
  };
};
$("strategy").onclick = () => {
  modal(
    "Tinh chỉnh gợi ý",
    "<p>Khi nhiều nước cùng giữ combo và đạt cùng điểm, dùng chiến thuật dưới đây để chọn một nước.</p>" +
      [...$("mode").options]
        .map((o) => {
          const [desc] = strategyStyles[o.value];
          return (
            '<button data-choice="' +
            o.value +
            '" class="option ' +
            (o.selected ? "active" : "") +
            '"><span>' +
            o.textContent +
            "<small>" +
            desc +
            "</small></span></button>"
          );
        })
        .join("") +
      '<label>Độ sâu tìm kiếm<select id="chooseDepth">' +
      $("depth").innerHTML +
      "</select></label>",
  );
  $("chooseDepth").value = $("depth").value;
  $("chooseDepth").onchange = () => {
    $("depth").value = $("chooseDepth").value;
    invalidate();
  };
  $("body").onclick = (e) => {
    const b = e.target.closest("[data-choice]");
    if (!b) return;
    $("mode").value = b.dataset.choice;
    closeModal();
    $("mode").onchange();
  };
};
function showNumbers() {
  const s = current()?.steps[cursor - 1];
  $("scoreText").textContent = (s?.score ?? num("score")).toLocaleString("vi");
  $("comboText").textContent = "×" + (s?.combo ?? num("combo"));
}
function layer(bits) {
  const counts = Array(64).fill(0);
  for (const code of library) {
    for (let j = 0; j < 64; j++) {
      const cells = indices(code, j >> 3, j % 8);
      if (cells.every((i) => bits[i] === "0"))
        for (const i of cells) counts[i]++;
    }
  }
  const max = Math.max(1, ...counts);
  for (let i = 0; i < 64; i++)
    if (bits[i] === "0") {
      const c = $("board").children[i],
        v = counts[i] / max;
      c.style.setProperty(
        "--heat",
        "hsl(" +
          Math.round(18 + 145 * v) +
          " 78% " +
          Math.round(78 - 17 * v) +
          "%)",
      );
      c.title += " · " + counts[i] + " cách đặt";
    }
}
$("heat").onclick = () => {
  heat = !heat;
  $("heat").classList.toggle("active", heat);
  $("heat").setAttribute("aria-pressed", String(heat));
  $("legend").hidden = !heat;
  paint();
};
function studio(p) {
  document.body.classList.toggle("guiding", !!p);
  document.body.classList.toggle("autoplay", bot);
  document.body.classList.toggle("simulating", sim);
  const mode = $("mode"),
    [, accent] = strategyStyles[mode.value];
  document.documentElement.style.setProperty("--accent", accent);
  $("strategy").innerHTML =
    ["Nhanh", "Thông minh", "Chuyên sâu"][num("depth")] + icon("chevron-down");
  $("strategy").title = $("depth").selectedOptions[0].textContent;
  $("solve").textContent = "Tìm nước đi";
  $("hint").textContent = sim
    ? "Chọn khối rồi chọn ô đặt"
    : "Nhấn để đổi hình, kéo để đặt.";
  $("reset").lastChild.textContent = sim ? "Ván mới" : "Xóa bàn";
  $("title").innerHTML = sim
    ? "Mô phỏng <em>ván chơi</em>"
    : "Tìm nước đi<br><em>tốt nhất</em>";
  $("guide").innerHTML = "";
  $("trayTitle").querySelector("h2").textContent = p
    ? "Thứ tự đặt"
    : "Khối chờ";
  showNumbers();
  if (!p) {
    $("result").innerHTML = result
      ? "Hết nước đi. Không khối nào còn chỗ đặt."
      : "";
    return;
  }
  const s = active();
  $("title").innerHTML = s
    ? "Đặt khối " +
      (s.label ?? abc[s.move.index]) +
      "<br>vào <em>" +
      coordinate(s.move) +
      "</em>"
    : "Đã xem <em>" + p.steps.length + " bước</em>";
  const initialCombo = num("combo");
  const kept = initialCombo > 0 && p.steps.every((step) => step.combo > 0);
  const status =
    initialCombo === 0
      ? p.combo > 0
        ? "Tạo combo"
        : "Chưa tạo được combo"
      : kept
        ? "Giữ combo"
        : "Mất combo ban đầu";
  const gained = (p.score - num("score")).toLocaleString("vi");
  $("guide").innerHTML =
    '<div class="forecast"><div class="gain"><span>Điểm thêm</span><b>+' +
    gained +
    "</b></div>" +
    '<div class="outcome' +
    (initialCombo && !kept ? " lost" : "") +
    '"><span>' +
    status +
    "</span><b>×" +
    p.combo +
    "</b></div>" +
    "<div><span>Xóa dòng</span><b>" +
    p.lines +
    "</b></div></div>" +
    (p.steps.length < blocks.length
      ? "<p>Chỉ đặt được " + p.steps.length + "/" + blocks.length + " khối.</p>"
      : "") +
    '<button class="wide" id="back">Sửa bàn cờ</button>';
  $("back").onclick = invalidate;
  const risk = p.survival ?? p.mobility;
  const lines = s
    ? [
        ...s.rows.map((r) => "hàng " + r),
        ...s.cols.map((c) => "cột " + abc[c - 1]),
      ]
    : [];
  const why = s
    ? lines.length
      ? "Xóa " + lines.join(", ") + " · Combo ×" + s.combo
      : "Giữ lại " + [...s.after].filter((c) => c === "0").length + " ô trống"
    : "Hoàn tất phương án";
  $("result").innerHTML =
    '<div id="steps">' +
    p.steps
      .map(
        (st, i) =>
          '<button class="step ' +
          (cursor === i ? "active" : "") +
          (unsure.includes(st.move.index) ? " uncertain" : "") +
          '" data-step="' +
          i +
          '" aria-label="Bước ' +
          (i + 1) +
          " khối " +
          (st.label ?? abc[st.move.index]) +
          " vào " +
          coordinate(st.move) +
          '"><em>' +
          (cursor > i ? icon("check") : i + 1) +
          "</em>" +
          mini(st.block, st.label ? abc.indexOf(st.label) : st.move.index, 8) +
          "<span>Khối " +
          (st.label ?? abc[st.move.index]) +
          "</span><b>" +
          coordinate(st.move) +
          "</b></button>",
      )
      .join("") +
    '</div><div class="pair"><button id="prev">' +
    'Trước</button><button id="play">' +
    (playing ? "Dừng" : "Phát") +
    '</button><button id="next">Sau' +
    '</button></div><button id="apply" class="primary">' +
    (s
      ? cursor
        ? "Áp dụng đến bước " + (cursor + 1)
        : "Đã đặt khối này"
      : "Áp dụng cả lượt") +
    "</button>" +
    (result.timedOut ? "<p>Hết giờ. Kết quả tạm.</p>" : "");
  const explanation =
    "<p>Ưu tiên đặt hết khối, giữ chuỗi combo liên tục, rồi tối đa điểm lượt này. Chiến thuật phân hạng khi kết quả bằng nhau.</p><p>Đặt được " +
    p.steps.length +
    "/" +
    blocks.length +
    " khối, thêm " +
    (p.score - num("score")) +
    " điểm. " +
    p.reason +
    "</p><small>Fitness " +
    p.fitness.toFixed(2) +
    " · " +
    (risk * 100).toFixed(0) +
    "% " +
    (p.survival == null ? "linh hoạt" : "sống sót mô phỏng") +
    " · " +
    result.states.toLocaleString("vi") +
    " trạng thái · " +
    Math.round(result.ms) +
    " ms</small>";
  const info = document.createElement("p");
  info.textContent = why;
  info.className = "stepNote";
  $("guide").prepend(info);
  const reason = document.createElement("button");
  reason.className = "reason";
  reason.textContent = "Chi tiết tính điểm";
  reason.onclick = () => modal(reason.textContent, explanation);
  $("guide").append(reason);
}
$("board").onkeydown = (e) => {
  const i = +e.target.dataset.cell;
  const offset = { ArrowUp: -8, ArrowDown: 8, ArrowLeft: -1, ArrowRight: 1 }[
    e.key
  ];
  if (offset) {
    e.preventDefault();
    const next = $("board").children[i + offset];
    if (next) {
      e.target.tabIndex = -1;
      next.tabIndex = 0;
      next.focus();
    }
  } else if (["Enter", " "].includes(e.key) && !bot) {
    e.preventDefault();
    if (selected >= 0) place(selected, i);
    else if (!sim) {
      snapshot();
      invalidate();
      mark(i, board[i] === "1" ? "0" : "1");
    }
  }
};
$("hand").addEventListener("click", (e) => {
  const b = e.target.closest("button[data-id]");
  if (!b || e.detail !== 0 || bot) return;
  if (sim) {
    invalidate();
    selected = +b.dataset.id;
    render();
  } else edit(+b.dataset.id);
});
$("board").onmouseover = (e) => {
  const step = active();
  if (step && e.target.classList.contains("ghost"))
    [...$("board").children].forEach((c, i) =>
      c.classList.toggle(
        "line",
        step.rows.includes((i >> 3) + 1) || step.cols.includes((i % 8) + 1),
      ),
    );
};
$("board").onmouseout = () =>
  document
    .querySelectorAll(".cell.line")
    .forEach((c) => c.classList.remove("line"));
