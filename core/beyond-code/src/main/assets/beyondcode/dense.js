// Static: RGB8 / RGB16. Pixels store quantized artwork plus
// three data residues. The colour of each pixel also keys the next residue.
// The decoder derives the key from the actual pixels. No external artwork.
// The first channel uses a coordinate seed so corruption is confined to a tile.
const headerCount=n=>Math.max(3,Math.ceil(n/233));
const DENSE_MAGIC=0x42435304;
// Walk every Cauchy group once before returning to it. For a contiguous
// loss of L data tiles the worst group loses at most ceil(L / groupCount).
function balancedSlot(id,n,headers){
 let before=Math.ceil(id*headers/n),after=Math.ceil((id+1)*headers/n);
 return after>before?-1:id-after
}
function denseBlock(p,slot,count){
 let a=new B(325),v=view(a);
 if(slot<0){
  // Replicate archive dimensions and ID in independently verified records.
  for(let i=0;i<320;i+=32){
   v.setUint32(i,DENSE_MAGIC);a.set(p.id,i+4);v.setUint32(i+20,p.body.length);
   v.setUint32(i+24,count);v.setUint32(i+28,crc(a,i,i+28))
  }
 }else if(slot<p.k)a.set(p.body.subarray(slot*SIZE,(slot+1)*SIZE));
 else a.set(tilePayload(p,slot).subarray(32));
 v.setUint32(320,crc(a,0,320,~slot));return a
}
function goldenMix(n){n=Math.imul(n+1,0x9e3779b9);return (n^(n>>>16))>>>0}
function pixelMask(c,hash){return Math.imul(c+1,0x79b9)^hash}
function tileStride(n){
 let stride=Math.round(n/PHI);
 function gcd(a,b){while(b){let r=a%b;a=b;b=r}return a}
 while(gcd(n,stride)!==1)stride++;
 return stride
}
// BCS5: a 13 × 5 tile stores 325 octets. The last octet is padding.
// Use 13 low bits per channel and one additional bit in the joint parity
// of the three high triplets. Select the nearest valid RGB vector.
// The next pixel is keyed by all three visible triplets, including parity.
function write40(buf,at,rgb,data,pos,hash,last){
 const a=data[pos],b=data[pos+1],c=data[pos+2],d=data[pos+3],e=data[pos+4];
 const key=pixelMask(last,hash>>>16);
 const u=((a|b<<8)^key)&8191,v=((b>>5|c<<3|d<<11)^(hash>>>3)^key)&8191,w=((d>>2|e<<6)^hash^key)&8191;
 const r=(rgb>>16)*257-u,g=((rgb>>8)&255)*257-v,t=(rgb&255)*257-w;
 let x=Math.max(0,Math.min(7,(r+4096)>>13)),y=Math.max(0,Math.min(7,(g+4096)>>13)),z=Math.max(0,Math.min(7,(t+4096)>>13));
 if((x^y^z^(e>>7)^(key>>13))&1){
  const dr=r-x*8192,dg=g-y*8192,db=t-z*8192;
  const sr=x===0||x<7&&dr>=0?1:-1,sg=y===0||y<7&&dg>=0?1:-1,sb=z===0||z<7&&db>=0?1:-1;
  const er=4096-dr*sr,eg=4096-dg*sg,eb=4096-db*sb;
  if(eg*1.5<er&&eg*1.5<eb*.75)y+=sg;else if(er<eb*.75)x+=sr;else z+=sb
 }
 buf[at]=(x<<5)|(u>>8);buf[at+1]=u;buf[at+2]=(y<<5)|(v>>8);buf[at+3]=v;buf[at+4]=(z<<5)|(w>>8);buf[at+5]=w;
 return x<<6|y<<3|z
}
function read40(raw,at,data,pos,hash,last){
 const r=raw[at]<<8|raw[at+1],g=raw[at+2]<<8|raw[at+3],b=raw[at+4]<<8|raw[at+5];
 const key=pixelMask(last,hash>>>16);
 const u=(r^key)&8191,v=(g^(hash>>>3)^key)&8191,w=(b^hash^key)&8191;
 data[pos]=u;data[pos+1]=u>>8|v<<5;data[pos+2]=v>>3;data[pos+3]=v>>11|w<<2;
 data[pos+4]=w>>6|(((r^g^b^key)>>13)&1)<<7;
 return (r>>13)<<6|(g>>13)<<3|b>>13
}
function staticImage(p,l,art){
 if(!l.dense)return optical(p,l,art);
 const {w,h,cols,rows,dx,dy,count,depth}=l,wide=depth===16,step=wide?6:3,pitch=1+w*step;
 const stride=tileStride(count),A=art.w,src=art.rgb;
 const mapX=Uint16Array.from({length:w},(_,x)=>Math.floor((x+.5)*A/w)*4);
 const mapY=Uint32Array.from({length:h},(_,y)=>Math.floor((y+.5)*A/h)*A*4);
 // The quiet frame and four registration marks use the same carrier as the painting.
 function target(x,y){
  let a=Math.min(x,w-1-x),b=Math.min(y,h-1-y),s=Math.min(w,h);
  // Three concentric marks, scaled by inverse powers of phi. Painting runs to the edge.
  const radius=.045084971874737;
  if(a<radius*1.35*s&&b<radius*1.35*s){
   let d=Math.max(Math.abs((a+.5)/s-radius*.72),Math.abs((b+.5)/s-radius*.72))/radius;
   if(d<.58)return d<.162?0x171329:d<.303?(x<w/2&&y<h/2?0xffcb62:0xffe6a3):d<.51?0x18162b:0xc38d3a
  }
  let j=mapY[y]+mapX[x];return src[j]*65536+src[j+1]*256+src[j+2]
 }
 // Systematic blocks are now 320 B plus CRC, with sparse interleaved headers.
 const copies=headerCount(count);
 function encodeTile(id,buf,offset,line){
  const data=denseBlock(p,balancedSlot(id,count,copies),count);
  let hash=goldenMix(id),pos=0,baseX=id%cols*dx,baseY=Math.floor(id/cols)*dy,previous=0;
  let mask=wide?4095:15,shift=wide?12:4,mult=wide?257:1;
  for(let j=0;j<dy;j++){
   let at=offset+j*line;
   for(let i=0;i<dx;i++){
    let rgb=target(baseX+i,baseY+j);
    if(wide){
     hash=Math.imul(hash,1664525)+1013904223|0;
     previous=write40(buf,at,rgb,data,pos,hash,previous);
     at+=6;pos+=5;continue
    }
    for(let b=16;b>=0;b-=8){
     let n=pos>>1,pair=wide?(pos&1?data[n]>>4|data[n+1]<<4:data[n]|data[n+1]<<8):data[n]>>((pos&1)*4);
     pos+=wide?3:1;
     hash=(Math.imul(hash,1664525)+1013904223)|0;
     let residue=(pair^pixelMask(previous,hash>>>16))&mask;
     let want=((rgb>>>b)&255)*mult;
     let hi=Math.max(0,Math.min(15,(want-residue+((mask+1)>>1))>>shift));
     let v=(hi<<shift)+residue;
     if(wide)buf[at++]=v>>>8;
     buf[at++]=v;previous=hi
    }
   }
  }
 }
 function paint(canvas,left=0,top=0,span=w){
  const W=canvas.width,H=canvas.height,ctx=canvas.getContext('2d'),im=ctx.createImageData(W,H),pix=im.data;
  const scale=span/W,exact=scale<1.6&&W*H<4300000;
  // At overview scale use the target colours. On zoom draw encoded channels.
  let line=dx*step,cache=new Map();
  for(let j=0;j<H;j++){
   let y=Math.max(0,Math.min(h-1,Math.floor(top+(j+.5)*scale))),ry=Math.floor(y/dy);
   if(exact&&j>0&&ry!==Math.floor((top+(j-.5)*scale)/dy))cache.clear();
   for(let x=0,o=j*W*4;x<W;x++,o+=4){
    let X=Math.max(0,Math.min(w-1,Math.floor(left+(x+.5)*scale)));
    if(exact){
     let i=ry*cols+Math.floor(X/dx),tile=cache.get(i);
     if(!tile){tile=new B(line*dy);encodeTile(i,tile,0,line);cache.set(i,tile)}
     let k=(y%dy)*line+(X%dx)*step;
     pix[o]=tile[k];pix[o+1]=tile[k+step/3];pix[o+2]=tile[k+step*2/3]
    }else{
     let rgb=target(X,y);pix[o]=rgb>>>16;pix[o+1]=(rgb>>>8)&255;pix[o+2]=rgb&255
    }
    pix[o+3]=255
   }
  }
  ctx.putImageData(im,0,0)
 }
 // A PNG-compatible zlib stream with stored blocks at fixed offsets. Damage
 // inside one block cannot invalidate the boundaries of all subsequent strips.
 async function png(progress=()=>{}){
  let parts=[new B([137,80,78,71,13,10,26,10]),chunk('IHDR',join(bytes(w),bytes(h),new B([depth,2,0,0,0])))];
  let s1=1,s2=0,last=0,batch=[],pending=0;
  const raw=new B(pitch*dy);
  for(let r=0;r<rows;r++){
   for(let x=0;x<cols;x++)encodeTile(r*cols+x,raw,1+x*dx*step,pitch);
   let body=new B(raw.length+Math.ceil(raw.length/65535)*5+(r===0?2:0)+(r===rows-1?4:0)),at=0;
   if(!r){body[0]=120;body[1]=wide?218:156;at=2}
   for(let i=0;i<raw.length;){
    let len=Math.min(65535,raw.length-i);
    body[at++]=Number(r===rows-1&&i+len===raw.length);
    body[at++]=len;body[at++]=len>>8;body[at++]=~len;body[at++]=~len>>8;
    body.set(raw.subarray(i,i+len),at);at+=len;i+=len
   }
   for(let i=0;i<raw.length;){
    let stop=Math.min(raw.length,i+5552);for(;i<stop;i++){s1+=raw[i];s2+=s1}
    s1%=65521;s2%=65521
   }
   if(r===rows-1)body.set(bytes(s2*65536+s1),at);
   let part=chunk('IDAT',body);batch.push(part);pending+=part.length;
   if(pending>=4194304||r===rows-1){
    const block=new Blob(batch);await block.slice(-1).arrayBuffer();parts.push(block);batch=[];pending=0
   }
   if(r===rows-1||r%12===0||performance.now()-last>46){progress((r+1)/rows);await delay();last=performance.now()}
  }
  parts.push(chunk('IEND',new B()));return new Blob(parts,{type:'image/png'})
 }
 return {...l,paint,png}
}
function isDenseHeader(a){
 if(a.length<48)return false;
 let v=view(a);return v.getUint32(0)===0x89504e47&&v.getUint32(12)===0x49484452&&a[25]===2&&(a[24]===8||a[24]===16)&&a[28]===0&&v.getUint32(37)===0x49444154&&a[41]===120&&(a[42]===1||a[42]===94||a[42]===156||a[42]===218)&&a[43]===0
}
async function denseRead(file,start,c,progress){
 let v=view(start),w=v.getUint32(16),h=v.getUint32(20),wide=start[24]===16,vector=wide&&start[42]===218,balanced=vector||start[42]===156,fresh=balanced||start[42]===94,dx=vector?13:fresh?(wide?9:18):(wide?10:16),dy=vector?5:fresh?(wide?8:12):(wide?8:15),step=wide?6:3;
 let pitch=1+w*step,cols=w/dx,rows=h/dy,rawSize=pitch*dy,strip=rawSize+Math.ceil(rawSize/65535)*5+12;
 if(!Number.isInteger(cols)||!Number.isInteger(rows)||!cols||!rows||w>16300||h>16300||v.getUint32(33)!==strip-10)return false;
 let count=cols*rows,stride=tileStride(count),copies=headerCount(count),record=null,waiting=[];
 function takeBlock(id,data){
  let slot=balanced?balancedSlot(id,count,copies):(id*stride)%count-copies,v=view(data);
  if(slot<0){
   if(record)return;
   for(let j=0;j<320;j+=32){
    if(v.getUint32(j)!==DENSE_MAGIC||v.getUint32(j+24)!==count||v.getUint32(j+28)!==crc(data,j,j+28))continue;
    let size=v.getUint32(j+20),k=Math.ceil(size/SIZE);
    const smallCanvas=balanced&&!wide&&cols===11&&rows===17;
    if(size<40||size>cap+1063||k>count-copies||(!smallCanvas&&count-copies>4*k+16))continue;
    record={size,k,id:hex(data.subarray(j+4,j+20)),err:0};
    for(let b of waiting)c.add({...record,...b});
    valid+=waiting.length;waiting=[];return
   }
   invalid++;return
  }
  if(v.getUint32(320)!==crc(data,0,320,~slot)){invalid++;return}
  let part=data.slice(0,320);
  if(record){c.add({...record,slot,part});valid++}
  else if(waiting.length<4096)waiting.push({slot,part})
 }
 let pos=33,raw=new B(rawSize),last=0,data=new B(360),valid=0,invalid=0;
 const mask=wide?4095:15,shift=wide?12:4;
 for(let r=0;r<rows;r++){
  let len=strip+(r===0?2:0)+(r===rows-1?4:0);
  if(pos+len>file.size)break;
  let packed=new B(await file.slice(pos,pos+len).arrayBuffer());pos+=len;
  for(let i=0,j=r===0?10:8;i<rawSize;){
   let n=Math.min(rawSize-i,65535);j+=5;raw.set(packed.subarray(j,j+n),i);j+=n;i+=n
  }
  for(let x=0;x<cols;x++){
   let id=r*cols+x,hash=goldenMix(id),previous=0,bit=0;
   data.fill(0);
   for(let j=0;j<dy;j++){
    let at=j*pitch+1+x*dx*step;
    if(vector){
     for(let pixel=0;pixel<dx;pixel++){
      hash=Math.imul(hash,1664525)+1013904223|0;
      previous=read40(raw,at,data,bit,hash,previous);bit+=5;at+=6
     }
     continue
    }
    for(let b=0;b<dx*3;b++){
     let value=wide?raw[at++]*256+raw[at++]:raw[at++];
     hash=(Math.imul(hash,1664525)+1013904223)|0;
     let residue=(value^pixelMask(previous,hash>>>16))&mask;
     previous=value>>shift;
     let n=bit>>1,offset=(bit&1)*4;data[n]|=residue<<offset;
     if(wide)data[n+1]|=residue>>(8-offset);
     bit+=wide?3:1
    }
   }
   if(fresh){takeBlock(id,data);continue}
   let d=view(data);
   if(d.getUint32(0)!==MAGIC||d.getUint32(28)!==checkTile(data)){invalid++;continue}
   let size=d.getUint32(20),slot=d.getUint32(24),k=Math.ceil(size/SIZE);
   if(size<40||size>cap+1063||slot>=4*k+16||slot>=cols*rows||k>cols*rows||Math.floor(slot/stripes(k))-groupLen(k,slot%stripes(k))>=192){invalid++;continue}
   c.add({id:hex(data.subarray(4,20)),size,k,slot,part:data.slice(32,352),err:0});valid++
  }
  if(performance.now()-last>40){progress((r+1)/rows);last=performance.now();await delay()}
 }
 c.rejected=(c.rejected||0)+invalid;
 progress(1);
 requireOk(valid,'PNG alterato o non riconosciuto. Usa il file originale senza conversioni.');
 c.digital=true;return true
}
