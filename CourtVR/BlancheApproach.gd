extends RefCounted

# A single invitation has a fixed destination. Never follow a retreating viewer.
var space:=0.
var stride:=0.
var phase:=0.
var distance:=0.
var start_z:=0.
var waiting:=false
var hand:=-1
var source:=-1
var dwell:=0.
var weight:=0.
var target:=Vector3.ZERO
var last:=Vector3.INF

func invite():
	waiting=true

func step(viewer:Vector3,dt:float,accepted:bool,contact:bool,visible:bool)->bool:
	var retreat:=1.-smoothstep(.27,.53,viewer.z) if visible and not contact and not accepted else 0.
	space=lerpf(space,retreat,1.-exp(-dt*4.))
	if waiting:
		waiting=false
		start_z=viewer.z+distance
		if accepted and visible and absf(viewer.x)<.32 and viewer.z<=1.05:
			stride=clampf(viewer.z-.51,0.,.255)
	var cancel:=accepted and not contact and (viewer.z<.31 or absf(viewer.x)>.53 or viewer.z+distance>start_z+.17 or not visible)
	var forward:=accepted and not cancel
	if not contact or forward:
		phase=move_toward(phase,1. if forward and stride>.01 else 0.,dt/1.08)
	distance=stride*smoothstep(0.,1.,phase)
	return cancel

func foot(s:float)->Vector3:
	var t:=clampf(2.*phase-(0. if s>0. else 1.),0.,1.)
	return Vector3(0.,minf(.056,stride*.35)*sin(PI*t),stride*smoothstep(0.,1.,t)-distance)

func shift()->Vector3:
	var wave:=sin(TAU*phase)
	return Vector3(-.026*wave,-.026*wave*wave-.012*sin(PI*phase)-.004*space,-.032*space)

func offer(rig,viewer:Vector3,points:Array,closed:Array,allowed:bool,mood:float,dt:float):
	var pick:=-1
	var best:=.54
	if allowed and viewer.z>.38 and viewer.z<1.12 and absf(viewer.x)<.58 and mood>-.25:
		for i in 2:
			var p:Vector3=points[i]
			if closed[i] or not p.is_finite() or viewer.z-p.z<.235: continue
			if p.z<.17 or p.y<.88 or p.y>minf(1.42,viewer.y-.26): continue
			var j:=0 if p.x>=0. else 1
			if weight>.001 and j!=hand: continue
			var shoulder:Vector3=rig.point("LUpperArm" if j==0 else "RUpperArm")
			var d:=shoulder.distance_to(p)
			if d<best:
				best=d
				pick=i
	if pick<0:
		source=-1
		dwell=0.
		last=Vector3.INF
	else:
		var p:Vector3=points[pick]
		var j:=0 if p.x>=0. else 1
		if pick!=source or j!=hand or p.distance_to(last)>dt*.65: dwell=0.
		else: dwell+=dt
		source=pick
		hand=j
		last=p
		var aim:=p+Vector3(.018 if j==0 else -.018,.042,-.046)
		target=aim if weight<.001 else target.lerp(aim,1.-exp(-dt*10.))
	var ready:=dwell>=(.55 if mood<.1 else .32)
	weight=move_toward(weight,1. if ready else 0.,dt*(1.65 if ready else 3.2))

func pose(rig):
	if weight<=0.: return
	var key:="L" if hand==0 else "R"
	var s:=1. if hand==0 else -1.
	var w:=smoothstep(0.,1.,weight)
	var wrist:Vector3=rig.point(key+"Hand").lerp(target,w)
	wrist.z+=.065*sin(PI*w)
	var rot:Quaternion=rig.skeleton.get_bone_global_pose(rig.bones[key+"Hand"]).basis.get_rotation_quaternion()
	rig.wrist_ik(key,wrist,Vector3(.62*s,-1.,-.29),rot.slerp(Quaternion.from_euler(Vector3(-1.52,-.31*s,.24*s)),w))
