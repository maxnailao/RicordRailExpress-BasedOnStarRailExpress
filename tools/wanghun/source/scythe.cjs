(function(){

  const RAD=Math.PI/180;
  const add=(a,b)=>a.map((v,k)=>v+b[k]),sub=(a,b)=>a.map((v,k)=>v-b[k]),mul=(a,s)=>a.map(v=>v*s),dot=(a,b)=>a.reduce((s,v,k)=>s+v*b[k],0);
  const cross=(a,b)=>[a[1]*b[2]-a[2]*b[1],a[2]*b[0]-a[0]*b[2],a[0]*b[1]-a[1]*b[0]];
  const norm=a=>mul(a,1/(Math.hypot(...a)||1));
  const mix=(a,b,t)=>a.map((v,k)=>v+(b[k]-v)*t),clamp=(v,a=0,b=1)=>Math.max(a,Math.min(b,v)),ease=t=>{t=clamp(t);return t*t*(3-2*t);};
  const identity=()=>[1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1];
  function matrixMultiply(a,b){const c=Array(16).fill(0);for(let col=0;col<4;col++)for(let row=0;row<4;row++)for(let k=0;k<4;k++)c[col*4+row]+=a[k*4+row]*b[col*4+k];return c;}
  function quaternion(e){const[x,y,z]=e.map(v=>v*RAD/2),sx=Math.sin(x),cx=Math.cos(x),sy=Math.sin(y),cy=Math.cos(y),sz=Math.sin(z),cz=Math.cos(z);return[sx*cy*cz+cx*sy*sz,cx*sy*cz-sx*cy*sz,cx*cy*sz+sx*sy*cz,cx*cy*cz-sx*sy*sz];}
  function compose(t,r=[0,0,0],s=1){const[x,y,z,w]=quaternion(r),m=[1-2*(y*y+z*z),2*(x*y+w*z),2*(x*z-w*y),0,2*(x*y-w*z),1-2*(x*x+z*z),2*(y*z+w*x),0,2*(x*z+w*y),2*(y*z-w*x),1-2*(x*x+y*y),0,...t,1];for(let i=0;i<12;i++)if(i%4!==3)m[i]*=s;return m;}
  function transform(p,m){return[0,1,2].map(k=>p[0]*m[k]+p[1]*m[4+k]+p[2]*m[8+k]+m[12+k]);}
  function perspective(fov,aspect,near=.03,far=60){const f=1/Math.tan(fov*RAD/2);return[f/aspect,0,0,0,0,f,0,0,0,0,(far+near)/(near-far),-1,0,0,2*far*near/(near-far),0];}
  function lookAt(eye,target){const z=norm(sub(eye,target)),x=norm(cross([0,1,0],z)),y=cross(z,x);return[x[0],y[0],z[0],0,x[1],y[1],z[1],0,x[2],y[2],z[2],0,-dot(x,eye),-dot(y,eye),-dot(z,eye),1];}
  const palette=[[.07,.075,.09],[.16,.17,.20],[.27,.28,.31],[.24,.015,.035],[.40,.018,.045],[.40,.008,.02],[.66,.018,.025],[.095,.065,.075],[.40,.42,.45],[.23,.25,.28]];
  const materialNames=['black_iron','gunmetal','sharpened_edge','dark_red_leather','crimson_metal','dried_blood','fresh_blood','grip_leather','preview_glove','preview_sleeve'];
  function weapon(){
    const parts=[];
    function mesh(name,vertices,triangles,material){parts.push({name,vertices,triangles,material});}
    function quad(name,points,material){mesh(name,points,[[0,1,2],[0,2,3]],material);}
    function box(name,t,size,material,r=[0,0,0]){const m=compose(t,r),vertices=[[-1,-1,-1],[1,-1,-1],[1,1,-1],[-1,1,-1],[-1,-1,1],[1,-1,1],[1,1,1],[-1,1,1]].map(p=>transform(p.map((v,k)=>v*size[k]/2),m));const triangles=[];for(const f of [[0,3,2,1],[4,5,6,7],[0,4,7,3],[1,2,6,5],[0,1,5,4],[3,7,6,2]])triangles.push([f[0],f[1],f[2]],[f[0],f[2],f[3]]);mesh(name,vertices,triangles,material);parts[parts.length-1].box={t,size,r};}
    function extrude(name,points,depth,material){const vertices=points.map(p=>[p[0],p[1],-depth/2]).concat(points.map(p=>[p[0],p[1],depth/2])),n=points.length,triangles=[];for(let i=1;i<n-1;i++){triangles.push([0,i+1,i],[n,n+i,n+i+1]);}for(let i=0;i<n;i++){const j=(i+1)%n;triangles.push([i,j,n+j],[i,n+j,n+i]);}mesh(name,vertices,triangles,material);}
    box('shaft_lower',[0,-.67,0],[.075,.86,.075],0);
    box('shaft_middle',[0,.12,0],[.075,.74,.075],1);
    box('shaft_upper',[0,.75,0],[.085,.55,.085],0);
    for(const y of [-.62,-.34,.22,.48])box('grip_'+y,[0,y,0],[.09,.18,.09],7);
    for(const y of [-.78,-.55,-.46,-.37,-.28,.13,.22,.31,.50,.63,.85])box('red_binding_'+y,[0,y,0],[.102,.035,.102],3,[0,0,-8]);
    for(const y of [-.85,-.05,.55,.93])box('steel_ferrule_'+y,[0,y,0],[.12,.055,.12],1);
    extrude('pommel_spike',[[-.075,-1.06],[.075,-1.06],[.055,-1.20],[0,-1.31],[-.055,-1.20]],.105,1);
    box('pommel_red_insert',[0,-1.12,.057],[.035,.12,.012],4);
    box('head_collar',[0,1.005,0],[.19,.25,.17],1);
    extrude('head_red_housing',[[-.13,.92],[-.13,1.12],[0,1.23],[.15,1.10],[.13,.92]],.19,3);
    extrude('rear_spike',[[.07,1.14],[.25,1.16],[.37,1.02],[.15,1.045]],.085,0);
    for(const side of [-1,1]){
      const z=.105*side;quad('head_diamond_'+side,[[-.062,1.04,z],[0,1.13,z],[.062,1.04,z],[0,.965,z]],4);
      box('head_pin_'+side,[0,1.04,z+side*.008],[.035,.035,.018],2);
    }
    const outer=[[.035,1.13],[-.18,1.30],[-.49,1.31],[-.80,1.17],[-1.04,.93],[-1.23,.57],[-1.30,.19]];
    const inner=[[.035,.94],[-.18,1.035],[-.46,1.035],[-.73,.91],[-.96,.68],[-1.16,.38],[-1.30,.19]];
    for(let i=0;i<outer.length-1;i++){
      extrude('blade_section_'+i,[outer[i],outer[i+1],inner[i+1],inner[i]],.105,i%2===0?0:1);
      const a=mix(inner[i],outer[i],.16),b=mix(inner[i+1],outer[i+1],.16);
      extrude('beveled_cutting_edge_'+i,[a,b,inner[i+1],inner[i]],.113,2);
      if(i>0){for(const side of [-1,1]){
        const z=.061*side;
        const at=(u,v,dz=0)=>{const p=mix(mix(inner[i],inner[i+1],u),mix(outer[i],outer[i+1],u),v);return[p[0],p[1],z+side*dz];};
        const points=[[.03,.035],[.95,.02],[.86,.19],[.60,.38],[.29,.47],[.11,.23]].map(([u,v])=>at(u,v*(i===3?.65:1)));
        mesh('irregular_blood_smear_'+i+'_'+side,points,[[0,1,2],[0,2,3],[0,3,4],[0,4,5]],5);
        if(i===2||i===4)quad('fresh_blood_streak_'+i+'_'+side,[at(.12,.025,.001),at(.77,.02,.001),at(.63,.13,.001),at(.31,.18,.001)],6);
        for(let k=0;k<4;k++){const u=.13+k*.21,v=.52+((i+k)%3)*.075,d=.022+(k%2)*.015;quad('blood_splatter_'+i+'_'+side+'_'+k,[at(u-d,v),at(u+d,v+.01),at(u+d*.5,v+.065),at(u-d,v+.04)],k===1?6:5);}
      }}
      if(i<4){const a=mix(outer[i],inner[i],.25),b=mix(outer[i+1],inner[i+1],.25);for(const side of [-1,1])quad('red_spine_inlay_'+i+'_'+side,[[a[0],a[1],.057*side],[b[0],b[1],.057*side],[b[0],b[1]-.025,.057*side],[a[0],a[1]-.025,.057*side]],3);}
    }
    for(const [x,y,w,h] of [[-.35,1.115,.024,.045],[-.65,1.04,.03,.025],[-.89,.90,.02,.055]])for(const side of [-1,1])box('blood_fleck_'+parts.length,[x,y,side*.058],[w,h,.006],5);
    return parts;
  }
  // H2 柄尾在左、镰头在右，刀尖沿相机前方伸出，两手各握一段缠带。
  const HOLD=[{t:[.59,-.40,-1.34],r:[-8,-12,-14],s:.72,hands:1},{t:[.04,-.18,-1.22],r:[-68,0,-90],s:.72,hands:2,grips:[.42,-.78]},{t:[.50,-.53,-1.48],r:[-45,-15,-62],s:.68,hands:1}];
  const CHARGE=[{t:[.76,-.39,-1.23],r:[-17,25,-54],s:.72,hands:2},{t:[.10,.03,-1.4],r:[-35,-10,4],s:.72,hands:2},{t:[.38,-.66,-1.6],r:[-40,20,-70],s:.72,hands:2}];
  function interpolate(a,b,t){const leftA=a.hands===2?1:0,leftB=b.hands===2?1:0;return{t:mix(a.t,b.t,t),r:mix(a.r,b.r,t),s:a.s+(b.s-a.s)*t,hands:t>.25?b.hands:a.hands,left:leftA+(leftB-leftA)*t,grips:mix(a.grips??[-.34,.24],b.grips??[-.34,.24],t)};}
  const CHARGE_END=.65,RELEASE_START=.95,HIT_TIME=1.27,END_TIME=2.6;
  function spinningReturn(from,base,u){
    const pose=interpolate(from,base,ease(u));
    pose.spin=360*ease(u);pose.returnFrom=from;pose.returnTo=base;pose.returnBlend=ease(u);
    pose.left=1-Math.sin(Math.PI*clamp(u));
    return pose;
  }
  function motion(h,q,a,time,mode,cancelFrom=null){
    const base=HOLD[h],grips=base.grips??[-.34,.24];
    if(mode==='idle')return base;
    if(mode==='cancelNow')return spinningReturn(cancelFrom??base,base,time/1.05);
    // 整段上举同时转完一周，最终镰柄竖直，镰头位于头顶。
    const ready={t:[.20,.16,-1.40],r:[-15,-65,-4],s:.72,hands:2,grips,spin:360};
    if(time<CHARGE_END){const u=ease(time/CHARGE_END),pose=interpolate(base,ready,u);pose.spin=360*u;pose.left=(base.hands===2?1:0)*(1-Math.sin(Math.PI*u));return pose;}
    if(mode==='charge'||time<RELEASE_START)return ready;
    if(mode==='cancel'||mode==='miss')return spinningReturn(ready,base,(time-RELEASE_START)/1.05);
    // 轻移右上蓄势，再由整把武器共同位移和转动完成右上至左下的劈砍。
    const windUp={...ready,t:add(ready.t,[.10,.075,.035]),r:add(ready.r,[0,0,-7])};
    const hit={t:[-.32,-.46,-1.75],r:[-35,-40,55],s:.72,hands:2,grips,spin:360};
    if(time<1.07){const pose=interpolate(ready,windUp,ease((time-RELEASE_START)/.12));pose.spin=360;return pose;}
    if(time<HIT_TIME){const pose=interpolate(windUp,hit,ease((time-1.07)/.20));pose.spin=360;return pose;}
    if(time<1.35)return hit;
    const follow={t:[-.44,-.63,-1.70],r:[-38,-35,70],s:.72,hands:2,grips,spin:360};
    if(time<1.50){const pose=interpolate(hit,follow,ease((time-1.35)/.15));pose.spin=360;return pose;}
    return spinningReturn(follow,base,(time-1.50)/1.05);
  }
  function matrixRotation(m){
    const scale=Math.hypot(m[0],m[1],m[2]),a=m.map((v,i)=>i<12?v/scale:v),trace=a[0]+a[5]+a[10];let q;
    if(trace>0){const s=Math.sqrt(trace+1)*2;q=[(a[6]-a[9])/s,(a[8]-a[2])/s,(a[1]-a[4])/s,s/4];}
    else if(a[0]>a[5]&&a[0]>a[10]){const s=Math.sqrt(1+a[0]-a[5]-a[10])*2;q=[s/4,(a[4]+a[1])/s,(a[8]+a[2])/s,(a[6]-a[9])/s];}
    else if(a[5]>a[10]){const s=Math.sqrt(1+a[5]-a[0]-a[10])*2;q=[(a[4]+a[1])/s,s/4,(a[9]+a[6])/s,(a[8]-a[2])/s];}
    else {const s=Math.sqrt(1+a[10]-a[0]-a[5])*2;q=[(a[8]+a[2])/s,(a[9]+a[6])/s,s/4,(a[1]-a[4])/s];}return{q,scale};
  }
  function blendMatrices(a,b,t){
    const A=matrixRotation(a),B=matrixRotation(b),sign=dot(A.q,B.q)<0?-1:1,q=norm(mix(A.q,B.q.map(v=>v*sign),t)),[x,y,z,w]=q;
    const m=[1-2*(y*y+z*z),2*(x*y+w*z),2*(x*z-w*y),0,2*(x*y-w*z),1-2*(x*x+z*z),2*(y*z+w*x),0,2*(x*z+w*y),2*(y*z-w*x),1-2*(x*x+y*y),0,...mix(a.slice(12,15),b.slice(12,15),t),1];
    const s=A.scale+(B.scale-A.scale)*t;for(let i=0;i<12;i++)if(i%4!==3)m[i]*=s;return m;
  }
  function gripMatrix(pose){
    const m=pose.returnFrom?blendMatrices(gripMatrix(pose.returnFrom),gripMatrix(pose.returnTo),pose.returnBlend):matrixMultiply(compose(pose.t,pose.r,pose.s),compose([0,.34,0]));
    if(!pose.spin)return m;
    const y=(pose.grips??[-.34,.24])[0];
    return matrixMultiply(matrixMultiply(matrixMultiply(m,compose([0,y,0])),compose([0,0,0],[0,0,pose.spin])),compose([0,-y,0]));
  }
  ;return {motion,gripMatrix,transform};})()