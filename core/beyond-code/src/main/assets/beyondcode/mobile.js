// Copyright 2026 noire342. SPDX-License-Identifier: Apache-2.0
// No browser UI, navigation, network, persistent storage, file URL or
// JavascriptInterface. Android supplies one private MessagePort per operation.
(() => {
 const CHUNK=96*1024;
 function encode64(a){
  let s='';
  for(let i=0;i<a.length;i+=8192)s+=String.fromCharCode(...a.subarray(i,i+8192));
  return btoa(s)
 }
 function append64(out,pos,s){
  const block=atob(s);
  requireOk(block.length>0&&block.length<=CHUNK&&pos+block.length<=out.length);
  for(let i=0;i<block.length;i++)out[pos++]=block.charCodeAt(i);
  return pos
 }
 async function run(raw){
  if(op==='expand'){
   const v=view(raw),offset=39+v.getUint16(1),len=v.getUint32(3);
   requireOk(raw[0]>0&&raw[0]<=8&&len<=mobileLimit&&offset<=raw.length);
   const output=await extractPayload(raw.subarray(offset),raw[0],len);
   requireOk(output.length===len);
   return ['file',output]
  }
  if(op==='read'){
   const file=new Blob([raw],{type:media}),c=new Collector();
   await scanFile(file,c);
   requireOk(c.k&&c.have===c.k);
   const {file:verified}=await c.recover();
   return ['file',verified]
  }
  requireOk(op==='pack');
  const p=await pack(raw,'Nyanime.nyabk');
  if(p.k>100)return ['envelope',p.body];
  // Small archives keep full optical redundancy, including the outer bands.
  const source=document.getElementById('art');
  await source.decode();
  const c=document.createElement('canvas');
  c.width=c.height=768;c.dataset.subject=String(subject);
  const ctx=c.getContext('2d',{willReadFrequently:true});
  ctx.imageSmoothingQuality='high';ctx.drawImage(source,0,0,768,768);
  const rate=p.k<=2?1:p.k===3?.25:p.k<=64?.5:1/(PHI*PHI);
  const image=optical(p,layout(p,rate),artMap(c));
  const png=await image.png();
  return ['png',new B(await png.arrayBuffer())]
 }
 addEventListener('message',function open(e){
  if(e.data!=='BC1'||e.ports.length!==1)return;
  removeEventListener('message',open);
  const port=e.ports[0];
  let input=new B(inputSize),pos=0,output=null,sent=0;
  port.onmessage=async({data})=>{
   try{
    if(output){
     requireOk(data==='next');
     if(sent===output.length){port.postMessage('done');return}
     const chunk=output.subarray(sent,sent+CHUNK);
     sent+=chunk.length;
     port.postMessage('data:'+encode64(chunk));return
    }
    pos=append64(input,pos,data);
    if(pos<input.length){port.postMessage('pull');return}
    const result=await run(input);
    input=null;output=result[1];
    port.postMessage(result[0]+':'+output.length)
   }catch(_){port.postMessage('error')}
  };
  port.postMessage('pull')
 });
})();
