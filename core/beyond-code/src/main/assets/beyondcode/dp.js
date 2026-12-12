// Canonical protocol-buffer wire streams only; no field numbers or defaults assumed.
function compactWire(a){
 requireOk(a.length<=2097152);
 const cols=[],map=new Map(),seq=[],v=view(a);
 let effort=0;
 const num=(s)=>{
  let n=0,f=1;
  for(let i=0;i<8;i++){
   requireOk(s.i<a.length);let b=a[s.i++];n+=f*(b&127);
   if(b<128){requireOk((i===0||b!==0)&&n<2**51);return n}f*=128
  }
  throw Error('Wire')
 };
 function parse(start,end,depth){
  let s={i:start},items=[];
  while(s.i<end){
   requireOk(++effort<350000);
   let tag=num(s),type=tag&7,val;
   requireOk(tag>=8&&tag<4294967296);
   if(type===0)val=num(s);
   else if(type===5){val=v.getUint32(s.i,true);s.i+=4}
   else if(type===1){val=a.subarray(s.i,s.i+8);s.i+=8}
   else if(type===2){
    let n=num(s),stop=s.i+n;requireOk(stop<=end);val=a.subarray(s.i,stop);
    if(n>=2&&depth<6)try{val=parse(s.i,stop,depth+1);type=3}catch{}
    s.i=stop
   }else throw Error('Wire');
   requireOk(s.i<=end);items.push({tag,type,val})
  }
  return items
 }
 function emit(items,parent){
  for(let {tag,type,val} of items){
   let key=parent+'.'+tag+'.'+type,col=map.get(key);
   if(!col){col={tag,type,id:cols.length+1,prev:0,b:[],nums:[]};requireOk(col.id<255);map.set(key,col);cols.push(col)}
   seq.push(col.id);
   let out=col.b;
   if(type===3){emit(val,col.id);seq.push(0)}
   else if(type===1){for(let b of val)out.push(b)}
   else if(type===2){
    let position=0;
    for(let i=0;i<val.length;){
     let b=val[i++];
     if(b>=49&&b<=57){
      let n=b-48,m=1;
      while(m<12&&i<val.length&&val[i]>=48&&val[i]<=57){n=n*10+val[i++]-48;m++}
      let d=n-(col.nums[position]||0);col.nums[position++]=n;
      out.push(0,...vint(2+(d<0?-2*d-1:2*d)))
     }else if(!b)out.push(0,1);else out.push(b)
    }out.push(0,0)
   }else{
    let d=val-col.prev;col.prev=val;
    out.push(...vint(d<0?-2*d-1:2*d))
   }
  }
 }
 emit(parse(0,a.length,0),0);
 let parts=[new B([cols.length]),vint(seq.length),new B(seq)];
 for(let col of cols)parts.push(vint(col.tag-(col.tag&7)+col.type),vint(col.b.length),new B(col.b));
 return join(...parts)
}
function expandWire(a,len){
 requireOk(len>0&&len<=2097152&&a.length<=8388608);
 const s={i:1},n=varAt(a,s),seq=a.subarray(s.i,s.i+n),cols=[null],out=new B(len),dv=view(out);
 requireOk(a[0]>0&&n>0&&n<=700000&&seq.length===n);s.i+=n;
 for(let i=0;i<a[0];i++){
  let code=varAt(a,s),type=code&7,size=varAt(a,s);
  requireOk(code>=8&&code<4294967296&&[0,1,2,3,5].includes(type)&&s.i+size<=a.length);
  cols.push({type,tag:vint(type===3?code-1:code),i:s.i,end:s.i+size,prev:0,nums:[]});
  s.i+=size
 }
 requireOk(s.i===a.length);
 let q=0,at=0;
 function number(c){
  let x=0,f=1;
  for(let i=0;i<8;i++){
   requireOk(c.i<c.end);let b=a[c.i++];x+=(b&127)*f;
   if(b<128){requireOk(x<2**52);return x}
   f*=128
  }
  throw Error('Wire')
 }
 const unzig=x=>x%2?-(x+1)/2:x/2;
 function put(buf){requireOk(at+buf.length<=len);out.set(buf,at);at+=buf.length}
 function message(depth){
  requireOk(depth<=6);
  while(q<n){
   const id=seq[q++];if(!id){requireOk(depth>0);return}
   const c=cols[id];requireOk(c);put(c.tag);
   if(c.type===2||c.type===3){
    const from=at;
    if(c.type===3)message(depth+1);
    else{
     let pos=0;
     for(;;){
      requireOk(c.i<c.end);let b=a[c.i++];
      if(!b){
       let code=number(c);if(!code)break;
       if(code!==1){
        let x=(c.nums[pos]||0)+unzig(code-2);requireOk(x>=1&&x<1e12);
        c.nums[pos++]=x;put(enc.encode(String(x)));continue
       }
      }
      requireOk(at<len);out[at++]=b
     }
    }
    const prefix=vint(at-from);requireOk(at+prefix.length<=len);
    out.copyWithin(from+prefix.length,from,at);out.set(prefix,from);at+=prefix.length
   }else if(c.type===1){
    requireOk(c.i+8<=c.end);put(a.subarray(c.i,c.i+8));c.i+=8
   }else{
    c.prev+=unzig(number(c));requireOk(c.prev>=0&&c.prev<2**51);
    if(c.type===5){requireOk(c.prev<=4294967295&&at+4<=len);dv.setUint32(at,c.prev,true);at+=4}
    else put(vint(c.prev))
   }
  }
  requireOk(depth===0)
 }
 message(0);
 requireOk(at===len&&cols.slice(1).every(c=>c.i===c.end));return out
}
