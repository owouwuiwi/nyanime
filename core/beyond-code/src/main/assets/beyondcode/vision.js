// Detect a square-within-square by the isolated centre and dark/light runs.
// Work in a luminance plane so hue and white balance carry no required bits.
// Elevate softened annular edges on a separate plane used only for
// localization. Validate each candidate against the untouched luminance.
function markers(a,W,H,soft=false){
 const result=normalMarkers(a,W,H,soft);
 if(result.length>=11||Math.min(W,H)<300||W*H>12000000)return result;
 const e=a.slice(),r=Math.max(2,Math.round(Math.min(W,H)/175)),d=r*W;
 for(let y=r;y<H-r;y++)for(let x=r,i=y*W+r;x<W-r;x++,i++){
   const ref=(a[i+r]+a[i-r]+a[i+d]+a[i-d]+a[i+d+r]+a[i+d-r]+a[i-d+r]+a[i-d-r])/8;
   e[i]=Math.min(255,Math.max(0,Math.round(a[i]+2.4*(a[i]-ref))))
 }
 for(let q of normalMarkers(e,W,H,true)){
   if(result.length>=128)break;
   if(q.r<r*.8||result.some(p=>Math.hypot(p.x-q.x,p.y-q.y)<q.r*.8))continue;
   const core=a[Math.round(q.y)*W+Math.round(q.x)];if(core>99)continue;
   let evidence=0;
   for(let j=0;j<16;j++){
    const dx=Math.cos(j*Math.PI/8)*q.r,dy=Math.sin(j*Math.PI/8)*q.r;
    const at=k=>a[Math.round(q.y+dy*k)*W+Math.round(q.x+dx*k)];
    const light=Math.max(at(.68),at(.83),at(1)),dark=Math.min(at(1.19),at(1.38),at(1.58));
    if(light>core+30&&light>dark+22&&light>110)evidence++
   }
   if(evidence>=14){q.i=result.length;result.push(q)}
 }
 return result
}
function normalMarkers(a,W,H,soft=false){
 let seen=new B(a.length),stack=new Int32Array(50000),out=[];
 function axis(x,y,dx,dy,rad){
  let state=0,edges=[];
  for(let i=1;i<=rad*2.7+3;i++){
   let u=x+i*dx,v=y+i*dy;if(u<0||v<0||u>=W||v>=H)break;
   let b=a[v*W+u];if((state%2===0&&b>132)||(state%2===1&&b<116)){
    let last=a[(v-dy)*W+u-dx];
    edges.push(i-1+Math.max(0,Math.min(1,(127-last)/(b-last||1))));if(++state===3)break
   }
  }
  if(edges.length<3||edges[0]<rad*.22||edges[2]>rad*2.55||edges[2]<rad*.98)return null;
  let p=edges[1]-edges[0],q=edges[2]-edges[1];
  if(Math.min(p,q)<rad*.22||Math.max(p,q)>rad*1.12)return null;return edges
 }
 for(let s=0;s<a.length;s++){
  if(seen[s]||a[s]>103)continue;
  let top=1,n=0,sx=0,sy=0,x0=W,x1=0,y0=H,y1=0;stack[0]=s;seen[s]=1;
  while(top){
   let i=stack[--top],x=i%W,y=(i-x)/W;n++;sx+=x;sy+=y;
   x0=Math.min(x,x0);x1=Math.max(x,x1);y0=Math.min(y,y0);y1=Math.max(y,y1);
   for(let j=0;j<4;j++){
    let p=i+(j===0?1:j===1?-1:j===2?W:-W);
    if(p>=0&&p<a.length&&!seen[p]&&a[p]<116&&top<49999){seen[p]=1;stack[top++]=p}
   }
  }
  let w=x1-x0+1,h=y1-y0+1;
  if(n<24||n>250000||n<w*h*.36||w/h<.42||w/h>2.36)continue;
  let rad=Math.sqrt(n),x=Math.round(sx/n),y=Math.round(sy/n);if(a[y*W+x]>95)continue;
  let left=axis(x,y,-1,0,rad);if(!left)continue;
  let right=axis(x,y,1,0,rad),up=axis(x,y,0,-1,rad),down=axis(x,y,0,1,rad);
  if(!right||!up||!down)continue;
  let cx=0,cy=0;
  for(let k=0;k<3;k++){cx+=(right[k]-left[k])/6;cy+=(down[k]-up[k])/6}
  if(Math.abs(cx)>rad*.34||Math.abs(cy)>rad*.34)continue;
  let matches=0;
  for(let k=0;k<16;k++){
   let theta=k*Math.PI/8,dx=Math.cos(theta)*rad,dy=Math.sin(theta)*rad;
   let at=t=>a[Math.round(y+cy+dy*t)*W+Math.round(x+cx+dx*t)];
   if(Math.max(at(.8),at(.91))>172&&Math.min(at(1.23),at(1.44),at(1.66))<96)matches++
  }
  if(matches<(soft?9:13))continue;
  out.push({x:x+cx,y:y+cy,r:rad,i:out.length});
  if(out.length>=1800)break
 }
 return out
}
function quads(pts){
 let result=[],seen=new Set();
 const dist=(a,b)=>Math.hypot(a.x-b.x,a.y-b.y);
 for(let a of pts){
  let near=[];
  for(let p of pts){let d=dist(a,p),k=d/Math.sqrt(a.r*p.r);if(k>13.3&&k<26.7)near.push({p,d,k})}
  near.sort((p,q)=>Math.abs(p.k-20)-Math.abs(q.k-20));near.length=Math.min(near.length,8);
  for(let {p:b,d:d1} of near)for(let {p:d,d:d2} of near){
   let ux=b.x-a.x,uy=b.y-a.y,vx=d.x-a.x,vy=d.y-a.y;
   if(ux*vy-uy*vx<.74*d1*d2||d1/d2<.46||d1/d2>2.18)continue;
   let pred={x:b.x+vx,y:b.y+vy},c,limit=.33*(d1+d2)/2;
   for(let p of pts){let delta=dist(p,pred);if(delta<limit){c=p;limit=delta}}
   if(!c)continue;
   let key=[a.i,b.i,c.i,d.i].sort((x,y)=>x-y).join('-');if(seen.has(key))continue;
   seen.add(key);result.push([a,b,c,d])
  }
 }
 return result
}
function sample(a,W,H,quad,offset=0){
 const [p,q,r,s]=quad,dx1=q.x-r.x,dx2=s.x-r.x,dx3=p.x-q.x+r.x-s.x,dy1=q.y-r.y,dy2=s.y-r.y,dy3=p.y-q.y+r.y-s.y;
 let den=dx1*dy2-dx2*dy1,g=(dx3*dy2-dx2*dy3)/den,h=(dx1*dy3-dx3*dy1)/den;
 let A=q.x*(g+1)-p.x,D=q.y*(g+1)-p.y,E=s.y*(h+1)-p.y,F=s.x*(h+1)-p.x;
 const samples=new B(4096);if(offset)samples.full=new B(6400);
 function lum(x,y){
  let i=Math.floor(x),j=Math.floor(y),b=j*W+i,u=x-i,v=y-j;
  return (a[b]*(1-u)+a[b+1]*u)*(1-v)+(a[b+W]*(1-u)+a[b+1+W]*u)*v
 }
 const rad=offset===2?0:Math.min(2,Math.hypot(A,D)/80*.19);
 for(let y=offset?-8:0;y<(offset?72:64);y++)for(let x=offset?-8:0;x<(offset?72:64);x++){
  let u=(x+8.5)/80,v=(y+8.5)/80,w=1+u*g+v*h,X=(A*u+F*v+p.x)/w,Y=(D*u+E*v+p.y)/w;
  let t=lum(X,Y);
  if(rad>.48)t=(t*2+lum(X-rad,Y-rad)+lum(X+rad,Y-rad)+lum(X+rad,Y+rad)+lum(X-rad,Y+rad))/6;
  if(x>=0&&y>=0&&x<64&&y<64)samples[y*64+x]=t;if(offset)samples.full[(y+8)*80+x+8]=t
 }
 // Defer all extra sampling until both ordinary and gutter decoders fail.
 // Extrapolate the projective transform independently on each of four sides.
 if(offset){
  let cache=new Int16Array(168*168).fill(-1);
  samples.rim=(x,y)=>{
   const key=(y+44)*168+x+44;
   if(cache[key]>=0)return cache[key];
   const u=(x+.5)/80,v=(y+.5)/80,w=1+u*g+v*h,X=(A*u+F*v+p.x)/w,Y=(D*u+E*v+p.y)/w;
   if(!(X>=0&&X<W-1&&Y>=0&&Y<H-1))return cache[key]=128;
   let t=lum(X,Y);
   if(rad>.48&&X>=rad&&X<W-1-rad&&Y>=rad&&Y<H-1-rad)
    t=(t*2+lum(X-rad,Y-rad)+lum(X+rad,Y-rad)+lum(X+rad,Y+rad)+lum(X-rad,Y+rad))/6;
   return cache[key]=Math.round(t)
  }
 }
 return samples
}
function readGrid(a,adaptive){
 let bits=new B(4096),quality=new B(4096);
 for(let yy=0;yy<64;yy+=8)for(let xx=0;xx<64;xx+=8){
  let t=128,lo=0,hi=0;
  if(adaptive){
   for(let iter=0;iter<3;iter++){
    let n=0;lo=hi=0;
    for(let i=0;i<8;i++)for(let j=0;j<8;j++){
     let v=a[(yy+i)*64+xx+j];if(v<t){lo+=v;n++}else hi+=v
    }
    if(!n||n===64)break;lo/=n;hi/=(64-n);t=(lo+hi)*.5
   }
   t=t*.83+127*.17
  }
  for(let i=0;i<8;i++)for(let j=0;j<8;j++){
   let k=(yy+i)*64+xx+j,delta=a[k]-t;
   if(adaptive===2&&xx+j>0&&xx+j<63&&yy+i>0&&yy+i<63)
    delta+=.48*(a[k]-(a[k-1]+a[k+1]+a[k-64]+a[k+64])/4);
   bits[k]=delta<0?1:0;quality[k]=Math.min(255,Math.abs(delta)*2)
  }
 }
 let attempts=[];
 for(let rot=0;rot<8;rot++){
  let z=new B(512),score=new B(512).fill(255);
  for(let y=0;y<64;y++)for(let x=0;x<64;x++){
   let u=(rot&4)?63-x:x,v=y,k=(rot&3)===0?v*64+u:(rot&3)===1?u*64+63-v:(rot&3)===2?(63-v)*64+63-u:(63-u)*64+v;
   let b=(y>>1)*16+(x>>2);
   z[b]|=bits[k]<<((x&3)+4*(y&1));score[b]=Math.min(score[b],quality[k])
  }
  let mismatches=0;
  for(let j=0;j<4;j++){let v=z[j*4]^whitening[j*4]^((MAGIC>>>(24-j*8))&255);while(v){mismatches++;v&=v-1}}
  attempts.push({z,score,mismatches,rot})
 }
 attempts.sort((a,b)=>a.mismatches-b.mismatches);
 for(let x of attempts){let t=unpackTile(x.z,x.score);if(t)return t}
 if(a.full){
  for(let {z,score,rot,mismatches} of attempts){

   let directScores=new B(512),patch=z.slice(),blend=z.slice(),rating=score.slice();
   for(let b=0;b<256;b++){
    let byte=0,conf=255;
    for(let d=0;d<8;d++){
     let n=8*b+d,f=n>>9,m=n&511,x=f<2?8+(m&63):(f===2?0:72)+(m&7),y=f<2?(f?72:0)+(m>>6):8+(m>>3);
     let u=(rot&4)?79-x:x,v=y,k=(rot&3)===0?v*80+u:(rot&3)===1?u*80+79-v:(rot&3)===2?(79-v)*80+79-u:(79-u)*80+v;
     let value=a.full[k]-128;if(value<0)byte|=1<<d;conf=Math.min(conf,Math.abs(value)*2)
    }
    let pos=(b*GOLD_STRIDE)&511;patch[pos]=byte;directScores[pos]=conf;
    if(conf>score[pos]+4){blend[pos]=byte;rating[pos]=conf}
   }
   let alt=unpackTile(patch)||unpackTile(blend,rating);
   if(alt){alt.band=true;return alt}
   if(a.rim)for(let side=0;side<4;side++){
    const pure=patch.slice(),mix=blend.slice(),confidence=rating.slice();
    let seen=0;
    for(let i=0;i<256;i++){
     let byte=0,conf=255;
     for(let j=0;j<8;j++){
      const depth=rimDepth[i*8+j],r=(side&1)?80+depth:-1-depth,t=8+4*(i&15)+(j&3);
      let x=side<2?t:r,y=side<2?r:t;
      if(rot&4)x=79-x;
      for(let k=rot&3;k;k--){const tmp=x;x=79-y;y=tmp}
      const value=a.rim(x,y)-128;if(value<0)byte|=1<<j;
      if(value)seen++;conf=Math.min(conf,Math.abs(value)*2)
     }
     let pos=((256+i)*GOLD_STRIDE)&511;
     pure[pos]=byte;directScores[pos]=conf;
     if(conf>score[pos]+4){mix[pos]=byte;confidence[pos]=conf}
    }
    if(seen<256)continue;
    let repaired=unpackTile(pure)||unpackTile(mix);
    if(!repaired){let errors=0;for(let j=0;j<4;j++){let v=pure[j*4]^whitening[j*4]^((MAGIC>>>(24-j*8))&255);while(v){errors++;v&=v-1}}if(errors<8)repaired=unpackTile(pure,directScores)}
    if(!repaired&&mismatches<9)repaired=unpackTile(mix,confidence);
    if(repaired){repaired.band=repaired.edge=true;return repaired}
   }
  }
 }
 return null
}
// Estimate a projective transform from the four outer markers. Their centres
// are 20 modules from the sides. Cross-check predictions against the smaller lattice.
function projection([p,q,r,s]){
 const dx1=q.x-r.x,dx2=s.x-r.x,dx3=p.x-q.x+r.x-s.x,dy1=q.y-r.y,dy2=s.y-r.y,dy3=p.y-q.y+r.y-s.y;
 const den=dx1*dy2-dx2*dy1,g=(dx3*dy2-dx2*dy3)/den,h=(dx1*dy3-dx3*dy1)/den;
 let A=q.x*(g+1)-p.x,D=q.y*(g+1)-p.y,E=s.y*(h+1)-p.y,F=s.x*(h+1)-p.x;
 return (u,v)=>{let w=1+u*g+v*h;return {x:(A*u+F*v+p.x)/w,y:(D*u+E*v+p.y)/w}}
}
function boardGrid(points){
 if(points.length<4||points.length>520)return null;
 let pool=points.slice().sort((a,b)=>b.r-a.r).slice(0,13),best=null,high=0;
 const dist=(a,b)=>Math.hypot(a.x-b.x,a.y-b.y);
 for(let i=0;i<pool.length-3;i++)for(let j=i+1;j<pool.length-2;j++)
 for(let k=j+1;k<pool.length-1;k++)for(let l=k+1;l<pool.length;l++){
  if(pool[l].r<.37*pool[i].r)continue;
  const corners=[pool[i],pool[j],pool[k],pool[l]];
  const x=corners.reduce((s,a)=>s+a.x/4,0),y=corners.reduce((s,a)=>s+a.y/4,0);
  corners.sort((a,b)=>Math.atan2(a.y-y,a.x-x)-Math.atan2(b.y-y,b.x-x));
  let area=0,min=Infinity,max=0,ratio=0;
  for(let t=0;t<4;t++){let a=corners[t],b=corners[(t+1)%4],c=corners[(t+2)%4],d=dist(a,b);
   if((b.x-a.x)*(c.y-b.y)-(b.y-a.y)*(c.x-b.x)<.38*d*dist(b,c)){min=0;break}
   min=Math.min(min,d);max=Math.max(max,d);area+=(a.x*b.y-a.y*b.x)*.5;ratio+=a.r*.25
  }
  if(!min||min/max<.3||area<2500)continue;
  let estimate=(12*Math.sqrt(area)/ratio-48)/80,mid=Math.round(estimate);
  if(mid<1||mid>25)continue;
  const project=projection(corners);
  for(let n=Math.max(2,mid-1);n<=mid+1;n++){
   if(Math.abs(estimate-n)>.45*n)continue;
   let d=n*80+48,score=0,at=(i,j)=>project((24+i*80)/d,(24+j*80)/d);
   for(let [xx,yy] of [[0,0],[0,n],[n,0],[n,n],[1,1],[n-1,n-1]]){
    let u=at(xx,yy),minDist=Infinity;
    for(let b of points)if(b.r<ratio*.64)minDist=Math.min(minDist,dist(u,b));
    if(minDist<ratio*.42)score+=1-minDist/ratio
   }
   if(score>high&&score>1.3){high=score;best={at,n,score,corners,ratio}}
  }
 }
 if(!best)return null;
 let {n,at,ratio}=best;
 let nodes=Array.from({length:n+1},(_,y)=>Array.from({length:n+1},(_,x)=>{
  let predicted=at(x,y),best=predicted,err=ratio*.18;
  for(let p of points){let e=dist(predicted,p);if(e<err){best=p;err=e}}
  return best
 })),tiles=[];
 for(let y=0;y<n;y++)for(let x=0;x<n;x++)tiles.push([nodes[y][x],nodes[y][x+1],nodes[y+1][x+1],nodes[y+1][x]]);
 return {tiles,n,score:best.score}
}
async function scanPixels(img,collector,progress=()=>{}){
 let W=img.width,H=img.height,data=img.data,a=new B(W*H);
 for(let i=0,j=0;i<a.length;i++,j+=4)a[i]=(77*data[j]+150*data[j+1]+29*data[j+2])>>8;
 // Normalize underexposure locally using clipped black/white levels.
 const originalPlane=a.slice();let hist=new Uint32Array(256);for(let i=0;i<a.length;i+=7)hist[a[i]]++;
 let lower=0,upper=255,want=a.length/700,acc=0;
 while(lower<110&&(acc+=hist[lower])<want)lower++;acc=0;
 while(upper>145&&(acc+=hist[upper])<want)upper--;
 if(upper-lower>=100&&(upper<220||lower>35)){
  let lut=B.from({length:256},(_,i)=>Math.min(255,Math.max(0,Math.round((i-lower)*237/(upper-lower)+9))));
  for(let j=0;j<a.length;j++)a[j]=lut[a[j]]
 }
 let pts=markers(a,W,H),board=boardGrid(pts),qs=quads(pts),found=0,band=0,edge=0,deblurred=0;
 const known=new Set();
 async function evaluate(gridList,plane,retry=false){let qs=gridList;
 for(let i=0;i<qs.length;i++){
  let grid=sample(plane,W,H,qs[i]),t=readGrid(grid,0)||readGrid(grid,1)||readGrid(grid,2);
  if(!t&&qs.length<160)t=readGrid(sample(plane,W,H,qs[i],1),0);
  if(!t&&qs.length<145&&!retry){
    let raw=sample(plane,W,H,qs[i],2);t=equalizeSkew(raw,qs[i]);if(t)t.deblur=true;
    if(!t)for(let alpha of [.17,.30,0,1,2]){
     let inv=Number.isInteger(alpha)?mmse(raw,inverseKernels[alpha]):invertBlur(raw,alpha);
     t=combinedGrid(inv)||readGrid(inv,0);if(t){t.deblur=true;break}
    }
    if(!t&&qs.length<=24)for(let coeff of extendedKernels){
      t=combinedGrid(mmse(raw,coeff),true);
      if(t){t.deblur=true;break}
    }
  }
  if(t&&!known.has(t.id+t.slot)){known.add(t.id+t.slot);collector.add(t);found++;if(t.deblur)deblurred++;if(t.band)band++;if(t.edge)edge++}
  if(i%8===7){progress((i+1)/qs.length);await delay()}
  if(collector.k&&collector.have===collector.k)break
 }
 }
 let refined=null;
 if(pts.length<26&&W*H<10500000){
   refined=perspectiveBoard(originalPlane,W,H);if(refined){board=refined;await evaluate(refined.tiles,originalPlane)}
 }
 if(board&&!refined)await evaluate(board.tiles,a);
 if(!collector.k||collector.have<collector.k)await evaluate(qs,a);
 if((!collector.k||collector.have<collector.k)&&pts.length>=3&&pts.length<100&&qs.length<90&&a.length<=9000000){
  // A second observation model for softened edges. Nothing from it is trusted
  // until the block checksum, file identity and SHA-256 checks succeed.
  let crisp=a.slice();
  for(let y=2;y<H-2;y++)for(let x=2,k=y*W+2;x<W-2;x++,k++){
   let l=a[k],base=(a[k-2]+a[k+2]+a[k-2*W]+a[k+2*W])/4;
   crisp[k]=Math.max(0,Math.min(255,l+.68*(l-base)))
  }
  let fine=markers(crisp,W,H,true),candidate=quads(fine);
  if(candidate.length<180)await evaluate(candidate,crisp,true);
  if(collector.have<collector.k||!collector.k){
   let soft=markers(a,W,H,true),more=quads(soft);
   if(more.length<180)await evaluate(more,a,true)
  }
 }
 return {marks:Math.max(pts.length,refined?.matched||0),quads:Math.max(qs.length,refined?.tiles?.length||0),found,band,edge,deblurred,board:board?.n||0}
}
async function scanFile(file,collector,progress){
 requireOk(file.size<3000*1024*1024,'Immagine troppo grande per questo browser.');
 if(await nativeRead(file,collector,progress))return {found:1,native:true};
 requireOk(file.size<150*1024*1024,'Per immagini molto grandi usa il PNG originale di Beyond Code.');let img=await createImageBitmap(file);
 try{
  let c=document.createElement('canvas'),s=Math.min(1,Math.sqrt(18000000/(img.width*img.height)),6000/Math.max(img.width,img.height));
  c.width=Math.floor(img.width*s);c.height=Math.floor(img.height*s);
  let ctx=c.getContext('2d',{willReadFrequently:true});ctx.fillStyle='white';ctx.fillRect(0,0,c.width,c.height);ctx.drawImage(img,0,0,c.width,c.height);
  return await scanPixels(ctx.getImageData(0,0,c.width,c.height),collector,progress)
 }finally{img.close()}
}
// Separable regularized inverse of neighbouring module spill. Estimate the
// illumination bias in a broader box. Reject every candidate failing RS and CRC.
function invertBlur(raw,alpha){
 const n=168,area=n*n,src=new Float32Array(area),tmp=new Float32Array(area);
 let active=new B(area);
 for(let y=-44;y<124;y++)for(let x=-44;x<124;x++){
  if((x<0||x>=80)&&(y<0||y>=80))continue;
  let k=(y+44)*n+x+44;
  src[k]=raw.rim(x,y)-128;active[k]=1
 }
 const a=alpha,b=alpha*alpha*.88,c=alpha*b*.76,scale=1/(1-2*(a-b+c));
 function pass(source,to,stride){
  for(let k=0;k<area;k++)if(active[k]){
   let m=source[k];
   let u=(source[k-stride]||0)+(source[k+stride]||0),v=(source[k-2*stride]||0)+(source[k+2*stride]||0),w=(source[k-3*stride]||0)+(source[k+3*stride]||0);
   to[k]=(m-a*u+b*v-c*w)*scale
  }
 }
 pass(src,tmp,1);pass(tmp,src,n);
 let im=new B(4096),buf=new B(area);im.full=new B(6400);
 for(let y=0,k=0;y<n;y++)for(let x=0;x<n;x++,k++){
  let v=src[k];
  if(active[k]&&x>=3&&x<n-3&&y>=3&&y<n-3){
   let mean=tmp[k-3]+tmp[k+3]+tmp[k-3*n]+tmp[k+3*n]+tmp[k-3*n-3]+tmp[k+3*n+3]+tmp[k+3*n-3]+tmp[k-3*n+3];
   v-=mean*.042
  }
  buf[k]=Math.max(0,Math.min(255,Math.round(v+128)));
  if(x>=44&&x<124&&y>=44&&y<124){
   im.full[(y-44)*80+x-44]=buf[k];
   if(x>=52&&x<116&&y>=52&&y<116)im[(y-52)*64+x-52]=buf[k]
  }
 }
 im.rim=(x,y)=>buf[(y+44)*n+x+44];return im
}
// Fuse the signed evidence for each bit in the centre and the two
// complementary observation bands. Trust only verified codewords.
// A fallback for severe blur. Fit the leakage of neighbours to the
// observed symbols on this tile, using a second physical observation.
// 0 denotes an unknown neighbour. No code bytes or user data are cached.
function feedbackDecode(main,band,rim){
 const count=4096, stride=94, base=4*stride+4, cells=stride*200;
 const loc=new Uint16Array(count),aux=new Uint16Array(count);
 let concord=0,opposing=0;
 for(let i=0;i<4096;i++){
   let k=i>>3;loc[i]=base+((k>>4)*2+((i>>2)&1))*stride+(k&15)*4+(i&3);
   let pos=((k*GOLD_STRIDE)&511)*8+(i&7);
   if(i<2048){
    let f=i>>9,m=i&511,x=f<2?8+(m&63):(f===2?0:72)+(m&7),y=f<2?(f?72:0)+(m>>6):8+(m>>3);
    aux[pos]=base+(y+70)*stride+x;
    concord+=main[pos]*band[pos]>0
   }else{
    aux[pos]=base+(154+rimDepth[i-2048])*stride+4*(k&15)+(i&3);
    let s=main[pos]*rim[pos];opposing+=s>0?1:s<0?-1:0
   }
 }
 if(concord<1260||opposing<310)return;
 const soft=new Float32Array(count),est=new Float32Array(cells+stride*12),other=band.slice();
 for(let i=0;i<count;i++){other[i]+=rim[i];soft[i]=main[i]+other[i]}
 const offsets=[1,stride,stride+1,stride-1,2,stride*2,stride+2,stride-2,2*stride+1,2*stride-1,2*stride+2,2*stride-2];
 const d=offsets.length*2+2,row=new Float32Array(d*count);
 for(let round=0;round<3;round++){
  const S=Array.from({length:d},()=>new Float64Array(d+1));
  for(let i=0;i<count;i++)est[loc[i]]=est[aux[i]]=Math.max(-1,Math.min(1,soft[i]/(round?36:62)));
  for(let i=0,k=0;i<count;i++,k+=d){
    let a=loc[i],b=aux[i];
    row[k]=main[i]/76;row[k+1]=other[i]/76;
    for(let j=0;j<offsets.length;j++){
      const e=offsets[j];row[k+2+2*j]=est[a-e]+est[a+e];row[k+3+2*j]=est[b-e]+est[b+e]
    }
    const label=soft[i]<0?-1:1;
    for(let j=0;j<d;j++){
      const u=row[k+j],r=S[j];r[d]+=u*label;
      for(let v=j;v<d;v++)r[v]+=u*row[k+v]
    }
  }
  for(let j=0;j<d;j++){
    S[j][j]+=35;for(let v=0;v<j;v++)S[j][v]=S[v][j]
  }
  for(let j=0;j<d;j++){
    let p=S[j][j];for(let v=j;v<=d;v++)S[j][v]/=p;
    for(let y=0;y<d;y++)if(y!==j){
      let f=S[y][j];for(let v=j;v<=d;v++)S[y][v]-=f*S[j][v]
    }
  }
  const z=new B(512),quality=new B(512).fill(255);
  for(let i=0,k=0;i<count;i++,k+=d){
    let q=0;for(let j=0;j<d;j++)q+=S[j][d]*row[k+j];soft[i]=76*q;
    if(q<0)z[i>>3]|=1<<(i&7);
    quality[i>>3]=Math.min(quality[i>>3],Math.abs(soft[i])*1.9)
  }
  const result=unpackTile(z,quality);
  if(result){result.edge=result.band=true;return result}
 }
}
function combinedGrid(im,edges=false){
 let centre=new Float32Array(4096);
 for(let rot=0;rot<8;rot++){
  function map(x,y,s){
   if(rot&4)x=s-1-x;
   for(let k=rot&3;k;k--){let b=x;x=s-1-y;y=b}
   return y*s+x
  }
  for(let i=0;i<4096;i++){
   let b=i>>3,x=(b&15)*4+(i&3),y=(b>>4)*2+((i>>2)&1);centre[i]=im[map(x,y,64)]-128
  }
  let main=edges?centre.slice():null;
  for(let b=0;b<256;b++){
   let pos=((b*GOLD_STRIDE)&511)*8;
   for(let d=0;d<8;d++){
    let n=8*b+d,f=n>>9,m=n&511,x=f<2?8+(m&63):(f===2?0:72)+(m&7),y=f<2?(f?72:0)+(m>>6):8+(m>>3);
    centre[pos+d]+=(im.full[map(x,y,80)]-128)*1.12
   }
  }
  let misses=0;
  for(let j=0;j<4;j++){let v=whitening[j*4]^((MAGIC>>>(24-j*8))&255);for(let b=0;b<8;b++)if((centre[j*32+b]<0)!==!!(v&(1<<b)))misses++}
  if(misses>9)continue;
  for(let trial=0;trial<(edges?8:4);trial++){
   let signed=centre.slice(),z=new B(512),score=new B(512).fill(255);
   for(const side of trial<4?[trial]:[trial&1,2+((trial>>1)&1)])for(let i=0;i<256;i++){
    let idx=((256+i)*GOLD_STRIDE&511)*8;
    for(let j=0;j<8;j++){
     let depth=rimDepth[i*8+j],r=(side&1)?80+depth:-1-depth,t=8+4*(i&15)+(j&3),x=side<2?t:r,y=side<2?r:t;
     if(rot&4)x=79-x;
     for(let k=rot&3;k;k--){let tmp=x;x=79-y;y=tmp}
     signed[idx+j]+=(im.rim(x,y)-128)*(trial<4?.92:.80)
    }
   }
   for(let k=0;k<4096;k++){
    let b=k>>3;if(signed[k]<0)z[b]|=1<<(k&7);
    score[b]=Math.min(score[b],Math.abs(signed[k])*1.4)
   }
   let alt=unpackTile(z,score);
   if(!alt&&edges&&trial<4&&misses<=7){
    const band=new Float32Array(4096),rim=new Float32Array(4096);
    for(let i=0;i<4096;i++){band[i]=(centre[i]-main[i])/1.12;rim[i]=(signed[i]-centre[i])/.92}
    alt=feedbackDecode(main,band,rim)
   }
   if(alt){alt.edge=alt.band=true;return alt}
  }
 }
}
// Symmetric 11×11 linear minimum mean square error filters fitted on
// independent random calibration patterns after two JPEG passes. Applied
// only to the observed image. No blur or camera setting is needed.
const extendedKernels=[[1,11.19819,-3.49337,-0.84406,0.55363,1.41157,-1.05071,-0.05824,-0.80406,0.33633,0.09752,-0.00854,0.29566,-0.02271,-0.18383,0.15602,-0.00618,-0.08545,-0.02351,0.08351,-0.07492,0.02761],[1,12.15832,-2.90547,-2.28283,0.32926,1.84239,-0.5528,-0.09577,-0.70522,-0.30523,0.61352,0.01722,0.16329,0.32249,-0.36578,0.1408,0.00943,-0.05184,-0.09585,0.08735,-0.02627,-0.00773],[1,8.92833,-0.19384,-2.454,-1.6593,0.2349,1.51052,1.40706,0.55543,-0.64331,-0.55615,-0.60633,-0.62344,0.11857,0.44102,-0.06639,0.16958,0.14897,0.11535,-0.16445,-0.11016,0.11101]];
const inverseKernels=[
 [4.346,1,-.28323,.04533,.06123,.0066,-.01204,-.00913,-.00653,.0052,-.00191],
 [7.518,1,-.3288,.03682,.06513,.03553,-.0395,-.00448,-.02121,.01638,-.006],
 [10.412,1,-.2316,-.12118,.00255,.11011,-.05252,.00671,-.03044,.00473,.00572]
];
// Linear MMSE estimates for a square module convolved with a Gaussian
// point spread function. Symmetry gives ten distinct coefficients on 7x7.
function mmse(raw,coef){
 const radius=coef.length===22?5:3,pad=44+radius,n=168+2*radius,s=new Float32Array(n*n),im=new B(4096),a=new B(n*n);im.full=new B(6400);
 for(let y=-44;y<124;y++)for(let x=-44;x<124;x++){
  if((x<0||x>=80)&&(y<0||y>=80))continue;
  s[(y+pad)*n+x+pad]=raw.rim(x,y)-128
 }
 const offsets=[];
 for(let y=-radius;y<=radius;y++)for(let x=-radius;x<=radius;x++){
  let i=Math.max(Math.abs(x),Math.abs(y)),j=Math.min(Math.abs(x),Math.abs(y));
  offsets.push(y*n+x,coef[1+i*(i+1)/2+j])
 }
 for(let y=-44;y<124;y++)for(let x=-44;x<124;x++){
  if((x<0||x>=80)&&(y<0||y>=80))continue;
  let k=(y+pad)*n+x+pad,v=0;
  for(let j=0;j<offsets.length;j+=2)v+=s[k+offsets[j]]*offsets[j+1];
  a[k]=Math.max(0,Math.min(255,Math.round(v*coef[0]+128)));
  if(x>=0&&x<80&&y>=0&&y<80){
   im.full[y*80+x]=a[k];if(x>=8&&x<72&&y>=8&&y<72)im[(y-8)*64+x-8]=a[k]
  }
 }
 im.rim=(x,y)=>a[(y+pad)*n+x+pad];return im
}function perspectiveMarkers(a,W,H){
 const seen=new Uint8Array(a.length),stack=new Int32Array(40000),out=[];
 const L=(x,y)=>{
  if(!(x>=0&&y>=0&&x<W-1&&y<H-1))return NaN;
  const ix=x|0,iy=y|0,u=x-ix,v=y-iy,p=iy*W+ix;
  return (a[p]*(1-u)+a[p+1]*u)*(1-v)+(a[p+W]*(1-u)+a[p+W+1]*u)*v
 };
 let tests=0;
 for(let s=0;s<a.length;s++){
  if(seen[s]||a[s]>79)continue;
  let top=1,n=0,sx=0,sy=0,sum=0,x0=W,x1=0,y0=H,y1=0;stack[0]=s;seen[s]=1;
  while(top){
   const i=stack[--top],x=i%W,y=(i-x)/W;n++;
   const wt=Math.min(1,(117-a[i])/36);sum+=wt;sx+=wt*x;sy+=wt*y;
   x0=Math.min(x,x0);x1=Math.max(x,x1);y0=Math.min(y,y0);y1=Math.max(y,y1);
   for(let j=0;j<4;j++){
    const p=i+(j===0?1:j===1?-1:j===2?W:-W);
    if(p>=0&&p<a.length&&!seen[p]&&a[p]<112&&top<39999){seen[p]=1;stack[top++]=p}
   }
  }
  const w=x1-x0+1,h=y1-y0+1;
  if(n<15||n>250000||n<w*h*.21||w/h<.28||w/h>3.5)continue;
  const rad=Math.sqrt(n),x=sx/sum,y=sy/sum;
  if(L(x,y)>92)continue;
  if(++tests>22000)break;
  let matches=0,delta=0;
  for(let k=0;k<16;k++){
   const theta=k*Math.PI/8,dx=Math.cos(theta),dy=Math.sin(theta);
   const at=t=>L(x+dx*t,y+dy*t);
   let d=rad*.19;
   const step=Math.max(.4,rad*.08);
   while(d<1.38*rad&&at(d)<110)d+=step;
   if(d<1.38*rad){
    const v0=at(d-step),v1=at(d);d-=step*(v1-110)/(v1-v0||1);
    let hi=Math.max(at(d*1.35),at(d*1.58),at(d*1.79));
    let lo=Math.min(at(d*2.2),at(d*2.5),at(d*2.8));
    let outer=Math.max(at(d*3.25),at(d*3.62),at(d*3.96));
    if(hi>133&&hi-lo>46&&outer-lo>22){matches++;delta+=hi-lo}
   }
   if(k-matches>=5)break
  }
  if(matches>=11&&delta/matches>63)out.push({x,y,r:rad,i:out.length});
  if(out.length>=256)break
 }
 let clean=[];
 for(let q of out.sort((a,b)=>a.r-b.r))if(!clean.some(p=>Math.hypot(p.x-q.x,p.y-q.y)<q.r*.5))clean.push({...q,i:clean.length});
 return clean
}
// Gather matched black-island centroids and fit one homography to all of them.
function perspectiveBoard(a,W,H,points=perspectiveMarkers(a,W,H),initial=boardGrid(points)){
 if(!initial||initial.n>16)return null;
 const n=initial.n,board=initial.tiles,side=n*80+48;
 let project=projection([board[0][0],board[n-1][1],board[n*n-1][2],board[n*n-n][3]]);
 const refs=[];
 for(let y=0;y<=n;y++)for(let x=0;x<=n;x++)refs.push({u:x*80,v:y*80,r:2});
 for(let u of [-24,side-24])for(let v of [-24,side-24])refs.push({u,v,r:6});
 const scale=Math.max(W,H),ox=W/2,oy=H/2;
 function fit(lines){
  const A=Array.from({length:8},()=>new Float64Array(9));
  for(let {u,v,x,y,nx,ny,w} of lines){
   u=u/(n*80);v=v/(n*80);
   const dot=((x-ox)*nx+(y-oy)*ny)/scale;
   let t=[u*nx,v*nx,nx,u*ny,v*ny,ny,-u*dot,-v*dot,dot];
   for(let i=0;i<8;i++)for(let j=0;j<9;j++)A[i][j]+=w*t[i]*t[j]
  }
  for(let i=0;i<8;i++){
   let l=A[i][i];if(!(l>1e-8))return null;
   for(let j=i;j<9;j++)A[i][j]/=l;
   for(let k=0;k<8;k++)if(k!==i){
    const t=A[k][i];for(let j=i;j<9;j++)A[k][j]-=t*A[i][j]
   }
  }
  const b=A.map(a=>a[8]);return (u,v)=>{
   const f=scale/(1+b[6]*u+b[7]*v);
   return {x:ox+f*(b[0]*u+b[1]*v+b[2]),y:oy+f*(b[3]*u+b[4]*v+b[5])}
  }
 }
 const at=(u,v)=>project(u/(80*n),v/(80*n)),pairs=[];
 for(let {u,v,r} of refs){
  const target=at(u,v);let best=1e5,q;
  for(let p of points){
   const d=Math.hypot(p.x-target.x,p.y-target.y);
   if(d<best&&d<Math.max(1.7,.45*p.r)){best=d;q=p}
  }
  if(!q)continue;
  const w=1;
  pairs.push({u,v,x:q.x,y:q.y,nx:1,ny:0,w},{u,v,x:q.x,y:q.y,nx:0,ny:1,w})
 }
 if(pairs.length<12)return null;
 project=fit(pairs)||project;
 const tiles=[];
 for(let y=0;y<n;y++)for(let x=0;x<n;x++)tiles.push([at(x*80,y*80),at((x+1)*80,y*80),at((x+1)*80,(y+1)*80),at(x*80,(y+1)*80)]);
 return {tiles,n,score:initial.score,matched:pairs.length/2}
}
const shearCoeffs=[-0.018,-0.005,0.022,-0.133,-0.048,-0.095,0,0.02,-0.022,-0.143,0.242,0.195,0.135,-0.075,0.005,-0.042,0.375,-1.14,-0.862,0.327,-0.045,-0.12,0.455,-1.913,5.855,-1.913,0.455,-0.12,-0.045,0.327,-0.862,-1.14,0.375,-0.042,0.005,-0.075,0.135,0.195,0.242,-0.143,-0.022,0.02,0,-0.095,-0.048,-0.133,0.022,-0.005,-0.018];
function shearK(g,weights=shearCoeffs,r=3){let n=168,s=new Float32Array(n*n),buf=new B(n*n),im=new B(4096);im.full=new B(6400);for(let y=-44;y<124;y++)for(let x=-44;x<124;x++)if((x>=0&&x<80)||(y>=0&&y<80))s[(y+44)*n+x+44]=g.rim(x,y)-128;
for(let y=-44;y<124;y++)for(let x=-44;x<124;x++){
  if((x<0||x>=80)&&(y<0||y>=80))continue;
  let i=(y+44)*n+x+44,v=0,k=0;for(let dy=-r;dy<=r;dy++)for(let dx=-r;dx<=r;dx++)v+=weights[k++]*(s[i+dy*n+dx]||0);
  buf[i]=Math.max(0,Math.min(255,Math.round(v+128)));
  if(x>=0&&x<80&&y>=0&&y<80){im.full[y*80+x]=buf[i];if(x>=8&&x<72&&y>=8&&y<72)im[(y-8)*64+x-8]=buf[i]}
}
im.rim=(x,y)=>buf[(y+44)*n+x+44];return im
}
// Apply the directional equalizer in the observed grid axes. The signs
// of their dot product determine which diagonal the sensor has softened.
function equalizeSkew(raw,quad){
 const [p,q,,s]=quad,ux=q.x-p.x,uy=q.y-p.y,vx=s.x-p.x,vy=s.y-p.y,lu=Math.hypot(ux,uy),lv=Math.hypot(vx,vy),dot=ux*vx+uy*vy;
 if(Math.abs(dot)<.23*lu*lv)return null;
 let weights=[];
 for(let y=-3;y<=3;y++)for(let x=-3;x<=3;x++){
  let a=lu>lv?y:x,b=lu>lv?x:y;if(dot<0)b=-b;
  weights.push(shearCoeffs[(b+3)*7+a+3])
 }
 let grid=shearK(raw,weights);
 return combinedGrid(grid)||readGrid(grid,0)
}
