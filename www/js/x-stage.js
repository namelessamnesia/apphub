// Scene and ray targets are independent of pointer input. Coordinates use Y up.
window.MichelScene=function(T,m){
 const root=new T.Group(),targets=[],visuals={},keys={},materials=new Map()
 const mat=color=>{
   if(!materials.has(color))materials.set(color,new T.MeshStandardMaterial({color,roughness:.54,metalness:.17}))
   return materials.get(color)
 }
 function add(geometry,color,x,y,z,parent=root){
   let ob=new T.Mesh(geometry,typeof color==='string'?mat(color):color)
   ob.position.set(x,y,z);parent.add(ob);return ob
 }
 function box(w,h,d,color,x,y,z,parent,r=.034){
   return add(new T.RoundedBoxGeometry(w,h,d,1,r),color,x,y,z,parent)
 }
 const W=m.width,H=m.height
 root.position.set(-W/2,0,-H/2)
 box(W+.35,.78,H+1.32,'#14151a',W/2,-.48,H/2-.47,root,.15)
 box(W+.18,.17,H+1.16,m.color,W/2,-.09,H/2-.5)
 for(let x of [-.17,W+.17])box(.19,.93,H+1.3,m.id==='mini'?'#121316':m.color,x,-.38,H/2-.47)
 const c=document.createElement('canvas'),scale=96
 c.width=W*scale;c.height=(H+1)*scale
 const ctx=c.getContext('2d');ctx.scale(scale,scale);ctx.translate(0,1)
 ctx.fillStyle=m.color;ctx.fillRect(0,-1,W,H+1)
 function text(s,x,z,size,w,color=m.ink,align='center'){
   ctx.textAlign=align;ctx.font='bold '+size+'px sans-serif';ctx.fillStyle=color;ctx.fillText(s,x,z,w)
 }
 text(m.title,.25,-.33,.48,W*.6,m.ink,'left')
 ctx.fillStyle=m.accent;ctx.fillRect(W-4,-.7,3.8,.12)
 text('MICHEL   /   X',W-.2,-.21,.25,4,m.ink,'right')
 for(let {label,x,z,w,h} of m.groups){
   ctx.strokeStyle=m.ink+'66';ctx.lineWidth=.017;ctx.strokeRect(x+.04,z+.04,w-.08,h-.08)
   text(label,x+.15,z+.32,.21,w-.28,m.ink,'left')
 }
 function target(obj,id){obj.userData.control=id;targets.push(obj);return obj}
 for(let part of m.parts){
   let {id,kind,x,z,w,h,name}=part
   const group=new T.Group();root.add(group);group.position.set(x,0,z)
   const radius=Math.min(.34,h*.255,w*.32)
   if(kind==='pad'){
     text(name,x,z+h*.46,.14,w*.9)
     const pad=target(box(w*.84,.18,h*.61,'#787c84',0,.1,0,group,.06),id)
     visuals[id]=v=>{pad.material=mat(v?'#b4ff47':id.startsWith('stop')?'#da5e4d':id.startsWith('scene')?'#74a4b7':'#909597');pad.position.y=v?.065:.11}
     continue
   }
   text(name,x,z+h*.45,.19,w*.87)
   if(kind==='knob'){
     const knob=target(add(new T.CylinderGeometry(radius*.88,radius,.36,24),'#171920',0,.2,0,group),id)
     add(new T.CylinderGeometry(radius*.8,radius*.8,.026,24),'#36383e',0,.39,0,group)
     box(.045,.022,radius*.69,'#ffffff',0,.221,-radius*.51,knob)
     for(let n=0;n<=10;n++){
       let angle=(n-5)*.46
       ctx.fillStyle=n===5?m.accent:m.ink;ctx.fillRect(x+Math.sin(angle)*radius*1.25-.014,z-Math.cos(angle)*radius*1.25,.032,.038)
     }
     visuals[id]=v=>knob.rotation.y=(.5-v)*4.6
   }else{
     const hor=kind==='horizontal',run=(hor?w:h)*.66
     box(hor?run:.13,.04,hor?.13:run,'#0e0e11',0,.034,0,group)
     const cap=target(box(hor?.3:w*.57,.22,hor?.64:.32,'#26262a',0,.16,0,group),id)
     box(hor?.044:w*.5,.024,hor?.54:.045,kind==='touch'?'#ff3535':'#fffaf4',0,.115,0,cap)
     for(let n=0;n<11&&!hor;n++){ctx.fillStyle=m.ink;ctx.fillRect(x-w*.29,z+run*(n/10-.5),n%5?.07:.16,.018)}
     visuals[id]=v=>{if(hor)cap.position.x=(v-.5)*run;else cap.position.z=(.5-v)*run}
   }
 }
 const tex=new T.CanvasTexture(c);tex.colorSpace=T.SRGBColorSpace;tex.anisotropy=4
 const face=add(new T.PlaneGeometry(W,H+1),new T.MeshBasicMaterial({map:tex}),W/2,.006,H/2-.5)
 face.rotation.x=-Math.PI/2
 if(m.keys){
   const notes=Array.from({length:m.keys},(_,i)=>i+m.base)
   const black=n=>[1,3,6,8,10].includes(n%12)
   const dx=(W-.4)/notes.filter(n=>!black(n)).length
   let k=0
   for(let n of notes){
     let b=black(n),x=.2+dx*(k+(b?0:.5))
     if(!b)k++
     let key=target(box(dx*(b?.57:.965),b?.32:.21,b?2.29:3.75,b?'#121317':'#eeeae2',x,b?.37:.13,b?7.09:7.83),n)
     keys[n]=v=>{key.position.y=(b?.37:.13)-(v?.065:0);key.material=mat(v?'#b4ff47':b?'#121317':'#eeeae2')}
   }
 }
 return {root,targets,visuals,keys,dispose(){
   root.traverse(o=>o.geometry?.dispose());materials.forEach(v=>v.dispose());tex.dispose();face.material.dispose()
 }}
}
window.MichelStage=function(host,m,callbacks){
 const T=window.THREE,renderer=new T.WebGLRenderer({antialias:true,alpha:true})
 const cv=renderer.domElement;host.append(cv);renderer.setPixelRatio(Math.min(devicePixelRatio,2))
 const scene=new T.Scene(),camera=new T.PerspectiveCamera(33,1,.1,160),model=MichelScene(T,m)
 scene.add(model.root,new T.HemisphereLight(0xffffff,0xb7c4e0,1.88))
 let sun=new T.DirectionalLight(0xfff8e5,2.3);sun.position.set(-6,11,4);scene.add(sun)
 let yaw=0,pitch=.46,zoom=1,cx=0,cz=0,frame=0
 const halo=new T.Mesh(new T.TorusGeometry(.43,.025,6,28),new T.MeshBasicMaterial({color:'#acff41'}))
 halo.rotation.x=Math.PI/2;halo.visible=false;model.root.add(halo)
 function highlight(part){
   if(!part)return
   halo.visible=true
   halo.position.set(part.x,.49,part.z)
   halo.scale.set(Math.min(part.w*.92,1.25),Math.min(part.h*.86,1.3),1)
   paint()
 }
 function paint(){
   if(frame)return
   frame=requestAnimationFrame(()=>{
     frame=0
     let dist=Math.max((m.width+1)/camera.aspect,m.height+2.2)*1.88/zoom
     camera.position.set(cx+dist*Math.sin(pitch)*Math.sin(yaw),dist*Math.cos(pitch),cz+dist*Math.sin(pitch)*Math.cos(yaw))
     camera.lookAt(cx,0,cz);renderer.render(scene,camera)
   })
 }
 const ro=new ResizeObserver(()=>{
   let w=host.clientWidth,h=host.clientHeight
   if(w&&h){renderer.setSize(w,h);camera.aspect=w/h;camera.updateProjectionMatrix();paint()}
 })
 ro.observe(host)
 let ray=new T.Raycaster(),drags=new Map()
 cv.onpointerdown=e=>{
   cv.setPointerCapture(e.pointerId)
   const b=cv.getBoundingClientRect()
   ray.setFromCamera({x:2*(e.clientX-b.left)/b.width-1,y:1-2*(e.clientY-b.top)/b.height},camera)
   let id=ray.intersectObjects(model.targets,false)[0]?.object.userData.control
   const hit=ray.ray.intersectPlane(new T.Plane(new T.Vector3(0,1,0),0),new T.Vector3())
   if(hit&&id===undefined){
     const x=hit.x+m.width/2,z=hit.z+m.height/2
     const part=m.parts.find(c=>Math.abs(c.x-x)<.43*c.w&&Math.abs(c.z-z)<.46*c.h)
     if(part)id=part.id
   }
   let d={x:e.clientX,y:e.clientY,id,yaw,pitch}
   drags.set(e.pointerId,d)
   if(typeof id==='number'){model.keys[id](true);callbacks.note(id,true)}
   else if(id){
     d.start=callbacks.choose(id);d.part=m.parts.find(c=>c.id===id)
     if(d.part.kind==='touch'&&hit){
       d.start=Math.min(1,Math.max(0,.5-(hit.z+m.height/2-d.part.z)/(.66*d.part.h)))
       callbacks.change(id,d.start)
     }
   }
   paint()
 }
 cv.onpointermove=e=>{
   const d=drags.get(e.pointerId);if(!d)return
   let dx=e.clientX-d.x,dy=e.clientY-d.y
   if(d.id===undefined){yaw=d.yaw-dx*.009;pitch=Math.max(.02,Math.min(1.41,d.pitch+dy*.008))}
   else if(d.part&&d.part.kind!=='pad')callbacks.change(d.id,d.start+(d.part.kind==='horizontal'?dx:-dy)/125)
   paint()
 }
 cv.onlostpointercapture=cv.onpointercancel=cv.onpointerup=e=>{
   const d=drags.get(e.pointerId);if(!d)return
   if(typeof d.id==='number'){model.keys[d.id](false);callbacks.note(d.id,false)}
   else if(d.part?.kind==='pad')callbacks.release(d.id)
   drags.delete(e.pointerId);paint()
 }
 return {
   highlight,update(params){for(let [id,f] of Object.entries(model.visuals))f(params[id]);paint()},
   focus(c){zoom=c?Math.min(4,m.width/5):1;cx=c?c.x-m.width/2:0;cz=c?c.z-m.height/2:0;yaw=0;pitch=c ? .24 : .46;paint()},
   dispose(){ro.disconnect();cancelAnimationFrame(frame);halo.material.dispose();model.dispose();renderer.dispose();renderer.forceContextLoss();cv.remove()}
 }
}
