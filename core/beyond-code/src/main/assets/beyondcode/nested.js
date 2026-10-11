// Stream-agnostic wire scan. Remember offsets only, never reserialize Protobuf.
function wireFields(a,fn){
 let s={i:0};
 while(s.i<a.length){
  let t=varAt(a,s),k=t>>>3,w=t&7;requireOk(k);
  if(w===2){let n=varAt(a,s),i=s.i;requireOk(n+i<=a.length);fn(k,a.subarray(i,i+n),i);s.i+=n}
  else if(w===0){let m=0;while(s.i<a.length&&a[s.i++]&128)requireOk(++m<10)}
  else if(w===1)s.i+=8;else if(w===5)s.i+=4;else throw Error('Wire');
  requireOk(s.i<=a.length)
 }
}
function nyaZips(a){
 let z=[];
 wireFields(a,(k,b,o)=>{if(k===504)wireFields(b,(sub,x,j)=>{
  if(sub!==2||x.length<22||view(x).getUint32(0)!==0x504b0304)return;
  let v=view(x),end=x.length-22;
  for(;end>=Math.max(0,x.length-65557);end--)if(v.getUint32(end,true)===0x06054b50&&end+22+v.getUint16(end+20,true)===x.length)break;
  if(end<0||end<Math.max(0,x.length-65557))return;
  let n=v.getUint16(end+10,true),pos=v.getUint32(end+16,true);requireOk(n<=16384);
  for(let i=0;i<n;i++){
   requireOk(pos+46<=end&&v.getUint32(pos,true)===0x02014b50);
   let flag=v.getUint16(pos+8,true),method=v.getUint16(pos+10,true),hash=v.getUint32(pos+16,true),len=v.getUint32(pos+20,true),size=v.getUint32(pos+24,true),start=v.getUint32(pos+42,true);
   if(!(flag&1)&&method===8&&len>24&&size>24&&size<=16*1048576){
    requireOk(start+30<=end&&v.getUint32(start,true)===0x04034b50);
    start+=30+v.getUint16(start+26,true)+v.getUint16(start+28,true);
    requireOk(start+len<=end&&z.length<16384);
    z.push({offset:o+j+start,len,size,hash})
   }
   pos+=46+v.getUint16(pos+28,true)+v.getUint16(pos+30,true)+v.getUint16(pos+32,true)
  }
 })});
 return z.sort((a,b)=>a.offset-b.offset)
}
// Only transform ZIP entries whose exact Deflate bytes can be rebuilt with
// the bundled codec. Keep all filenames, directories, flags and extra fields opaque.
async function expandRecords(wire,report){
 const entries=nyaZips(wire),parts=[],table=[];
 let at=0,budget=0;
 for(let [i,e] of entries.entries()){
  if(e.offset<at||e.len<128||e.size>8*1048576||table.length>=2048)continue;
  if((budget+=e.size)>32*1048576)break;
  if(i%8===0){report('Analisi ZIP '+(i+1)+' / '+entries.length);await delay()}
  const src=wire.subarray(e.offset,e.offset+e.len);
  try{
   const b=await inflate(src,'deflate-raw',e.size);
   if(b.length!==e.size||crc(b)!==e.hash)continue;
   for(let level of [6,9,1]){
    let z=pako.deflateRaw(b,{level});if(z.length!==src.length||!z.every((v,k)=>v===src[k]))continue;
    table.push(join(vint(e.offset-at),vint(e.len),vint(b.length),new B([level])));
    parts.push(wire.subarray(at,e.offset),b);at=e.offset+e.len;break
   }
  }catch{}
 }
 if(!table.length)return null;
 parts.push(wire.subarray(at));
 const expanded=join(vint(table.length),...table,...parts);
 return expanded.length<=57*1048576?{expanded,n:table.length}:null
}
async function foldRecords(all,length){
 const s={i:0},n=varAt(all,s),rows=[],wire=new B(length);
 requireOk(n>0&&n<=2048);
 let total=0;
 for(let i=0;i<n;i++){
  const gap=varAt(all,s),len=varAt(all,s),size=varAt(all,s),level=all[s.i++];
  requireOk((level===6||level===9||level===1)&&len>=128&&size>0&&size<=8*1048576&&gap<=length&&(total+=size)<=32*1048576);
  rows.push({gap,len,size,level})
 }
 let at=0,read=s.i;
 for(let [j,r] of rows.entries()){
  requireOk(at+r.gap+r.len<=length&&read+r.gap+r.size<=all.length);
  wire.set(all.subarray(read,read+r.gap),at);at+=r.gap;read+=r.gap;
  const z=pako.deflateRaw(all.subarray(read,read+r.size),{level:r.level});requireOk(z.length===r.len);
  wire.set(z,at);at+=z.length;read+=r.size;
  if((j&15)===15)await delay()
 }
 requireOk(all.length-read===length-at);wire.set(all.subarray(read),at);return wire
}
