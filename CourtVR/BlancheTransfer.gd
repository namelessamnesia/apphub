extends RefCounted

# Intermediate supports. The same sequence is traversed backwards to rise.
const APPROACH=-10
const ROOM=-1
const CHAIR=-2
const LUNGE=-3
const KNEEL=-4
const BRACE=-5
const RECLINE=-6
const SIDE=-7
const TURN_CHAIR=-8
const TURN_MAT=-9
const STAGE=Vector3(0,0,-1.15)
const EDGE=Vector3(0,0,-.403)
var current:=ROOM
var next:=ROOM
var elapsed:=0.
var duration:=0.
var source:={}
var target:={}
var start_frame:=Transform3D.IDENTITY
var finish_frame:=Transform3D.IDENTITY
var turn:=0.
var steps:=0
var support:=0.
var seat:=0.

static func parent(id:int)->int:
	if id==APPROACH: return 0
	if id>=200: return APPROACH
	if id>=180: return preload("res://BlancheRelax.gd").PARENT[id-180]
	if id in [132,133]: return 104
	if id==134: return 21
	if id>=170: return [10,24,16,24,10,21,16,27,17,24][id-170]
	if id in [164,166]: return 10
	if id==165: return 16
	if id==167: return 24
	if id==168: return 21
	if id==169: return 27
	if id==157: return LUNGE
	if id>=140: return 0
	if id>=120: return 100
	match id:
		ROOM,TURN_CHAIR,TURN_MAT: return 0
		95,100,106,107: return KNEEL
		96,104,105: return SIDE
		97,108,109: return 21
		98,99: return 16
		101,102,103: return 100
		CHAIR: return TURN_CHAIR
		LUNGE: return TURN_MAT
		10: return CHAIR
		11,12,13: return 10
		KNEEL,84: return LUNGE
		19,89,BRACE: return KNEEL
		17: return BRACE
		16: return 17
		14,15,18,85,86,RECLINE: return 16
		21: return RECLINE
		20,22,23,87: return 21
		SIDE: return 21
		24,25,26,27: return SIDE
		28,29,88: return 27
	return 0

static func route(a:int,b:int)->int:
	if a==b: return a
	if a in range(110,120) and b in range(110,120): return b
	# From the side, push up directly onto the forearm instead of rolling
	# all the way onto the back before sitting up.
	if a==SIDE and b not in [20,21,22,23,24,25,26,27,28,29,87,88,96,104,105,132,133,167,169,171,173,177,179,188,189,195,198,199]: return RECLINE
	if a==RECLINE and b in [24,25,26,27,28,29,88]: return SIDE
	if a in range(10,14) and b in range(10,14): return b
	if a in range(30,50) and b in range(30,50): return b
	if a>0 and b>0 and parent(a)==parent(b) and (a<90 and b<90 or a>=90 and b>=90) and parent(a)!=0: return b
	if a in range(1,10) and b in range(1,10): return b
	var child:=b
	while child!=0:
		if parent(child)==a: return child
		child=parent(child)
	return parent(a)

static func chair(id:int)->bool:
	return id in range(10,14) or id in [CHAIR,164,166,170,174]

static func vertical(id:int)->bool:
	return (id in range(140,164) and id!=157) or id in range(110,120) or id in range(90,95) or id in [ROOM,TURN_CHAIR,TURN_MAT,APPROACH] or id in range(0,10) or id in range(30,84)

static func low(id:int)->bool:
	return (id>=170 and not chair(id)) or id in range(120,140) or id in [157,165,167,168,169] or id in range(95,110) or id in [RECLINE,SIDE] or id in range(20,30) or id in [87,88,89]

static func frame(id:int,yaw:float,origin:Transform3D)->Transform3D:
	if id==ROOM: return origin
	if id>=180: pass
	elif chair(id) or id==TURN_CHAIR: yaw=.46
	elif id==TURN_MAT: yaw=1.2
	elif id in [96,104,105,132,133]: yaw=.08
	elif id==99: yaw=.14
	elif not vertical(id): yaw=1.2
	var basis:=Basis(Vector3.UP,yaw)
	return Transform3D(basis,STAGE+(basis*EDGE if chair(id) else Vector3.ZERO))

func moving()->bool:
	return next!=current

func prepare(r,id:int,dest:Transform3D,passing:bool):
	next=id
	elapsed=0.
	start_frame=r.transform
	finish_frame=dest
	turn=angle_difference(start_frame.basis.get_euler().y,dest.basis.get_euler().y)
	var distance:=start_frame.origin.distance_to(dest.origin)
	var upright:=vertical(current) and vertical(next)
	steps=maxi(ceili(absf(turn)/.71),ceili(distance/.32)) if upright else 0
	if steps>0: steps=maxi(2,steps+1)
	duration=.63+absf(turn)*.17
	if steps>0: duration=maxf(duration,steps*.35)
	if current in [6,75,78,81,87] or next in [6,75,78,81,87]: duration=maxf(duration,1.22)
	if current==ROOM or next==ROOM: duration=maxf(duration,1.72)
	elif current==CHAIR or next==CHAIR: duration=1.04 if TURN_CHAIR in [current,next] else .58
	elif current<0 or next<0: duration=maxf(duration,.8)
	if current in [17,SIDE,27,87] or next in [17,SIDE,27,87]: duration=maxf(duration,1.38)
	elif low(current) or low(next): duration=maxf(duration,.98)
	elif current in range(30,50) and next in range(30,50): duration=maxf(.52,duration-.08)
	elif current in [8,78,82] or next in [8,78,82]: duration=maxf(1.08,duration)
	if current>=110 or next>=110: duration=maxf(duration,1.25)
	if current>=200 or next>=200: duration=maxf(duration,1.65+distance*.61)
	if 27 in [current,next] and 26 in [current,next]: duration=1.68
	if passing and steps==0: duration*=.8
	source=snapshot(r)
	# A rotating pelvis or a big change in height needs time to decelerate.
	support=1. if next in [8,82] or current in [8,82] else -1.

func snapshot(r)->Dictionary:
	var sk:Skeleton3D=r.skeleton
	var rotations:Array[Quaternion]=[]
	for i in sk.get_bone_count(): rotations.append(sk.get_bone_pose_rotation(i))
	var data:={"rot":rotations,"hips":r.point("Hips")}
	for side in ["L","R"]:
		for key in ["Foot","Hand","Shin","Forearm","Thigh","UpperArm"]:
			data[side+key]=r.point(side+key)
		data[side+"shoe"]=sk.get_bone_global_pose(r.bones[side+"Foot"]).basis.get_rotation_quaternion()
	return data

func look_ahead()->Vector2:
	if not moving(): return Vector2.ZERO
	var t:=progress()
	var lead:=smoothstep(.0,.23,t)*(1.-smoothstep(.54,.92,t))
	var down:float=.17 if not vertical(next) else .045
	return Vector2(clampf(turn*.31,-.28,.28),-down)*lead

func progress()->float:
	return clampf(elapsed/maxf(.001,duration),0.,1.)

func advance(r,dt:float):
	elapsed=minf(duration,elapsed+dt)
	var t:=progress()
	var u:=smoothstep(0.,1.,t)
	r.transform=start_frame.interpolate_with(finish_frame,u)
	seat=lerpf(float(chair(current)),float(chair(next)),u)
	if current==CHAIR and next==TURN_CHAIR: seat=1.-smoothstep(.56,1.,t)
	elif current==TURN_CHAIR and next==CHAIR: seat=smoothstep(0.,.42,t)

func arrive():
	current=next
	source.clear()
	target.clear()
	duration=0.
	elapsed=0.

# Routes through the chair edge, a half kneel, the supporting palm, and
# finally forearm support. Coordinates are relative to the display area.
func waypoint(r,id:int):
	var hips:=Vector3.ZERO
	var pitch:=0.
	var roll:=0.
	var twist:=0.
	match id:
		CHAIR:
			hips=Vector3(.009,.547,.097)
			pitch=.56
		LUNGE:
			hips=Vector3(.051,.528,.007)
			pitch=.39
		KNEEL:
			hips=Vector3(-.034,.395,-.092)
			pitch=.39
		BRACE:
			hips=Vector3(-.051,.243,-.064)
			roll=.41
			pitch=.33
			twist=-.32
		RECLINE:
			hips=Vector3(.01,.137,.058)
			pitch=-.91
			roll=.12
		SIDE:
			hips=Vector3(0,.162,.14)
	var q:=Quaternion.IDENTITY
	var upper:=Quaternion.from_euler(Vector3(pitch,twist,roll))
	var head:=Quaternion.from_euler(Vector3(.52*pitch,twist,.42*roll))
	if id==SIDE:
		q=Quaternion(Vector3.RIGHT,-PI/2)*Quaternion(Vector3.UP,-PI/2)
		upper=q
		head=q
	r.setup_body(hips,q,q.slerp(upper,.68),upper,head)
	for side in ["L","R"]:
		var s:=1. if side=="L" else -1.
		var foot:=Vector3(.13*s,.098,.43)
		var knee:=Vector3(.14*s,.3,1)
		var hand:=Vector3(.19*s,.626,.274)
		var pole:=Vector3(s,-1,-.33)
		var rot:=Quaternion.IDENTITY
		match id:
			LUNGE:
				foot=Vector3(.14,.101,.327) if s>0 else Vector3(-.148,.187,-.373)
				if s<0:
					rot=Quaternion(Vector3.RIGHT,1.24)
					knee=Vector3(-.12,-1,.67)
				hand=Vector3(.12+.091*s,.607,.356)
			KNEEL,BRACE:
				foot=Vector3(.15*s,.174,-.295)
				knee=Vector3(.22*s,-.65,1)
				rot=Quaternion(Vector3.RIGHT,1.38)
				hand=Vector3(s*.26,.424,.36)
				if id==BRACE:
					foot.x+=.245
					knee=Vector3(.03*s,-.23,1)
					if s<0: hand=Vector3(-.465,.078,.06)
			RECLINE:
				foot=Vector3(.121*s,.103,.469)
				hand=Vector3(.219*s,.079,-.167)
				pole=Vector3(s*.22,-1,-1)
			SIDE:
				foot=Vector3(-.104,.162+.087*s,.669)
				hand=Vector3(-.247,.163+.083*s,-.335)
				knee=Vector3(-1,.13*s,.136)
				rot=q
				pole=Vector3(1,.08*s,.22)
		r.ankle_ik(side,foot,rot,knee,false)
		r.wrist_ik(side,hand,pole,Quaternion(Vector3.RIGHT,-1.31))
		clear_floor(r,side+"Thigh",side+"Shin",.044)
		clear_floor(r,side+"Shin",side+"Foot",.085)
		clear_floor(r,side+"Foot",side+"Toe",.021)

func blend(r):
	var t:=progress()
	if t>=1.: return
	var u:=smoothstep(0.,1.,t)
	var sk:Skeleton3D=r.skeleton
	if target.is_empty(): target=snapshot(r)
	var hips:Vector3=source.hips.lerp(target.hips,u)
	var wave:=sin(PI*u)
	var stance:=vertical(current) and vertical(next)
	var walk:=t*steps
	if steps>0:
		hips.x-=.038*sin(PI*walk)
		hips.y-=(.063 if ROOM in [current,next] else .018)*wave+.014*pow(sin(PI*walk),2)
	elif stance:
		hips.x+=support*.024*wave
		hips.y-=.017*wave
	if current==CHAIR and next==TURN_CHAIR or current==TURN_CHAIR and next==CHAIR:
		var sit:=t if next==CHAIR else 1.-t
		hips.y=lerpf(target.hips.y if next==TURN_CHAIR else source.hips.y,.547,smoothstep(.09,.96,sit))
		hips.z+=.045*wave
	if current==LUNGE or next==LUNGE:
		hips.x+=(.055 if TURN_MAT in [current,next] else -.045)*wave
	if low(current) and low(next): hips.y+=.024*wave
	sk.set_bone_pose_position(r.bones.Hips,hips)
	for i in sk.get_bone_count():
		var weight:=u
		if i==r.bones.Head or i==r.bones.Neck: weight=smoothstep(.0,.91,t)
		elif i==r.bones.Chest: weight=smoothstep(.0,.96,t)
		var a:Quaternion=source.rot[i]
		sk.set_bone_pose_rotation(i,a.slerp(target.rot[i],weight).normalized())
	sk.force_update_all_bone_transforms()
	for side in ["L","R"]:
		var s:=1. if side=="L" else -1.
		var ankle:String=side+"Foot"
		var shoe:String=side+"shoe"
		var goal:Vector3=source[ankle].lerp(target[ankle],u)
		var foot_q:Quaternion=source[shoe].slerp(target[shoe],u)
		var offset:=0.
		if steps>0:
			# Each foot stays where it landed while the other swings past.
			var first:=0 if s>0 else 1
			var n:=clampi(floori((walk-first)*.5),0,(steps-1-first)/2)
			var step:=first+n*2
			var a:=0. if step<2 else smoothstep(0.,steps,step-.5)
			var b:=1. if step>=steps-2 else smoothstep(0.,steps,step+1.5)
			var f:=smoothstep(step,step+1.,walk)
			var w:=lerpf(a,b,f)
			var plant:=start_frame.interpolate_with(finish_frame,w)
			var relative:Transform3D=r.transform.affine_inverse()*plant
			goal=relative*(source[ankle].lerp(target[ankle],w))
			foot_q=relative.basis.get_rotation_quaternion()*source[shoe].slerp(target[shoe],w)
			offset=.069*sin(PI*f)
		elif chair(current)!=chair(next):
			var world:Vector3=(start_frame*source[ankle]).lerp(finish_frame*target[ankle],u)
			goal=r.transform.affine_inverse()*world
		elif stance:
			offset=wave*minf(.06,source[ankle].distance_to(target[ankle])*.27)
		goal.y+=offset
		if LUNGE in [current,next]:
			# Lift the trailing foot before folding the knee under the body.
			if s>0 and KNEEL in [current,next] or s<0 and TURN_MAT in [current,next]: goal.y+=.087*wave
		var pole:Vector3=source[side+"Shin"].lerp(target[side+"Shin"],u)-r.point(side+"Thigh")
		if stance: pole=pole.lerp(Vector3(.16*s,0,1),wave*.72)
		if stance or chair(current) or chair(next) or current==LUNGE or next==LUNGE:
			var tip:Vector3=foot_q*(r.rest_point(side+"Toe")-r.rest_point(ankle))
			goal.y=maxf(goal.y,.025-tip.y)
			r.ankle_ik(side,goal,foot_q,pole,false)
		else:
			# If the feet switch ends of the mat, local quaternion interpolation
			# can take a knee through the floor. Sweep both links above the mat.
			if source[ankle].distance_to(target[ankle])>.62 or (current>=200 and next>=200):
				sweep(r,side+"Thigh",side+"Shin",u)
				sweep(r,side+"Shin",ankle,u)
				r.world_rotation(ankle,foot_q)
			# Rolling across a mat keeps the knee bend continuous even when the
			# target and the leg pole become collinear.
			clear_floor(r,side+"Thigh",side+"Shin",.035)
			var toe_drop:float=r.point(ankle).y-r.point(side+"Toe").y
			clear_floor(r,side+"Shin",ankle,maxf(.069,.024+toe_drop))
		var wrist:String=side+"Hand"
		if low(current) and low(next) and minf(source[wrist].y,target[wrist].y)<.18:
			sweep(r,side+"UpperArm",side+"Forearm",u)
			sweep(r,side+"Forearm",wrist,u)
		var hand:Vector3=r.point(wrist)
		if current in [BRACE,RECLINE] or next in [BRACE,RECLINE]:
			var v:=smoothstep(.0,.76,t) if next in [BRACE,RECLINE] else smoothstep(.24,1.,t)
			hand=source[wrist].lerp(target[wrist],v)
			hand.y=maxf(.048,hand.y)
		elif steps>0:
			var arm:int=r.bones[side+"UpperArm"]
			var swing:=Quaternion(Vector3.RIGHT,-.17*s*sin(PI*walk))
			sk.set_bone_pose_rotation(arm,swing*sk.get_bone_pose_rotation(arm))
			sk.force_update_all_bone_transforms()
			hand=r.point(wrist)
		if hand.distance_squared_to(r.point(wrist))>.000001:
			var elbow:Vector3=r.point(side+"Forearm")-r.point(side+"UpperArm")
			r.wrist_ik(side,hand,elbow,sk.get_bone_global_pose(r.bones[wrist]).basis.get_rotation_quaternion())
		if not stance:
			clear_floor(r,side+"UpperArm",side+"Forearm",.024)
			clear_floor(r,side+"Forearm",wrist,.027)
		clear_floor(r,side+"Thigh",side+"Shin",.017)
		clear_floor(r,ankle,side+"Toe",.016)

# Rotate only the offending link. Preserve twist and link length instead of
# choosing a new IK plane when a limb grazes the floor.
static func clear_floor(r,parent_bone:String,child:String,height:float):
	var p:Vector3=r.point(child)
	if p.y>=height: return
	var origin:Vector3=r.point(parent_bone)
	var v:=p-origin
	var horizontal:=Vector3(v.x,0.,v.z)
	if horizontal.length_squared()<.000001: horizontal=Vector3.BACK
	var y:=clampf(height-origin.y,-v.length(),v.length())
	var axis:=horizontal.normalized()*sqrt(maxf(0.,v.length_squared()-y*y))+Vector3.UP*y
	var basis:Basis=r.skeleton.get_bone_global_pose(r.bones[parent_bone]).basis
	r.world_rotation(parent_bone,Quaternion(v.normalized(),axis.normalized())*basis.get_rotation_quaternion())

# Interpolate azimuth independently of elevation so the horizontal
# projection never changes sign when a nearly vertical limb is lifted.
func sweep(r,parent:String,child:String,t:float):
	var a:Vector3=(source[child]-source[parent]).normalized()
	var b:Vector3=(target[child]-target[parent]).normalized()
	var yaw:=lerp_angle(atan2(a.x,a.z),atan2(b.x,b.z),t)
	var pitch:=lerpf(asin(clampf(a.y,-1.,1.)),asin(clampf(b.y,-1.,1.)),t)
	var goal:=Vector3(sin(yaw)*cos(pitch),sin(pitch),cos(yaw)*cos(pitch))
	var direction:Vector3=(r.point(child)-r.point(parent)).normalized()
	var frame:Basis=r.skeleton.get_bone_global_pose(r.bones[parent]).basis
	r.world_rotation(parent,(Quaternion(direction,goal)*frame.get_rotation_quaternion()).normalized())
