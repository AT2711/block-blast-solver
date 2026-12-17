'use strict';
const $=id=>document.getElementById(id), slots=['A','B','C'], palette=['#5287ff','#a96bfa','#ffa737'];
let board=Array(64).fill(0), hand=['','',''], target='', next=-1, historyStack=[];
let sharing=false, mode='auto', revision=0, shapes=[];
let step=0, depth=0, startBoard=[];
let recording=false;
function videoState(active){
  recording=active;
  $('record').classList.toggle('active',active);
  $('record').textContent=active?'Dừng quay':sharing?'Quay video':'Quay và gợi ý';
  $('videoNote').textContent=active?'Đang quay MP4 · Không âm thanh':'MP4 · Không âm thanh · Movies/BlockIQ';
  $('record').hidden=$('videoNote').hidden=mode!=='auto' && !active;
}
const send=(action,args={})=>{location.href='blockiq://'+action+'?'+new URLSearchParams(args)};
const pos=i=>'ABCDEFGH'[i%8]+(1+(i>>3));
function say(text,error=false){$('status').textContent=text;$('status').classList.toggle('error',error)}
function shape(code){
  const item=document.createElement('div');item.className='shape';
  if(!code){item.className='plus';item.textContent='+';return item}
  const rows=code.split('/');
  rows.forEach((row,y)=>[...row].forEach((v,x)=>{
    if(v==='1'){let cell=document.createElement('i');cell.style.gridArea=(y+1)+'/'+(x+1);item.append(cell)}
  }));
  return item;
}
function button(label,fn){
  let b=document.createElement('button');b.setAttribute('aria-label',label);b.onclick=fn;return b
}
for(let i=0;i<8;i++){
  for(let id of ['letters','numbers']){
    let tag=document.createElement('div');tag.textContent=id==='letters'?'ABCDEFGH'[i]:i+1;$(id).append(tag);
  }
}
for(let i=0;i<64;i++){
  $('grid').append(button(pos(i),()=>{save();board[i]=board[i]?0:1;redraw()}))
}
slots.forEach((v,i)=>$('tray').append(button('Khối '+v,()=>pick(i))));
function render(){
  for(let i=0;i<64;i++){
    let b=$('grid').children[i],hit=target[i]==='1';
    b.className=hit?'on target':board[i]?'on':'';
    b.style.setProperty('--tile',hit?'#ffa627':palette[board[i]-1]||['#32c19f','#fa6a78','#3db4e9'][board[i]-4]||palette[0]);
    b.setAttribute('aria-pressed',!!board[i]);b.setAttribute('aria-label',pos(i)+(hit?' đặt tại đây':board[i]?' có khối':' trống'));
  }
  hand.forEach((code,i)=>{
    let b=$('tray').children[i],a=document.createElement('b');a.textContent=slots[i];
    b.replaceChildren(a,shape(code));b.style.setProperty('--tile',palette[i]);b.className=i===next?'next':'';
    b.setAttribute('aria-label','Khối '+slots[i]+(code?' '+code:' trống')+(i===next?' đặt trước':''));
  });
  $('free').textContent=board.filter(x=>!x).length;$('count').textContent=hand.filter(Boolean).length+'/3';
  $('caption').textContent=next>=0?'Đặt khối '+slots[next]:'Chạm để chọn';
  const reviewing=mode==='manual' && depth>0;
  $('steps').hidden=!reviewing;
  $('solve').hidden=reviewing;
  $('progress').textContent='Bước '+(step+1)+'/'+depth;
  $('back').disabled=step===0;
  $('forward').disabled=step+1>=depth;
  $('undo').disabled=!historyStack.length;
  for(let id of ['manual','auto','photo']) $(id).setAttribute('aria-pressed',id===mode);
  $('badge').textContent=sharing?(mode==='auto'?'Đang quét':'Đang chia sẻ'):'Cục bộ';
  $('tools').hidden=mode==='auto';$('stop').hidden=!sharing;
  videoState(recording);
  $('solve').textContent=mode==='auto'?(sharing?'Mở cửa sổ nhỏ':'Bắt đầu chia sẻ'):'Tìm nước đi';
  $('share').hidden=mode==='auto'||(!sharing && next<0);$('share').textContent='Mở cửa sổ nhỏ';
}
function redraw(){
  depth=step=0;
  revision++;target='';next=-1;render();say(hand.some(Boolean)?'Chạm ô để thêm hoặc bỏ khối.':'Chạm vào bàn và chọn khối bên dưới.')
}
function save(){
  mode='manual';historyStack.push([board.slice(),hand.slice()]);
  if(historyStack.length>30) historyStack.shift();
}
$('undo').onclick=()=>{if(historyStack.length){[board,hand]=historyStack.pop();redraw()}};
$('clear').onclick=()=>{save();board.fill(0);redraw()};
$('sample').onclick=()=>{
  save();board=[...'1100002211000022010330000330440055504400550000660003306611033000'].map(Number);
  hand=['111/010','10/10/11','11/11'];redraw()
};
function sheet(title){
  $('title').textContent=title;$('options').replaceChildren();$('sheet').showModal();$('sheet').scrollTop=0;
}
function closeSheet(){if($('sheet').open)$('sheet').close()}
$('close').onclick=closeSheet;
function pick(i){
  sheet('Chọn khối '+slots[i]);
  const choose=code=>{save();hand[i]=code;closeSheet();redraw()};
  let blank=button('Bỏ khối',()=>choose(''));blank.className='wide';blank.textContent='Để trống';$('options').append(blank);
  const groups=new Map();
  shapes.forEach(code=>{
    const rows=code.split('/'),w=rows[0].length,h=rows.length,n=code.replace(/[^1]/g,'').length;
    const key=n===w*h?(w===h?'square':h===1?'row':w===1?'col':'rect'):n+'-'+Math.min(w,h)+'-'+Math.max(w,h);
    if(!groups.has(key))groups.set(key,[]);groups.get(key).push(code);
  });
  for(let group of groups.values()){
    let row=document.createElement('div');row.className='group';
    for(let code of group){
      const b=button('Chọn '+code,()=>choose(code));b.append(shape(code));
      if(hand[i]===code)b.className='selected';row.append(b);
    }
    $('options').append(row);
  }
}
$('help').onclick=()=>{
  sheet('Cách dùng BlockIQ');
  for(const text of ['Thủ công · Chạm từng ô trên bàn và chọn hình cho các vị trí A, B, C. Bỏ trống vị trí đã dùng.',
    'Trực tiếp · Chỉ chia sẻ trò chơi để tránh lộ nội dung khác. Chia sẻ thông thường không lưu video.',
    'Quay và gợi ý · Video ghi phần bạn chia sẻ, không có âm thanh. Chọn Dừng quay trong thông báo để lưu vào Movies/BlockIQ và tiếp tục nhận gợi ý.',
    'Khung vàng đánh dấu khối cần đặt trước. Các ô vàng cho biết vị trí đặt.',
    'Sau khi tìm nước đi thủ công, dùng Lùi và Tiến để xem từng bước. Hoàn tác chỉ dùng cho chỉnh sửa.',
    'Khi đang chia sẻ, chọn Thủ công rồi Tìm nước đi để thay gợi ý. Chọn Trực tiếp để quét lại.',
    'Từ ảnh · Chọn ảnh dọc có đủ bàn và khay khối. Bạn có thể sửa lại các ô sau khi đọc.']){
    let p=document.createElement('p');p.textContent=text;$('options').append(p);
  }
};
$('manual').onclick=()=>{mode='manual';redraw()};
$('auto').onclick=()=>{
  mode='auto';redraw();say(sharing?'Đang đọc bàn cờ…':'Chỉ chia sẻ trò chơi. Ảnh được xử lý trên máy.');
  if(sharing)send('auto')
};
$('photo').onclick=()=>send('photo');
$('stop').onclick=()=>send('stop');
$('record').onclick=()=>send(recording?'save':'record');
$('share').onclick=()=>send(sharing?'share':'preview');
$('solve').onclick=()=>{
  if(mode==='auto'){send('share');return}
  if(!hand.some(Boolean)){say('Hãy chọn ít nhất một khối.',true);return}
  mode='manual';render();say('Đang tính…');
  send('solve',{board:board.map(x=>x?1:0).join(''),hand:hand.join(','),rev:++revision});
};
function session(active){
  sharing=active;mode=active?'auto':'manual';historyStack=[];redraw();say(active?'Đang đọc bàn cờ…':'Đã dừng chia sẻ.')
}
$('back').onclick=()=>send('step',{index:step-1,rev:revision});
$('forward').onclick=()=>send('step',{index:step+1,rev:revision});
function showStep(rev,index,bits,mask,slot,anchor,codes){
  if(rev!==revision || index<0 || index>=depth)return;
  step=index;
  board=[...bits].map((bit,i)=>bit==='1'?startBoard[i]||1:0);
  hand=codes.map(code=>code||'');
  target=mask;next=slot;
  render();say('Khối '+slots[slot]+' · Đặt tại '+pos(anchor));
}
function receive(source,bits,codes,mask,slot,text,rev,length=0){
  if(source==='auto' && mode!=='auto'||source==='manual' && rev!==revision)return;
  step=0;depth=source==='manual'?length:0;
  if(depth)startBoard=board.slice();
  if(source==='photo'){mode='photo';historyStack=[];revision++}
  if(source!=='manual' && bits){
    board=[...bits].map(Number);hand=codes.map(code=>shapes.includes(code)?code:'');
  }
  target=mask;next=slot;
  render();say(text,slot<0);
}
$('auto').click();
