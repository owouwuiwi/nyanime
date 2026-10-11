// PNG palette. Each pair of colours preserves a luminance gap for optical sampling.
const palette=new B(768);
for(let i=0;i<125;i++){
 let c=[Math.floor(i/25)*63.75,(Math.floor(i/5)%5)*63.75,(i%5)*63.75],lum=c[0]*.299+c[1]*.587+c[2]*.114;
 for(let bit=0;bit<2;bit++){
  let y=bit?8+lum*.36:155+lum*.38;
  let sat=Math.min(1.3,(255-y)/(Math.max(...c)-lum+.01),y/(lum-Math.min(...c)+.01));
  c.forEach((v,j)=>palette[(i+128*bit)*3+j]=Math.round(y+sat*(v-lum)))
 }
}
palette.set([255,255,255],127*3);palette.set([8,10,26],255*3);palette.set([12,36,64],254*3);
function artMap(canvas){
 const w=canvas.width,img=canvas.getContext('2d').getImageData(0,0,w,w).data,idx=new B(w*w);
 const pal=palette.slice(),hist=new Float64Array(125*4),phiAngle=2*Math.PI/(PHI*PHI);
 // Golden-angle disk: learn an image-specific gamut from the illustration.
 const bucket=(i)=>25*Math.round(img[i]/63.75)+5*Math.round(img[i+1]/63.75)+Math.round(img[i+2]/63.75);
 for(let j=0;j<10946;j++){
  const r=.706*w*Math.sqrt((j+.5)/10946),x=Math.floor(w/2+r*Math.cos(j*phiAngle)),y=Math.floor(w/2+r*Math.sin(j*phiAngle));
  if(x<0||y<0||x>=w||y>=w)continue;
  const i=(y*w+x)*4,o=bucket(i)*4;hist[o]+=img[i];hist[o+1]+=img[i+1];hist[o+2]+=img[i+2];hist[o+3]++
 }
 let tint=0,best=-1;
 for(let v=0;v<125;v++){
  const n=hist[v*4+3];if(!n)continue;
  const rgb=[0,1,2].map(j=>hist[v*4+j]/n),lo=Math.min(...rgb),hi=Math.max(...rgb),Y=.299*rgb[0]+.587*rgb[1]+.114*rgb[2];
  const importance=n*(hi-lo)**1.5;if(importance>best){best=importance;tint=v}
  for(let bit=0;bit<=1;bit++){
   // Gamut projection: keep the original hue wherever possible. Saturate
   // individual channels while solving for constant weighted luminance.
   // Scale the smooth tonal response by the shorter golden segment.
   const shoulder=255/(PHI*PHI);
   const midpoint=127.5+48*Math.tanh((Y-127.5)/shoulder);
   const dest=midpoint+(bit?-76:76), sat=1.22;
   let a=-340,b=340;
   for(let it=0;it<14;it++){
    const m=(a+b)*.5;
    let value=0;
    for(let j=0;j<3;j++)value+=[.299,.587,.114][j]*Math.max(0,Math.min(255,m+sat*(rgb[j]-Y)));
    if(value<dest)a=m;else b=m
   }
   for(let j=0;j<3;j++)pal[(v+128*bit)*3+j]=Math.round(Math.max(0,Math.min(255,a+sat*(rgb[j]-Y))))
  }
 }
 for(let i=0;i<idx.length;i++)idx[i]=bucket(i*4);
 const pairs=[[191,237,255,9,15,50],[255,230,191,56,17,45],[214,252,238,3,45,65],[255,240,174,45,19,30],[255,238,184,68,17,43],[255,233,193,21,30,51],[255,229,199,62,18,40],[203,255,218,14,32,89],[238,251,235,41,20,47],[255,221,204,21,32,67],[255,235,153,79,20,22],[242,249,184,35,25,61],[255,234,184,5,39,71],[255,245,166,19,26,94],[255,220,210,41,23,64],[246,236,206,21,40,90]];
 const duo=new B(pairs[+canvas.dataset.subject]||tintPairs[0]);
 return {w,idx,pal,duo,tint,rgb:img}
}
// Every 8x64 side strip carries 64 interleaved symbol copies instead of filler.
// The nearest odd integer to 512/phi visits different byte positions modulo 512.
const GOLD_STRIDE=Math.round(512/PHI)|1;
// The outer 44 modules carry the complementary 256 coded bytes of
// each boundary tile, even at the last pixel row. Stagger two-by-four
// symbol groups using the fractional golden step. Leave other pixels
// free for the full-colour painting. The decoder uses the inverse map.
const rimBit=new Int16Array(44*64).fill(-1), rimDepth=new B(2048);
for(let k=0;k<32;k++)for(let a=0;a<64;a++){
 const shift=((a>>2)/PHI)%1,d=k===0?0:k===31?43:Math.floor((k+shift)*44/32);
 const bit=((k>>1)*16+(a>>2))*8+(k&1)*4+(a&3);
 rimDepth[bit]=d;rimBit[d*64+a]=bit
}
function sideIndex(x,y){
 if(y<8)return y*64+x-8;
 if(y>=72)return 512+(y-72)*64+x-8;
 if(x<8)return 1024+(y-8)*8+x;
 return 1536+(y-8)*8+x-72
}
function bandBits(data,x,y){const n=sideIndex(x,y);return (data[((n>>3)*GOLD_STRIDE)&511]>>(n&7))&1}

// 1-bit indexed PNG for very large archives. Four modules fit one nibble.
// The 16-module corridors form an ordered halftone. Data are the visible pixels.
const rev4=Uint8Array.from({length:16},(_,i)=>(i&1)*8+(i&2)*2+(i&4)/2+(i&8)/8);
const mirror=Uint8Array.from({length:256},(_,i)=>rev4[i&15]*16+rev4[i>>4]);
const tintPairs=[[255,245,206,27,19,55],[197,249,255,4,21,59],[255,224,193,51,13,49],[255,226,250,42,19,72],[209,255,231,3,36,51]];
const stamp=[0,0,0x3ffc,0x3ffc,0x300c,0x300c,0x33cc,0x33cc,0x33cc,0x33cc,0x300c,0x300c,0x3ffc,0x3ffc,0,0];
const dotMask=new B(125*8);
for(let c=0;c<125;c++){
 let shade=(Math.floor(c/25)*.299+Math.floor(c/5)%5*.587+c%5*.114)/4;
 for(let y=0;y<8;y++)for(let x=0;x<8;x++){
  let t=0;for(let i=0;i<3;i++)t=t*4+((((x^y)>>i)&1)*2+((y>>i)&1));
  if(t+.5>64*shade)dotMask[c*8+y]|=128>>x
 }
}
function bulkStrip(p,l,art,ry){
 const {w,h,cols,rows}=l,pitch=w/8+1,lines=ry===rows?24:80;
 let band=new B(pitch*(lines+(ry===0?8:0))),base=ry===0?8*pitch:0;
 const rowShift=Math.floor(ry*cols/PHI)%cols;
 for(let x=0;x<=cols;x++){
  const i=base+2+x*10;
  for(let y=0;y<16;y++){let at=i+y*pitch;band[at]=stamp[y]>>8;band[at+1]=stamp[y]&255}
  let col=Math.floor((16+x*80)*art.w/w);
  if(ry!==rows){
   for(let j=0;j<8;j++){
    let c=art.idx[Math.floor((28+ry*80+j*8)*art.w/h)*art.w+col]*8;
    for(let b=0;b<8;b++){let at=i+(16+j*8+b)*pitch;band[at]=band[at+1]=dotMask[c+b]}
   }
  }
  if(x===cols)continue;
  for(let j=0;j<8;j++){
   let c=art.idx[Math.floor((16+ry*80)*art.w/h)*art.w+Math.floor((28+x*80+j*8)*art.w/w)]*8;
   for(let b=0;b<16;b++)band[i+2+j+b*pitch]=dotMask[c+(b&7)]
  }
  if(ry===rows)continue;
  let data=tileBytes(tilePayload(p,ry*cols+((x+rowShift)%cols)));
  for(let j=0,at=i+2+16*pitch;j<512;j+=16,at+=2*pitch){
   for(let b=0;b<8;b++){
    let a=data[j+2*b],v=data[j+2*b+1];
    band[at+b]=rev4[a&15]*16+rev4[v&15];band[at+pitch+b]=rev4[a>>4]*16+rev4[v>>4]
   }
  }
 }
 return band
}

function optical(p,l,art){
 const palette=art.pal.slice(),margin=l.margin||0;
 if(margin){palette.set([66,67,2,l.scale,margin,0],375);palette.set([255,209,93],759)}
 // The illustration continues right up to each marker, with only a narrow
 // honey-coloured moat around the concentric ink and gold squares.
 function frame(x,y){
  let a=Math.min(x,w-1-x),b=Math.min(y,h-1-y);
  let d=Math.max(Math.abs(a-19.5),Math.abs(b-19.5));
  return d<6?254:d<12?253:d<18?255:253
 }
 // Match the source directly outside the data plane. For each of the
 // 125 colour buckets, re-use the nearest printable palette entry.
 const match=new B(125);
 for(let i=0;i<125;i++){
  const R=Math.floor(i/25)*63.75,G=(Math.floor(i/5)%5)*63.75,B0=(i%5)*63.75;
  let best=Infinity;
  for(let j=0;j<253;j++){
   if((j&127)>=125)continue;
   const o=3*j,delta=2*(R-palette[o])**2+3*(G-palette[o+1])**2+(B0-palette[o+2])**2;
   if(delta<best){best=delta;match[i]=j}
  }
 }
 // Protective copies near the frame are exposed to extrapolation error.
 // Constrain the luminance of these copies more tightly than the artwork.
 const shield=new B(256);
 for(let bit=0;bit<2;bit++)for(let i=0;i<125;i++){
  const src=i+128*bit,p=src*3;
  const lum=.299*palette[p]+.587*palette[p+1]+.114*palette[p+2];
  const target=(bit?51:204)+(lum-(bit?51.5:203.5))*.43;
  let best=Infinity;
  for(let j=0;j<125;j++){
   const k=j+128*bit,q=3*k;
   const dr=palette[p]-palette[q],dg=palette[p+1]-palette[q+1],db=palette[p+2]-palette[q+2];
   const diff=.299*dr+.587*dg+.114*db;
   const penalty=(dr-diff)**2+(dg-diff)**2+(db-diff)**2+70*(lum-diff-target)**2;
   if(penalty<best){best=penalty;shield[src]=k}
  }
 }
 const {w,h,cols,rows,scale}=l, cache=new Map(),tmp=new B(w);
 function dataFor(n){
  let a=cache.get(n);if(!a){a=tileBytes(tilePayload(p,n));if(cache.size>Math.max(800,cols*3))cache.delete(cache.keys().next().value);cache.set(n,a)}return a
 }
 const ax=Uint16Array.from({length:w},(_,x)=>Math.min(art.w-1,Math.max(0,Math.floor(x/w*art.w))));
 function row(y,x0=0,x1=w,overview=false){
  const anchor=l.compact?16:12+margin,ry=Math.floor((y-anchor)/80),v=y-anchor-ry*80,bg=Math.max(0,Math.min(art.w-1,Math.floor(y/h*art.w)))*art.w;
  for(let x=x0;x<x1;){
   const rx=Math.floor((x-anchor)/80),end=Math.min(x1,anchor+(rx+1)*80);
   const inside=rx>=0&&ry>=0&&rx<cols&&ry<rows;
   const by=Math.max(0,Math.min(rows-1,ry)),bx=Math.max(0,Math.min(cols-1,rx));
   let code=!overview&&(inside||margin)?dataFor(by*cols+((bx+Math.floor(by*cols/PHI))%cols)):null;
   for(;x<end;x++){
    if(margin&&Math.min(x,w-1-x)<40&&Math.min(y,h-1-y)<40){tmp[x]=frame(x,y);continue}
    let u=x-anchor-rx*80,m=Math.max(Math.min(u,79-u),Math.min(v,79-v)),c=art.idx[bg+ax[x]];
    if(m<8)tmp[x]=m<2?254:m<4?253:m<6?255:253;
    else if(!inside&&margin){
     const a=(rx<0||rx>=cols?v:u)-8,d=anchor-1-Math.min(x,w-1-x,y,h-1-y);
     const bit=a<0||a>=64||d<0||d>=44?-1:rimBit[d*64+a];
     if(bit<0||!code)tmp[x]=126;
     else tmp[x]=(code[((256+(bit>>3))*GOLD_STRIDE)&511]>>(bit&7))&1?127:125
    }
    else if(code&&u>=8&&u<72&&v>=8&&v<72){
     let a=u-8,b=v-8,byte=code[(b>>1)*16+(a>>2)];
     tmp[x]=c+(((byte>>((a&3)+4*(b&1)))&1)<<7)
    }else if(code&&!l.compact)tmp[x]=bandBits(code,u,v)?127:125;
    else tmp[x]=c+(((x+y)&1)<<7);
   }
  }return tmp
 }
 function paint(canvas,left=0,top=0,span=w){
  let ctx=canvas.getContext('2d'),W=canvas.width,H=canvas.height,buf=ctx.createImageData(W,H),pix=buf.data;
  let x0=Math.max(0,Math.floor(left)),x1=Math.min(w,Math.ceil(left+span)),step=span/W,prev=-1,line;
  const artScale=art.w/w;
  const textureX=Int32Array.from({length:W},(_,x)=>Math.max(0,Math.min(art.w-1,Math.floor((left+(x+.5)*step)*artScale+1e-8))));
  let xs=Int32Array.from({length:W},(_,x)=>Math.floor(left+(x+.5)*step));
  for(let j=0;j<H;j++){
   let y=Math.floor(top+(j+.5)*step);
   const textureY=art.w*Math.max(0,Math.min(art.w-1,Math.floor((top+(j+.5)*step)*artScale+1e-8)));
   if(y!==prev&&y>=0&&y<h){line=row(y,x0,x1,step>1.3);prev=y}
   for(let i=0,o=j*W*4;i<W;i++,o+=4){
    let x=xs[i],v=(x<0||x>=w||y<0||y>=h)?127:line[x];
    if(v===126)v=match[art.idx[textureY+textureX[i]]];
    else if(v===125||v===127&&x>=0&&x<w&&y>=0&&y<h)v=shield[(v===127?128:0)+art.idx[textureY+textureX[i]]];
    else if(!l.compact&&(v&127)<125)v=(v&128)+art.idx[textureY+textureX[i]];
    if(l.compact){
     let f=v>>7;
     if(step>1.3&&v<254&&(v&127)<125){let k=v&127;f=.31+.38*(1-(.299*Math.floor(k/25)+.587*(Math.floor(k/5)%5)+.114*(k%5))/4)}
     for(let q=0;q<3;q++)pix[o+q]=art.duo[q]*(1-f)+art.duo[3+q]*f
    }else if(step>1.3&&v!==127&&v<253){
     let a=(v&127)*3;for(let k=0;k<3;k++)pix[o+k]=(palette[a+k]+palette[a+k+384])/2
    }else {pix[o]=palette[v*3];pix[o+1]=palette[v*3+1];pix[o+2]=palette[v*3+2]}
    pix[o+3]=255
   }
  }ctx.putImageData(buf,0,0)
 }
 async function png(progress=()=>{}){
  let lastYield=0,y=0,sw=w*scale,sh=h*scale,bytesRow=sw+1;
  const textureX=Int32Array.from({length:sw},(_,x)=>Math.max(0,Math.min(art.w-1,Math.floor(((x+.5)/scale)*art.w/w+1e-8))));
  let stream=new ReadableStream({async pull(controller){
   if(l.compact){
    if(y>rows){controller.close();return}
    controller.enqueue(bulkStrip(p,l,art,y++));progress(y/(rows+1));await delay();return
   }
   if(y>=h){controller.close();return}
   let end=Math.min(h,y+Math.max(1,Math.floor(512000/(scale*bytesRow))));
   let data=new B((end-y)*scale*bytesRow),offset=0;
   for(;y<end;y++){
    let a=row(y);
    for(let j=0;j<scale;j++){
     offset++;
     const textureY=art.w*Math.max(0,Math.min(art.w-1,Math.floor((y+(j+.5)/scale)*art.w/w+1e-8)));
     for(let x=0;x<sw;x++){
      let v=a[Math.floor(x/scale)];data[offset++]=v===125||v===127?shield[(v===127?128:0)+art.idx[textureY+textureX[x]]]:v===126?match[art.idx[textureY+textureX[x]]]:(v&127)<125?(v&128)+art.idx[textureY+textureX[x]]:v
     }
    }
   }
   controller.enqueue(data);if(y===h||performance.now()-lastYield>48){progress(y/h);lastYield=performance.now();await delay()}
  }});
  let parts=[new B([137,80,78,71,13,10,26,10]),chunk('IHDR',join(bytes(sw),bytes(sh),new B([l.compact?1:8,3,0,0,0]))),chunk('PLTE',l.compact?art.duo:palette)];
  let reader=stream.pipeThrough(new CompressionStream('deflate')).getReader();
  let batch=[],pending=0;
  function flush(){if(batch.length){parts.push(new Blob([chunk('IDAT',join(...batch))]));batch=[];pending=0}}
  for(;;){let {done,value}=await reader.read();if(done)break;batch.push(value);pending+=value.length;if(pending>=2097152)flush()}flush()
  parts.push(chunk('IEND',new B()));return new Blob(parts,{type:'image/png'})
 }
 return {...l,row,paint,png}
}
function chunk(kind,a){let body=join(enc.encode(kind),a);return join(bytes(a.length),body,bytes(crc(body)))}
// Decode our own indexed PNG directly from visible pixel indices, strip by strip.
// Re-encoded images go through the optical path, with no dependency on metadata.
async function nativeRead(file,collector,progress=()=>{}){
 let start=new B(await file.slice(0,820).arrayBuffer());
 if(isDenseHeader(start))return denseRead(file,start,collector,progress);
 if(start.length<815||view(start).getUint32(0)!==0x89504e47||start[25]!==3||start[28]!==0)return false;
 let compact=start[24]===1;
 if(compact?view(start).getUint32(33)!==6: start[24]!==8||view(start).getUint32(33)!==768||!palette.subarray(762).every((v,i)=>start[803+i]===v))return false;
 let W=view(start).getUint32(16),H=view(start).getUint32(20),scale,cols,rows;
 let framed=!compact&&start[416]===66&&start[417]===67&&start[418]===2;
 let margin=framed?start[420]:0;
 requireOk(!framed||margin===32,'Margine PNG non valido.');
 scale=framed?start[419]:1;if(!compact&&!framed)for(;scale<=12;scale++)if((W/scale-24)%80===0&&(H/scale-24)%80===0)break;
 if(scale<1||scale>12)return false;
 cols=(W/scale-(compact?32:24+2*margin))/80;rows=(H/scale-(compact?32:24+2*margin))/80;if(!Number.isInteger(cols)||!Number.isInteger(rows))return false;
 requireOk(cols>0&&rows>0&&cols<=1820&&rows<=1820&&W*H<21500000000,'Dimensioni PNG fuori limite.');
 // Stream the IDAT contents. Never expand the entire image into RGBA.
 let header=new B(8),skip=8,avail=0,remaining=0,send=false,end=false;
 let extract=new TransformStream({transform(buf,ctrl){
   let i=0;
   while(i<buf.length&&!end){
    if(skip){let n=Math.min(buf.length-i,skip);skip-=n;i+=n;continue}
    if(remaining){let n=Math.min(buf.length-i,remaining);if(send)ctrl.enqueue(buf.subarray(i,i+n));i+=n;remaining-=n;if(!remaining)skip=4;continue}
    let n=Math.min(buf.length-i,8-avail);header.set(buf.subarray(i,i+n),avail);avail+=n;i+=n;
    if(avail===8){
     avail=0;remaining=view(header).getUint32(0);let type=view(header).getUint32(4);
     send=type===0x49444154;end=type===0x49454e44;if(!remaining)skip=4
    }
   }
 }});
 let reader=file.stream().pipeThrough(extract).pipeThrough(new DecompressionStream('deflate')).getReader();
 let line=new B((compact?W/8:W)+1),y=0,p=0,blocks=Array.from({length:cols},()=>new B(512)),found=0;
 try{
  for(;;){
   let {value,done}=await reader.read();if(done)break;
   for(let j=0;j<value.length;){
    let n=Math.min(line.length-p,value.length-j);line.set(value.subarray(j,j+n),p);p+=n;j+=n;
    if(p!==line.length)continue;p=0;
    requireOk(y<H);if(line[0]!==0)return false;
    let v=y++-(compact?24:20+margin)*scale;
    if(v<0||v%scale!==Math.floor(scale/2))continue;
    let row=Math.floor(v/scale)%80;
    if(row>=64||v>=rows*80*scale)continue;
    for(let c=0;c<cols;c++){
     let block=blocks[c];if(!row)block.fill(0);
     if(compact){
      let out=(row>>1)*16,src=4+c*10,shift=(row&1)*4;
      for(let j=0;j<8;j++){let v=line[src+j];block[out++]|=rev4[v>>4]<<shift;block[out++]|=rev4[v&15]<<shift}
     }else for(let x=0,k=1+(20+margin+c*80)*scale+Math.floor(scale/2);x<64;x++,k+=scale)
      block[(row>>1)*16+(x>>2)]|=(line[k]>>7)<<((x&3)+4*(row&1));
     if(row===63){let tile=unpackTile(block);if(tile){collector.add(tile);found++}}
    }
    if(row===63){progress(y/H);if(collector.k&&collector.have===collector.k)return true;if(H>4000)await delay()}
   }
  }
 }finally{await reader.cancel().catch(()=>{})}
 return found>0
}
