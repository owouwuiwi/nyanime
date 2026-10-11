// Beyond Code • experimental optical format BC01. All integers big endian.
const B=Uint8Array, enc=new TextEncoder(), dec=new TextDecoder('utf-8',{fatal:true});
const cap=typeof mobileLimit==='number'?mobileLimit:500*1024*1024, SIZE=320, STEP=80, G=48, MAGIC=0x42430101;
const view=a=>new DataView(a.buffer,a.byteOffset,a.byteLength);
const hex=a=>Array.from(a,x=>x.toString(16).padStart(2,'0')).join('');
const join=(...args)=>{let a=new B(args.reduce((s,x)=>s+x.length,0)),i=0;for(let x of args){a.set(x,i);i+=x.length}return a};
const bytes=n=>{let b=new B(4);view(b).setUint32(0,n);return b};
const delay=()=>new Promise(r=>setTimeout(r,0));
const requireOk=(ok,msg='Formato non valido')=>{if(!ok)throw Error(msg)};
const crcTable=Uint32Array.from({length:256},(_,c)=>{for(let i=8;i--;){c=(c>>>1)^((c&1)?0xedb88320:0)}return c});
function crc(a,start=0,end=a.length,c=-1){for(let i=start;i<end;i++)c=crcTable[(c^a[i])&255]^(c>>>8);return (~c)>>>0}
const checkTile=t=>crc(t,32,352,~crc(t,0,28));
async function sha(b){return new B(await crypto.subtle.digest('SHA-256',b))}
async function inflate(src,format,max){
 let r=new Blob([src]).stream().pipeThrough(new DecompressionStream(format)).getReader(),len=0,parts=[];
 try{for(;;){let x=await r.read();if(x.done)break;len+=x.value.length;requireOk(len<=max,'Dati espansi oltre il limite');parts.push(x.value)}}finally{await r.cancel().catch(()=>{})}
 return join(...parts)
}
async function zip(b,fmt='gzip'){return new B(await new Response(new Blob([b]).stream().pipeThrough(new CompressionStream(fmt))).arrayBuffer())}
// RS(128,88) over GF(2^8), 0x11d, roots alpha^0..39. Four interleaved words.
const exp=new B(512),log=new B(256),mt=new B(65536);
for(let i=0,x=1;i<255;i++){exp[i]=x;log[x]=i;x<<=1;if(x&256)x^=0x11d}
for(let i=255;i<512;i++)exp[i]=exp[i-255];
for(let i=1;i<256;i++)for(let j=1;j<256;j++)mt[i*256+j]=exp[log[i]+log[j]];
const mul=(a,b)=>mt[(a<<8)|b], inv=a=>exp[255-log[a]];
function addMul(dest,src,f,start=0){if(f)for(let i=start,b=f<<8;i<dest.length;i++)dest[i]^=mt[b+src[i]]}
const gen=new B(41);gen[0]=1;
for(let i=0;i<40;i++)for(let j=i+1;j>0;j--)gen[j]^=mul(gen[j-1],exp[i]);
// Precompute the 40 parity bytes for each symbol at each position.
const coeff=new Uint32Array(88*256*10);
for(let i=0;i<88;i++){
 let z=new B(128);z[i]=1;
 for(let j=i;j<88;j++)if(z[j]){let f=z[j]<<8;for(let p=1;p<=40;p++)z[j+p]^=mt[f+gen[p]]}
 let vals=new B(coeff.buffer);
 for(let x=1;x<256;x++)for(let j=0;j<40;j++)vals[(i*256+x)*40+j]=mt[(x<<8)+z[88+j]]
}
function rsPut(src){
 let z=new B(128),words=new Uint32Array(z.buffer,88,10);z.set(src);
 for(let j=0;j<88;j++){let t=(j*256+src[j])*10;for(let k=0;k<10;k++)words[k]^=coeff[t+k]}
 return z
}
function solve(m,n){
 for(let k=0;k<n;k++){
  let i=k;while(i<n&&!m[i][k])i++;if(i===n)return false;
  if(i!==k)[m[i],m[k]]=[m[k],m[i]];
  let row=m[k],f=inv(row[k])<<8;
  for(let j=k;j<row.length;j++)row[j]=mt[f+row[j]];
  for(let r=0;r<n;r++)if(r!==k)addMul(m[r],row,m[r][k],k)
 }return true
}
function synd(z){
 let s=new B(40);
 for(let j=0;j<40;j++){let v=0,b=exp[j]<<8;for(let i=0;i<128;i++)v=mt[b+v]^z[i];s[j]=v}
 return s
}
function correct(z,erasures=[]){
 let s=synd(z);if(!s.some(Boolean))return 0;
 // Remove known erasures from syndromes before Berlekamp–Massey.
 let fs=s.slice(),len=40;
 for(let p of erasures){let x=exp[127-p];for(let j=0;j<len-1;j++)fs[j]=mul(fs[j],x)^fs[j+1];len--}
 let C=new B(41),D=new B(41);C[0]=D[0]=1;
 let l=0,q=1,b=1;
 for(let k=0;k<len;k++){
  let d=fs[k];for(let i=1;i<=l;i++)d^=mul(C[i],fs[k-i]);
  if(!d){q++;continue}
  let old=C.slice(),f=mul(d,inv(b));for(let i=q;i<=40;i++)C[i]^=mul(f,D[i-q]);
  if(2*l<=k){l=k+1-l;D=old;b=d;q=1}else q++
 }
 if(2*l>len)return -1;
 let pos=erasures.slice();
 for(let i=0;i<128&&l;i++){let x=exp[255-(127-i)],v=C[l];for(let j=l-1;j>=0;j--)v=mul(v,x)^C[j];if(v===0)pos.push(i)}
 let n=pos.length;if(n!==l+erasures.length||!n)return -1;
 let m=Array.from({length:n},(_,i)=>{let row=new B(n+1);for(let j=0;j<n;j++)row[j]=exp[(i*(127-pos[j]))%255];row[n]=s[i];return row});
 if(!solve(m,n))return -1;
 for(let i=0;i<n;i++)z[pos[i]]^=m[i][n];
 return synd(z).some(Boolean)?-1:n
}
// Envelope: truncated archive ID in every tile, full original SHA-256 inside.
async function pack(raw,name,report=()=>{}){
 requireOk(raw.length<=cap,'Massimo 500 MiB per file in questa versione.');
 let nameBytes=enc.encode(name); requireOk(nameBytes.length>0&&nameBytes.length<=1024,'Nome file troppo lungo');
 const {data:packed,mode,isGzip,nestedCount}=await compressBest(raw,name,report);
 let digest=await sha(raw),body=join(new B([mode,nameBytes.length>>>8,nameBytes.length&255]),bytes(raw.length),digest,nameBytes,packed);
 let id=(await sha(body)).slice(0,16);
 return {body,id,digest,mode,isGzip,nestedCount,packedLength:packed.length,k:Math.ceil(body.length/SIZE),name,size:raw.length}
}
const PHI=(1+Math.sqrt(5))/2;
function layout(pkg,rate=.5){
 const target=Math.max(4,Math.ceil(pkg.k*(1+rate)));
 if(pkg.k>100){
  const small=target<480,depth=small?8:16,bits=small?12:40,dx=small?18:13,dy=small?12:5;
  let n=Math.max(small?216:0,Math.sqrt((target+Math.max(3,Math.ceil(target/232)))*dx*dy)),cols=Math.ceil(n/dx),rows=Math.ceil(n/dy),count=cols*rows;
  while(count-headerCount(count)<target){rows++;count+=cols}
  // Keep the frame nearly square, but avoid filling a mostly empty last row.
  if(!small){
   let best=Infinity,centre=n/dx;
   for(let x=Math.max(1,Math.floor(centre*.965));x<=Math.ceil(centre*1.04);x++){
    let y=Math.ceil(target/x);while(x*y-headerCount(x*y)<target)y++;
    let ratio=x*dx/(y*dy),score=x*y*(1+(ratio-1)**2*.9);
    if(score<best){best=score;cols=x;rows=y;count=x*y}
   }
  }
  let w=cols*dx,h=rows*dy,pitch=w*(depth===16?6:3)+1;
  let bytesPNG=45+6+rows*(12+pitch*dy+5*Math.ceil(pitch*dy/65535));
  return {dense:true,cols,rows,dx,dy,w,h,count,rate,scale:1,depth,bits,bytesPNG}
 }
 let cols=Math.ceil(Math.sqrt(target)),rows=cols,w=cols*STEP+88;
 let scale=Math.max(1,Math.min(12,Math.floor(Math.max(2240,4*w)/w)));
 if(scale===11)scale=10;
 return {cols,rows,count:cols*rows,w,h:w,scale,rate,compact:false,margin:32,dense:false}
}
// Systematic Cauchy erasure code. Slot ids are independent of presentation.
const stripes=k=>Math.ceil(k/G);
const groupLen=(k,g)=>Math.ceil((k-g)/stripes(k));
function tilePayload(p,i){
 let t=new B(352),d=view(t);d.setUint32(0,MAGIC);t.set(p.id,4);d.setUint32(20,p.body.length);d.setUint32(24,i);
 if(i<p.k)t.set(p.body.subarray(i*SIZE,(i+1)*SIZE),32);
 else{
  let ng=stripes(p.k),g=i%ng,n=groupLen(p.k,g),row=64+Math.floor(i/ng)-n;
  requireOk(row<256);
  for(let j=0;j<n;j++){
   let start=(g+j*ng)*SIZE,f=inv(j^row)<<8;
   for(let b=0;b<SIZE&&start+b<p.body.length;b++)t[b+32]^=mt[f+p.body[start+b]]
  }
 }
 d.setUint32(28,checkTile(t));return t
}
const whitening=new B(512);
for(let i=0,x=0x345689c1;i<512;i++){x^=x<<13;x^=x>>>17;x^=x<<5;whitening[i]=x&255}
function tileBytes(t){
 let data=new B(512);
 for(let w=0;w<4;w++){
  let z=rsPut(t.subarray(w*88,w*88+88));
  for(let j=0;j<128;j++){let b=j*4+((w+(j>>2))&3);data[b]=z[j]^whitening[b]}
 }return data
}
function unpackTile(data,quality){
 let t=new B(352),err=0;
 // The envelope and tile checksum are available before error correction.
 // Intact tiles require no syndrome evaluation. Damaged ones use the full decoder.
 for(let w=0;w<4;w++)for(let j=0;j<88;j++){
  const i=j*4+((w+(j>>2))&3);t[w*88+j]=data[i]^whitening[i]
 }
 if(view(t).getUint32(0)!==MAGIC||view(t).getUint32(28)!==checkTile(t))

 for(let w=0;w<4;w++){
  let z=new B(128),score=quality?new B(128):null;
  for(let j=0;j<128;j++){let b=j*4+((w+(j>>2))&3);z[j]=data[b]^whitening[b];if(score)score[j]=quality[b]}
  let original=score&&z.slice(),r=correct(z);
  if(r<0&&score){
   let order=Array.from({length:128},(_,i)=>i).sort((a,b)=>score[a]-score[b]);
   for(let n of [12,24,36]){if(score[order[n-1]]>96)break;z.set(original);r=correct(z,order.slice(0,n));if(r>=0)break}
  }
  if(r<0)return null;
  err+=r;t.set(z.subarray(0,88),w*88);
  if(w===0&&view(t).getUint32(0)!==MAGIC)return null
 }
 let v=view(t);if(v.getUint32(28)!==checkTile(t))return null;
 let size=v.getUint32(20),slot=v.getUint32(24),k=Math.ceil(size/SIZE);
 if(size<40||size>cap+1063||slot>=4*k+16)return null;
 let ng=stripes(k),g=slot%ng;if(Math.floor(slot/ng)-groupLen(k,g)>=192)return null;
 return {id:hex(t.subarray(4,20)),size,k,slot,part:t.slice(32),err}
}
class Collector{
 constructor(){this.id='';this.k=this.have=this.errors=this.dupes=this.other=0;this.slots=new Set();this.chunks=[];this.parity=new Map()}
 add(a){
  if(!a)return false;
  if(!this.id){this.id=a.id;this.size=a.size;this.k=a.k;this.counts=new B(stripes(this.k));this.seen=new B(Math.max(184,4*this.k+17))}
  if(a.id!==this.id||a.size!==this.size){this.other++;return false}
  let ng=this.counts.length,g=a.slot%ng,row=Math.floor(a.slot/ng);
  if(this.seen[a.slot]){this.dupes++;return false}
  if(this.counts[g]>=groupLen(this.k,g)){
   // Prefer an intact systematic symbol over solving an unnecessary equation.
   let par=this.parity.get(g);
   if(a.slot>=this.k||!par?.size){this.dupes++;return false}
   let index=par.keys().next().value;par.delete(index);this.seen[index*ng+g]=0;
   if(!par.size)this.parity.delete(g);this.have--;this.counts[g]--
  }
  this.seen[a.slot]=1;this.have++;this.errors+=a.err;this.counts[g]++;
  if(a.slot<this.k){let index=a.slot>>9,chunk=this.chunks[index]??=new B(SIZE*512);chunk.set(a.part,(a.slot&511)*SIZE)}
  else{let m=this.parity.get(g);if(!m){m=new Map();this.parity.set(g,m)}m.set(row,a.part)}
  return true
 }
 async recover(report=()=>{}){
  requireOk(this.k>0&&this.have===this.k,'Dati insufficienti per ricostruire il file.');
  let body=new B(this.size),ng=this.counts.length;
  for(let i=0;i<this.chunks.length;i++)if(this.chunks[i]){let off=i*512*SIZE;body.set(this.chunks[i].subarray(0,this.size-off),off)}
  let last=0;
  for(let [g,m] of this.parity){
   let n=groupLen(this.k,g),missing=[];
   for(let j=0;j<n;j++){let pos=g+j*ng;if(!this.seen[pos])missing.push(j);else m.set(j,this.chunks[pos>>9].subarray((pos&511)*SIZE,((pos&511)+1)*SIZE))}
   let rows=[];
   for(let [r,buf] of m)if(r>=n){
    let f=64+r-n,line=new B(missing.length+SIZE);
    for(let j=0;j<missing.length;j++)line[j]=inv(f^missing[j]);
    let rhs=line.subarray(missing.length);rhs.set(buf);
    for(let j=0;j<n;j++)if(m.has(j))addMul(rhs,m.get(j),inv(f^j));
    rows.push(line)
   }
   requireOk(rows.length===missing.length&&solve(rows,missing.length),'Frammenti incoerenti.');
   for(let j=0;j<missing.length;j++){let start=(g+missing[j]*ng)*SIZE;body.set(rows[j].subarray(missing.length,missing.length+Math.min(SIZE,this.size-start)),start)}
   if(performance.now()-last>60){report(g/ng);await delay();last=performance.now()}
  }
  requireOk(hex((await sha(body)).slice(0,16))===this.id,'Verifica archivio fallita. Riparti da una copia diversa.');
  let v=view(body),nl=v.getUint16(1),len=v.getUint32(3);
  requireOk(body[0]<=8&&nl>0&&nl<=1024&&39+nl<=body.length&&len<=cap);
  let name=dec.decode(body.subarray(39,39+nl)).replace(/[\\/:*?"<>|\x00-\x1f\u202a-\u202e\u2066-\u2069]/g,'_');
  let file=body.subarray(39+nl);file=await extractPayload(file,body[0],len);
  let digest=await sha(file);
  requireOk(file.length===len&&hex(digest)===hex(body.subarray(7,39)),'Verifica SHA-256 fallita.');
  return {file,name,digest}
 }
}
