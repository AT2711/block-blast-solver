const $ = (id) => document.getElementById(id),
  num = (id) => Number($(id).value),
  wait = (ms) => new Promise((r) => setTimeout(r, ms));
const palette = [
  "#5489fb",
  "#ad72f7",
  "#ffac3d",
  "#37c8a0",
  "#fa6d79",
  "#40b6e9",
];
let board,
  blocks,
  colors,
  library,
  modes,
  weights,
  rules = JSON.parse(localStorage.rules || "null") || {
    break: 3,
    cell: 1,
    line: 10,
    clear: 100,
  };
let result,
  cursor = 0,
  undo = [],
  uncertain = [],
  unsure = [],
  sim = false,
  turn = 0,
  lines = 0,
  selected = -1,
  bot = false,
  epoch = 0,
  controller,
  toast,
  playing = false,
  drag;
const blank = "0".repeat(64),
  defaults = ["111/010", "10/10/11", "11/11"];
// Session-only evidence. A suggested or demo piece never votes for itself.
let confirmed = [],
  frequencies = new Map();
function suggestHand() {
  // Weak prior from the iPhone sample linked in README. Split bars equally.
  const prior = new Map([
    ["111/111/111", 0.84],
    ["11111", 0.675],
    ["1/1/1/1/1", 0.675],
  ]);
  const ranked = library.map((code) => ({
    code,
    fits: !noMoves(board, [code]),
    weight: (frequencies.get(code) || 0) + (prior.get(code) || 0),
  }));
  ranked.sort((a, b) => Number(b.fits) - Number(a.fits) || b.weight - a.weight);
  return ranked.slice(0, 3).map((item) => item.code);
}
function tell(text) {
  clearTimeout(toast);
  $("notice").textContent = text;
  $("notice").hidden = false;
  toast = setTimeout(() => ($("notice").hidden = true), 4400);
}
function modal(title, html) {
  $("body").onclick = null;
  $("heading").textContent = title;
  $("body").innerHTML = html;
  document.querySelector("dialog").showModal();
}
const closeModal = () => document.querySelector("dialog").close();
$("close").onclick = closeModal;
function mini(code, i, size = 13) {
  let a = code.split("/"),
    w = a[0].length;
  return (
    '<div class="mini" data-height="' +
    a.length +
    '" style="--cols:' +
    w +
    ";--color:" +
    palette[i % 6] +
    ";--size:" +
    size +
    'px">' +
    [...a.join("")]
      .map((x) => '<i class="' + (x == "1" ? "on" : "") + '"></i>')
      .join("") +
    "</div>"
  );
}
function input() {
  return {
    board,
    blocks,
    score: num("score"),
    combo: num("combo"),
    miss: num("miss"),
    mode: $("mode").value,
    depth: num("depth"),
    rules,
    weights,
    limit: Number(localStorage.limit || 5000),
  };
}
function snapshot() {
  undo.push(
    structuredClone({
      ...input(),
      turn,
      lines,
      colors,
      uncertain,
      unsure,
      confirmed,
      frequencies,
    }),
  );
  if (undo.length > 80) undo.shift();
}
function fields(d) {
  for (let key of ["score", "combo", "miss"]) $(key).value = d[key] || 0;
}
function stop() {
  epoch++;
  playing = bot = false;
  $("bot").textContent = "Tự chơi";
  controller?.abort();
  controller = null;
  $("solve").textContent = "Tìm nước đi";
  $("scanning").hidden = true;
}
function invalidate() {
  stop();
  result = null;
  cursor = 0;
  selected = -1;
  render();
}
function init(sample) {
  stop();
  undo = [];
  turn = lines = 0;
  uncertain = [];
  unsure = [];
  const pattern = sample
    ? "1100002201100022033300000330440055504400550000660003306611033000"
    : blank;
  board = pattern.replace(/[1-6]/g, "1");
  colors = [...pattern].map((x) => Math.max(0, +x - 1));
  blocks = [...defaults];
  confirmed = blocks.map(() => false);
  fields(sample ? { score: 1240, combo: 2, miss: 1 } : {});
  invalidate();
}
const current = () => result?.plans[0],
  active = () => current()?.steps[cursor];
function indices(code, row, col) {
  let cells = [];
  code.split("/").forEach((s, y) =>
    [...s].forEach((c, x) => {
      if (c == "1")
        cells.push(row + y >= 8 || col + x >= 8 ? -1 : 8 * (row + y) + col + x);
    }),
  );
  return cells;
}
function paint(
  bits = active()?.before || current()?.steps.at(-1)?.after || board,
  ghost = active(),
  highlight = false,
) {
  const shade = colors.slice();
  for (const s of current()?.steps.slice(0, cursor) || [])
    indices(s.block, s.move.row - 1, s.move.col - 1).forEach(
      (i) => (shade[i] = s.label ? abc.indexOf(s.label) : s.move.index),
    );
  const mark = ghost
    ? indices(ghost.block, ghost.move.row - 1, ghost.move.col - 1)
    : [];
  $("empty").textContent =
    [...bits].filter((x) => x == "0").length + " ô trống";
  for (let i = 0; i < 64; i++) {
    const cell = $("board").children[i],
      on = bits[i] == "1",
      hint = mark.includes(i);
    cell.style.removeProperty("--heat");
    cell.title =
      abc[i % 8] +
      ((i >> 3) + 1) +
      (on ? " · Đã đặt" : hint ? " · Gợi ý" : " · Trống");
    cell.setAttribute("aria-label", cell.title);
    cell.className =
      "cell" +
      (on ? " filled" : "") +
      (hint && !highlight ? " ghost" : "") +
      (uncertain.includes(i) ? " uncertain" : "") +
      (highlight &&
      (ghost.rows.includes(1 + (i >> 3)) || ghost.cols.includes(1 + (i % 8)))
        ? " flash"
        : "");
    cell.style.setProperty(
      "--color",
      palette[
        hint
          ? ghost.label
            ? abc.indexOf(ghost.label)
            : ghost.move.index
          : shade[i] || 0
      ],
    );
    cell.textContent = hint && !highlight && i == mark[0] ? cursor + 1 : "";
  }
  if (heat && !highlight) layer(bits);
}
function render() {
  paint();
  $("undo").disabled = !undo.length;
  $("counter").textContent =
    "Đã xong " + turn + " lượt · Xóa " + lines + " dòng";
  $("hand").innerHTML = blocks
    .map(
      (b, i) =>
        '<button data-id="' +
        i +
        '" class="' +
        (i == selected ? "selected " : "") +
        (unsure.includes(i) ? "uncertain" : "") +
        '" ' +
        (current()
          ?.steps.slice(0, cursor)
          .some((s) => s.move.index == i)
          ? "disabled"
          : "") +
        "><small>" +
        abc[i] +
        "</small>" +
        mini(b, i, 18) +
        "</button>",
    )
    .join("");
  const p = current();
  studio(p);
  if (!p) return;
  $("prev").disabled = !cursor;
  $("next").disabled = !active();
  $("prev").onclick = () => go(cursor - 1);
  $("next").onclick = () => advance();
  $("play").onclick = async () => {
    if (playing) {
      go(cursor);
      return;
    }
    if (!active()) cursor = 0;
    playing = true;
    let id = epoch;
    render();
    while (active() && id == epoch) {
      await wait(780);
      if (id == epoch) await advance();
    }
    if (id == epoch) {
      playing = false;
      render();
    }
  };
  $("apply").onclick = () => {
    const accepted = p.steps.slice(0, cursor + 1);
    const rest = p.steps.slice(accepted.length);
    const hand = blocks
      .map((_, i) => i)
      .filter((i) => !accepted.some((s) => s.move.index === i));
    const previous = result;
    applySteps(accepted);
    if (rest.length) {
      const steps = rest.map((s) => ({
        ...s,
        label: s.label ?? abc[s.move.index],
        move: { ...s.move, index: hand.indexOf(s.move.index) },
      }));
      const lines = steps.reduce(
        (n, s) => n + s.rows.length + s.cols.length,
        0,
      );
      result = {
        ...previous,
        plans: [
          {
            ...p,
            steps,
            lines,
            reason:
              "Còn " +
              lines +
              " dòng sẽ xóa, kết thúc với " +
              p.empty +
              " ô trống.",
          },
        ],
      };
      render();
    }
  };
}
function go(n) {
  stop();
  cursor = n;
  render();
}
async function advance() {
  const s = active(),
    id = epoch,
    at = cursor;
  if (!s) return;
  paint(s.placed, s, true);
  await wait(460);
  if (id == epoch && at == cursor) {
    cursor++;
    render();
  }
}
$("result").onclick = (e) => {
  const b = e.target.closest("button");
  if (!b) return;
  if (!bot && b.dataset.step != null) go(+b.dataset.step);
};
async function solve() {
  if (controller) {
    invalidate();
    return;
  }
  invalidate();
  const id = epoch;
  controller = new AbortController();
  $("solve").textContent = "Hủy phân tích";
  $("result").innerHTML =
    "<progress></progress><p>Đang duyệt các vị trí hợp lệ…</p>";
  try {
    const r = await api("solver/analyze", input(), controller.signal);
    if (epoch == id) result = r;
  } finally {
    if (epoch == id) {
      stop();
      render();
    }
  }
}
$("solve").onclick = solve;
function draw() {
  blocks = seededHand(num("seed"), turn, library);
}
async function applySteps(steps, auto = false) {
  if (!auto) stop();
  snapshot();
  for (const s of steps) {
    indices(s.block, s.move.row - 1, s.move.col - 1).forEach(
      (i) => (colors[i] = s.label ? abc.indexOf(s.label) : s.move.index),
    );
    lines += s.rows.length + s.cols.length;
    board = s.after;
    fields(s);
  }
  const remaining = (_, i) => !steps.some((s) => s.move.index === i);
  if (!sim) {
    for (const { move, block } of steps) {
      if (confirmed[move.index] && library.includes(block))
        frequencies.set(block, (frequencies.get(block) || 0) + 1);
    }
    confirmed = confirmed.filter(remaining);
    unsure = blocks
      .map((_, i) => unsure.includes(i))
      .filter(remaining)
      .flatMap((flag, i) => (flag ? [i] : []));
  }
  blocks = blocks.filter(remaining);
  uncertain = [];
  result = null;
  cursor = 0;
  selected = -1;
  if (!blocks.length) {
    if (sim) {
      turn++;
      draw();
    } else {
      blocks = suggestHand();
      confirmed = blocks.map(() => false);
      tell("Đã gợi ý 3 khối mới. Nhấn từng khối để đổi.");
    }
  }
  render();
  const lastStep = steps.at(-1);
  indices(lastStep.block, lastStep.move.row - 1, lastStep.move.col - 1).forEach(
    (i) => $("board").children[i].classList.add("pop"),
  );
  if (sim && !auto && blocks.length && noMoves(board, blocks)) {
    tell("Hết nước đi!");
    result = { plans: [], ms: 0 };
    render();
  }
}
$("undo").onclick = () => {
  const d = undo.pop();
  if (!d) return;
  ({
    board,
    blocks,
    turn,
    lines,
    colors,
    unsure,
    uncertain,
    confirmed,
    frequencies,
  } = d);
  fields(d);
  invalidate();
};
$("reset").onclick = () => (sim ? newGame() : init(false));
$("demo").onclick = () => switchPage(false);
for (let id of ["score", "combo", "miss", "mode", "depth"])
  $(id).onchange = () => {
    invalidate();
    if (id == "mode" && $("mode").value == "custom") tune();
  };
function cellAt(e) {
  let node = document.elementFromPoint(e.clientX, e.clientY);
  return node?.dataset.cell == null ? -1 : +node.dataset.cell;
}
function mark(i, v) {
  board = board.slice(0, i) + v + board.slice(i + 1);
  colors[i] = 0;
  uncertain = uncertain.filter((x) => x != i);
  paint();
}
$("board").onpointerdown = (e) => {
  const i = cellAt(e);
  if (i < 0 || bot || e.button != 0) return;
  if (selected >= 0) {
    place(selected, i);
    return;
  }
  if (current()) return tell("Chọn Sửa bàn cờ để thay đổi trạng thái.");
  if (sim) return tell("Chọn khối trước khi đặt.");
  snapshot();
  invalidate();
  drag = { value: board[i] == "1" ? "0" : "1" };
  mark(i, drag.value);
};
$("hand").onpointerdown = (e) => {
  const b = e.target.closest("button[data-id]");
  if (!b || b.disabled || bot) return;
  drag = { index: +b.dataset.id, x: e.clientX, y: e.clientY };
};
window.onpointermove = (e) => {
  if (!drag) return;
  const i = cellAt(e);
  if (drag.value) {
    if (i >= 0) mark(i, drag.value);
    return;
  }
  if (Math.hypot(e.clientX - drag.x, e.clientY - drag.y) < 6) return;
  drag.moved = true;
  paint(board, null);
  if (i < 0) return;
  let cells = indices(blocks[drag.index], i >> 3, i % 8),
    bad = cells.some((j) => j < 0 || board[j] == "1");
  for (let j of cells)
    if (j >= 0) $("board").children[j].classList.add(bad ? "bad" : "ghost");
};
window.onpointercancel = () => {
  drag = null;
  paint();
};
window.onpointerup = (e) => {
  if (!drag) return;
  const d = drag;
  drag = null;
  if (d.value) return;
  const i = cellAt(e);
  paint();
  if (i >= 0) place(d.index, i);
  else if (!d.moved) {
    if (sim) {
      invalidate();
      selected = d.index;
      render();
    } else edit(d.index);
  }
};
function place(index, i) {
  try {
    const step = localStep(input(), {
      index,
      row: (i >> 3) + 1,
      col: (i % 8) + 1,
    });
    invalidate();
    return applySteps([step]);
  } catch (error) {
    tell(error.message);
  }
}
// Display groups are independent of the solver's seeded library order.
function pieceRows(index) {
  const rows = [
    "Vuông",
    "Chữ nhật",
    "Ngang",
    "Dọc",
    "Chéo nhỏ",
    "Chéo lớn",
    "L nhỏ",
    "L",
    "J",
    "L lớn",
    "T",
    "S và Z",
  ].map((name) => ({ name, items: [] }));
  library.forEach((code, i) => {
    const lines = code.split("/"),
      w = lines[0].length,
      h = lines.length;
    const count = code.split("1").length - 1;
    let row;
    if (count === 1) row = 0;
    else if (h === 1) row = 2;
    else if (w === 1) row = 3;
    else if (count === w * h) row = w === h ? 0 : 1;
    else if (lines.every((line) => line.split("1").length === 2))
      row = h === 2 ? 4 : 5;
    else if (count === 3) row = 6;
    else if (count === 5) row = 9;
    else if (["111/010", "010/111", "10/11/10", "01/11/01"].includes(code))
      row = 10;
    else if (["011/110", "110/011", "10/11/01", "01/11/10"].includes(code))
      row = 11;
    else
      row = ["10/10/11", "111/100", "11/01/01", "001/111"].includes(code)
        ? 7
        : 8;
    rows[row].items.push({ code, i, count });
  });
  return rows
    .map(({ name, items }) => {
      const buttons = items
        .sort((a, b) => a.count - b.count)
        .map(({ code, i, count }, j) => {
          const label = name + " · " + count + " ô · mẫu " + (j + 1);
          return (
            '<button data-piece="' +
            i +
            '" aria-pressed="' +
            (blocks[index] === code) +
            '" aria-label="' +
            label +
            '">' +
            mini(code, index, 9) +
            "</button>"
          );
        });
      return (
        '<div class="shapeRow" role="group" aria-label="' +
        name +
        '">' +
        buttons.join("") +
        "</div>"
      );
    })
    .join("");
}
function edit(index) {
  modal(
    "Chọn khối " + abc[index],
    '<div id="library">' +
      pieceRows(index) +
      '</div><details id="customShape"><summary>Tự vẽ khối trên lưới 5 × 5</summary><div id="draw">' +
      Array.from(
        { length: 25 },
        (_, i) =>
          '<button aria-label="Ô ' + (i + 1) + '" class="cell"></button>',
      ).join("") +
      '</div><button class="primary wide" id="use">Dùng hình vừa vẽ</button></details>',
  );
  function set(code) {
    snapshot();
    blocks[index] = code;
    confirmed[index] = true;
    unsure = unsure.filter((x) => x != index);
    closeModal();
    invalidate();
  }
  $("customShape").ontoggle = () => {
    if ($("customShape").open) $("use").scrollIntoView({ block: "nearest" });
  };
  $("library").onclick = (e) => {
    let b = e.target.closest("button");
    if (b) set(library[b.dataset.piece]);
  };
  $("draw").onclick = (e) => {
    $("use").textContent = "Dùng hình vừa vẽ";
    if (e.target.classList.contains("cell"))
      e.target.classList.toggle("filled");
  };
  $("use").onclick = () => {
    const a = [...$("draw").children].map(
      (c) => +c.classList.contains("filled"),
    );
    let rows = Array.from({ length: 5 }, (_, i) =>
      a.slice(i * 5, i * 5 + 5).join(""),
    ).filter(
      (s, i) =>
        i >= Math.floor(a.indexOf(1) / 5) &&
        i <= Math.floor(a.lastIndexOf(1) / 5),
    );
    if (!rows.length) {
      $("use").textContent = "Hãy tô ít nhất một ô";
      return;
    }
    let x = Math.min(
        ...rows.filter((s) => s.includes(1)).map((s) => s.indexOf(1)),
      ),
      y = Math.max(...rows.map((s) => s.lastIndexOf(1)));
    set(rows.map((s) => s.slice(x, y + 1)).join("/"));
  };
}
