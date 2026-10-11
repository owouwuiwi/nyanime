// Brotli is bundled in this document. The decoder drains bounded buffers.
let brReady;
function codec(){
 if(!brReady)brReady=(async()=>{
  const module=B.from(atob(brotliBytes()),c=>c.charCodeAt(0));
  const lib=localBrotli;
  await lib.init(module);return lib
 })();
 return brReady
}
async function brOpen(a,max){
 const br=await codec(),st=new br.DecompressStream();let off=0,all=[],len=0;
 try{
  for(;;){
   let part=a.subarray(off,Math.min(off+65536,a.length)),r=st.decompress(part,Math.min(262144,max-len+1));
   let data=r.buf,state=r.code,used=r.input_offset;r.free();off+=used;len+=data.length;
   requireOk(len<=max&&off<=a.length,'Limite di decompressione superato.');
   all.push(data);
   if(state===1){requireOk(off===a.length);break}
   requireOk((state===2||state===3)&&(used||data.length),'Flusso Brotli interrotto.')
  }
 }finally{st.free()}
 return join(...all)
}
function vint(n){let out=[];do{let t=n%128;n=Math.floor(n/128);out.push(t+(n?128:0))}while(n);return new B(out)}
function varAt(a,s){
 let v=0,f=1;for(let i=0;i<5;i++){requireOk(s.i<a.length);let b=a[s.i++];v+=f*(b&127);if(b<128)return v;f*=128}throw Error('Varint non valido')
}
// Preserve exact wire bytes including unknown fields and order. Gather values by
// message type and field number. Each lane is delta-coded against the previous value.
function lanes(a){
 let tagMap=new Map(),parts=[],events=[],cursor={i:0},hits=0,bytesSeen=0;
 function add(key,start,end){
  let n=end-start;if(n===0)return;
  requireOk(n>0&&end<=a.length&&events.length<1400000);
  let num=tagMap.get(key);
  if(num==null){num=parts.length;requireOk(num<254);tagMap.set(key,num);parts.push([])}
  events.push(num);let group=parts[num];group.push(start,n);bytesSeen+=n
 }
 function message(end,path,depth){
  let s=cursor;
  while(s.i<end){
   let start=s.i,tag=varAt(a,s),field=Math.floor(tag/8),wire=tag&7;
   requireOk(field>0&&field<536870912);
   let key=path+'.'+field;
   if(wire===2){
    let n=varAt(a,s),stop=s.i+n;requireOk(stop<=end);
    add(key+'h',start,s.i);
    if((depth===0&&[1,3,501].includes(field))||(depth===1&&[16,104].includes(field))){
     hits++;message(stop,key,depth+1)
    }else{add(key,s.i,stop);s.i=stop}
   }else{
    if(wire===0){let m=0;while(s.i<end&&(a[s.i++]&128))requireOk(++m<10)}
    else if(wire===1)s.i+=8;
    else if(wire===5)s.i+=4;
    else throw Error('Wire');
    add(key,start,s.i)
   }
  }requireOk(s.i===end)
 }
 message(a.length,'',0);requireOk(hits>=2&&bytesSeen===a.length);
 let result=[new B([parts.length]),bytes(events.length),new B(events)];
 for(let part of parts){
  let total=0;for(let i=1;i<part.length;i+=2)total+=part[i];
  let payload=new B(total),at=0,lens=[];
  for(let i=0;i<part.length;i+=2){
   let start=part[i],n=part[i+1],old=i?part[i-2]:0,prev=i?part[i-1]:0;
   lens.push(...vint(n));
   for(let j=0;j<n;j++)payload[at++]=a[start+j]-(j<prev?a[old+j]:0)
  }
  result.push(bytes(part.length/2),new B(lens),payload)
 }
 return join(...result)
}
function unlanes(a,len){
 let v=view(a),cnt=a[0],n=v.getUint32(1),order=a.subarray(5,5+n),s={i:n+5},groups=[],total=0,steps=0;
 requireOk(cnt&&n<=1400000&&len<=24*1024*1024&&order.length===n);
 for(let i=0;i<cnt;i++){
  let m=v.getUint32(s.i);s.i+=4;steps+=m;requireOk(m>0&&steps<=n);
  let list=new Uint32Array(m),t=0;
  for(let j=0;j<m;j++){let l=varAt(a,s);requireOk(l&&l<=len);list[j]=l;t+=l}
  total+=t;requireOk(total<=len&&s.i+t<=a.length);
  groups.push({list,read:s.i,pos:0,last:0,size:0});s.i+=t
 }
 requireOk(steps===n&&s.i===a.length&&total===len);
 let out=new B(len),at=0;
 for(let id of order){
  let g=groups[id];requireOk(g&&g.pos<g.list.length);
  let size=g.list[g.pos++];for(let j=0;j<size;j++)out[at+j]=a[g.read++]+(j<g.size?out[g.last+j]:0);
  g.last=at;g.size=size;at+=size
 }requireOk(at===len);return out
}
function syntheticNya(count=12,episodes=48){
 const int=(k,v)=>join(vint(k*8),vint(v)),value=(k,b)=>join(vint(8*k+2),vint(b.length),b),str=(k,t)=>value(k,enc.encode(t));
 let out=[int(500,0)];
 for(let j=0;j<count;j++){
  const path='/anime/'+(1080+j),an=[int(1,2137),str(2,path),str(3,'Serie di prova '+(j+1)),str(7,'Avventura'),str(9,'https://example.invalid'+path+'/cover.jpg')];
  for(let e=1;e<=episodes;e++){
   let number=new B(4);view(number).setFloat32(0,e,true);
   let ep=join(str(1,path+'/episode/'+e),str(2,'Episodio '+e),str(3,'Studio test'),int(4,e<=j+4?1:0),int(6,e<=j+4?1440:0),int(16,1440),int(7,1741000000000+e*60000),int(8,1718000000000+e*86400000),vint(77),number,int(10,episodes-e+1),int(11,1743000000000+e*60000),str(503,'https://example.invalid'+path+'/thumb/'+e+'.jpg'));
   an.push(value(16,ep))
  }
  out.push(value(501,join(...an)))
 }
 return join(...out)
}
const codecLabel=['Originale','Gzip','Brotli','Nyanime · colonne + Brotli','Deflate','Brotli a blocchi','Nyanime · Gzip reversibile','Nyanime · ZIP + Brotli','Protobuf · delta + Brotli'];
async function compressBest(raw,name,report=()=>{}){
 let data=raw,mode=0,nestedCount=0;
 const choose=(b,m)=>{if(b.length<data.length){data=b;mode=m}};
 const MiB=1048576,isGzip=raw[0]===31&&raw[1]===139;
 const result=()=>({data,mode,isGzip,nestedCount:mode===7?nestedCount:0});
 if(raw.length<5)return result();
 const probe=async part=>{
  if(part.length<2048)return true;
  let unit=Math.min(32768,Math.floor(part.length/3)),
  sample=join(part.subarray(0,unit),part.subarray(part.length/2,Math.floor(part.length/2)+unit),part.subarray(-unit));
  return (await zip(sample,'deflate-raw')).length<sample.length*.999
 };
 if(raw.length>24*MiB){
  let parts=[],total=0,improved=false;
  for(let i=0;i<raw.length;i+=8*MiB){
   let a=raw.subarray(i,i+8*MiB),best=a,algo=0;
   report('Analisi '+Math.floor(100*i/raw.length)+'%');await delay();
   if(await probe(a)){
    let d=await zip(a,'deflate-raw');if(d.length<best.length){best=d;algo=4}
    try{let b=(await codec()).compress(a,{quality:5});if(b.length<best.length){best=b;algo=2}}catch{}
   }
   parts.push(new B([algo]),bytes(best.length),best);total+=5+best.length;improved||=!!algo
  }
  if(improved&&total<raw.length)choose(join(...parts),5);return result()
 }
 // This optional transform is only legal if the pinned deflater can reproduce
 // the exact original bitstream. Keep the original header and trailer verbatim.
 if(isGzip&&raw.length>18&&raw[2]===8&&raw[3]===0&&/\.(nyabk|gz|tachibk)$/i.test(name)){
  const plainSize=view(raw).getUint32(raw.length-4,true);
  if(plainSize>0&&plainSize<=24*MiB)try{
   report('Verifica Gzip originale…');await delay();
   const plain=await inflate(raw,'gzip',plainSize);
   let levelMatch=0;
   for(let level of [6,9,1]){
    const packed=pako.deflateRaw(plain,{level});
    if(plain.length===plainSize&&packed.length===raw.length-18&&packed.every((v,i)=>raw[10+i]===v)){levelMatch=level;break}
   }
   if(levelMatch){
    try{
     const obj=await expandRecords(plain,report);
     if(obj){
      const br=await codec();
      report('Compressione delle risorse…');await delay();
      const zipBody=br.compress(obj.expanded,{quality:obj.expanded.length<6*MiB?11:obj.expanded.length<12*MiB?8:5});
      const z=join(new B([levelMatch]),raw.subarray(0,10),raw.subarray(-8),zipBody);
      if(z.length<raw.length){
       report('Verifica del backup…');await delay();
       const restored=await extractPayload(z,7,raw.length);
       if(restored.length===raw.length&&raw.every((v,i)=>v===restored[i])){
        choose(z,7);nestedCount=obj.n
       }
      }
     }
    }catch{}
    if(mode===7&&data.length<raw.length*.80)return result();
    if(levelMatch===6){
    const br=await codec(),quality=plainSize<524288?11:plainSize<2097152?9:6;
    const candidate=(buf,kind)=>join(new B([kind]),raw.subarray(0,10),raw.subarray(-8),br.compress(buf,{quality}));
    choose(candidate(plain,0),6);
    if(plain.length<=2*MiB)try{const wire=compactWire(plain);if(wire.length<=8*MiB)choose(candidate(wire,2),6)}catch{}
    try{let split=lanes(plain);if(split.length<=32*MiB)choose(candidate(split,1),6)}catch{}
    }
    if(mode===6){
     let check=await extractPayload(data,mode,raw.length);
     if(check.length!==raw.length||!raw.every((v,i)=>v===check[i])){mode=0;data=raw}
    }
   }
  }catch{mode=0;data=raw}
 }
 if(raw.length>2*MiB&&!(await probe(raw)))return result();
 let def=await zip(raw,'deflate-raw');choose(def,4);
 try{
  const br=await codec(),quality=raw.length<=384*1024?11:raw.length<=2*MiB?9:6;
  report('Ottimizzazione Brotli…');await delay();
  choose(br.compress(raw,{quality}),2);
  if(!isGzip&&/\.(nyabk|proto|protobuf|pb|tachibk)$/i.test(name)){
   if(raw.length<=2*MiB)try{
    let x=compactWire(raw);
    if(x.length<=8388608){
     let y=br.compress(x,{quality});if(y.length<data.length){
      let b=expandWire(x,raw.length);if(raw.every((v,i)=>v===b[i]))choose(y,8)
     }
    }
   }catch{}
   try{
    const x=lanes(raw);if(x.length<=32*MiB){
     const y=br.compress(x,{quality});if(y.length<data.length){
      let probe=unlanes(x,raw.length);if(raw.every((v,i)=>v===probe[i]))choose(y,3)
     }
    }
   }catch{}
  }
 }catch{}
 return result()
}
async function extractPayload(a,mode,len){
 requireOk(len<=cap);
 if(!mode)return a;
 if(mode===1||mode===4)return inflate(a,mode===4?'deflate-raw':'gzip',len);
 if(mode===2){requireOk(len<=24*1048576);return brOpen(a,len)}
 if(mode===3){requireOk(len<=24*1048576);return unlanes(await brOpen(a,32*1048576),len)}
 if(mode===8){requireOk(len<=2097152);return expandWire(await brOpen(a,8388608),len)}
 if(mode===7){
  requireOk(a.length>19&&[6,9,1].includes(a[0])&&len<=24*1048576);
  let length=view(a).getUint32(15,true);requireOk(length>0&&length<=24*1048576);
  const x=await brOpen(a.subarray(19),57*1048576),wire=await foldRecords(x,length);
  return join(a.subarray(1,11),pako.deflateRaw(wire,{level:a[0]}),a.subarray(11,19))
 }
 if(mode===6){
  requireOk(a.length>19&&a[0]<=2&&len<=24*1048576);
  let length=view(a).getUint32(15,true);requireOk(length<=24*1048576);
  let wire=await brOpen(a.subarray(19),a[0]?32*1048576:length);
  if(a[0]===2)wire=expandWire(wire,length);else if(a[0])wire=unlanes(wire,length);
  requireOk(wire.length===length);
  return join(a.subarray(1,11),pako.deflateRaw(wire,{level:6}),a.subarray(11,19))
 }
 requireOk(mode===5);
 let file=new B(len),pos=0,off=0;
 while(off<len){
  let k=a[pos++],size=view(a).getUint32(pos);pos+=4;
  let z=a.subarray(pos,pos+size);pos+=size;
  let n=Math.min(8*1048576,len-off);
  requireOk((k===0||k===2||k===4)&&z.length===size&&size<=n);
  let b=await extractPayload(z,k,n);requireOk(b.length===n);file.set(b,off);off+=n;await delay()
 }
 requireOk(pos===a.length);return file
}
