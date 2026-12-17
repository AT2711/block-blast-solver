// Keep the interactive path independent of server availability. The C# engine
// remains authoritative for search, evaluation and simulation batches.
function fullLines(bits) {
  const rows = [], cols = [];
  for (let i = 0; i < 8; i++) {
    if (bits.slice(8*i,8*i+8) === "11111111") rows.push(i+1);
    let full = true;
    for (let j = i; j < 64; j += 8) if (bits[j] !== "1") full = false;
    if (full) cols.push(i+1);
  }
  return {rows,cols};
}
function localStep(state, move) {
  const {board:before, rules:r, blocks} = state;
  const block = blocks[move.index];
  if (!block || move.row < 1 || move.col < 1) throw Error("Vị trí không hợp lệ.");
  for (const [key,max] of [["score",1e12],["combo",100000],["miss",10]]) {
    if (!Number.isInteger(state[key]) || state[key] < 0 || state[key] > max)
      throw Error("Kiểm tra điểm, combo và số lần chưa xóa.");
  }
  const prior = fullLines(before);
  if (prior.rows.length || prior.cols.length)
    throw Error("Bàn đầu vào còn hàng hoặc cột đầy. Hãy kiểm tra lại.");
  const cells = indices(block,move.row-1,move.col-1);
  if (cells.includes(-1)) throw Error("Vị trí vượt bàn cờ.");
  if (cells.some(i=>before[i]==="1")) throw Error("Khối chồng ô đã đặt.");
  const bits = [...before];
  for (const i of cells) bits[i]="1";
  const placed=bits.join("");
  const {rows,cols}=fullLines(placed);
  const after=bits.map((v,i)=>rows.includes((i>>3)+1)||cols.includes(i%8+1)?"0":v).join("");
  const allClear=after===blank, n=rows.length+cols.length;
  const miss=n?0:Math.min(r.break,state.miss+1);
  const combo=n?state.combo+1:miss>=r.break?0:state.combo;
  const score=state.score+r.cell*cells.length+r.line*n*n*combo+(allClear?r.clear:0);
  return {move,block,before,placed,after,rows,cols,score,combo,miss,allClear};
}
function noMoves(board,blocks) {
  return !blocks.some(code=>{
    for(let i=0;i<64;i++)
      if(indices(code,i>>3,i%8).every(j=>board[j]==="0")) return true;
    return false;
  });
}
// System.Random(int) compatible subtractive generator used by Search.Draw.
function seededHand(seed, turn, library) {
  if (!Number.isInteger(seed) || seed < -2147483648 || seed > 2147483647)
    throw Error("Seed cần là số nguyên 32 bit.");
  const max=2147483647, a=new Int32Array(56);
  let prev=161803398-Math.min(max,Math.abs(seed)), next=1;
  a[55]=prev;
  for(let k=1;k<55;k++){
    const i=21*k%55;
    a[i]=next;
    next=(prev-next)|0;
    if(next<0) next+=max;
    prev=a[i];
  }
  for(let k=0;k<4;k++) for(let i=1;i<=55;i++){
    a[i]-=a[1+(i+30)%55];
    if(a[i]<0)a[i]+=max;
  }
  let left=0,right=21;
  function sample(){
    left=left%55+1; right=right%55+1;
    let value=(a[left]-a[right])|0;
    if(value===max)value--;
    if(value<0)value+=max;
    a[left]=value;
    return library[Math.floor(value*(1/max)*library.length)];
  }
  for(let i=0;i<3*Math.min(10000,turn);i++)sample();
  return [sample(),sample(),sample()];
}
