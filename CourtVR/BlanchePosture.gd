extends RefCounted
# Independent settling times let the pelvis lead the shoulders and hands.
# x = lateral support, y = forward lean, z = left hand, w = right hand.
const POSES=[
	Vector4(.72,.18,.08,.14),
	Vector4(-.9,.06,.46,.04),
	Vector4(.48,.93,.91,.34),
	Vector4(-.34,-.83,.11,.82),
	Vector4(.05,.43,.63,.68)
]
var approach:=preload("res://BlancheApproach.gd").new()
var idle:=preload("res://BlancheIdle.gd").new()
var wave:=preload("res://BlancheWave.gd").new()
var mode:=-1
var index:=0
var remaining:=0.
var target:=Vector4.ZERO
var base:=Vector4.ZERO
var torso:=Vector4.ZERO
var hands:=Vector4.ZERO
var beat:=0.
var energy:=1.
var still:=0.
var gesture_kind:="open"
var gesture_delay:=0.
var gesture_age:=3.
var gesture_side:=1.
var gesture_size:=0.

func advance(life,dt:float):
	var d:=clampf(dt,0.,.08)
	if mode!=life.home_pose:
		idle.reset()
		mode=life.home_pose
		index=0
		remaining=2.4
		target=POSES[0]
		base=Vector4.ZERO
		torso=base
		hands=base
		gesture_age=3.
		beat=0.
		still=0.
	var night:bool=life.asleep or mode==4
	var busy:bool=approach.weight>.001 or approach.phase>0. or life.occupied or life.touch.active or life.reach_out>.05 or life.startle>.15
	var quiet:bool=life.mood<-.22 or life.tired
	var talking:bool=life.speaking or life.duration>0.
	idle.tick(life,d,busy,talking or beat>.04)
	energy=lerpf(energy,.25 if night else (.64 if quiet else 1.),1.-exp(-d*2.))
	still=lerpf(still,1. if busy else 0.,1.-exp(-d*5.))
	remaining-=d if not busy else 0.
	if remaining<=0.:
		var next:=randi_range(0,POSES.size()-2)
		if next>=index: next+=1
		if quiet and index!=3: next=3
		elif talking and not quiet and index!=2: next=2
		index=next
		target=POSES[index]
		remaining=randf_range(12.,21.) if night else randf_range(4.,8.)/energy
	var rate:=energy*(1.5 if talking else 1.)
	base=base.lerp(target,1.-exp(-d*3.1*rate))
	torso=torso.lerp(base,1.-exp(-d*4.7*rate))
	hands=hands.lerp(torso,1.-exp(-d*5.2*rate))
	gesture_delay-=d
	gesture_age+=d
	if talking and not night and not busy and gesture_delay<=0.:
		gesture_delay=randf_range(2.3,4.8)
		gesture_age=0.
		gesture_side=1. if randf()<.75 else -1.
		if life.style in ["sad","fear"] or quiet: gesture_kind="heart"
		elif life.style=="think": gesture_kind="chin"
		elif life.style=="fun": gesture_kind="wide"
		else: gesture_kind="open"
		gesture_size=(.55 if life.style in ["sad","fear"] else 1.)*energy
	var pulse:=smoothstep(0.,.68,gesture_age)*(1.-smoothstep(.89,1.94,gesture_age))
	beat=lerpf(beat,0. if busy or night else pulse*gesture_size*(.85+.15*life.accent),1.-exp(-d*10.))

func pose(rig,life,dt:float):
	advance(life,dt)
	var amp:=energy*(1.-.76*still)
	var support:=base.x*amp+.21*idle.facing
	if idle.kind==idle.HIP: support=lerpf(support,.78*idle.side,idle.amount)
	var lean:=torso.y*amp
	var turn:=torso.x*amp
	var inhale:float=-cos(life.breath_phase*TAU)
	var q:=Quaternion.IDENTITY
	var sitting:=mode in [1,2]
	var table:=1. if mode==2 else 0.
	if life.travel and life.travel.direct and sitting:
		var u:=smoothstep(0.,life.travel.duration,life.travel.elapsed)
		table=u if life.travel.end==2 else 1.-u
	var lying:=mode>=3
	var hips:Vector3=rig.rest_point("Hips")
	var pitch:=.012*inhale+.065*lean
	var roll:=-.045*turn
	if sitting:
		hips=Vector3(.015*support,.535,-.013*absf(support))
		pitch+=lerpf(-.075,.14,table)+.09*lean
	elif lying:
		pitch*=.45
		roll*=.42
	else:
		# Pelvis settles over the supporting leg before the ribcage follows.
		hips+=approach.shift()+Vector3(.042*support,-.005-.004*absf(support),.007*lean)
		roll+=.024*support
	if life.tired and not lying: pitch+=.046
	var yaw:=turn*(.049 if lying else .104)+gesture_side*beat*.044
	if not lying and not life.occupied:
		pitch+=.115*life.face_cues.pose.z
		yaw+=life.face_cues.pose.x*.29
	yaw+=idle.facing*(.23 if sitting else .32)
	if idle.kind>=idle.NECK:
		roll+=.094*idle.side*idle.amount
		yaw-=.14*idle.side*idle.amount
	if idle.kind==idle.HAIR: roll+=.047*idle.side*idle.amount
	var spine:=Quaternion.from_euler(Vector3(pitch*.52,yaw*.38,roll*.42))
	var chest:=Quaternion.from_euler(Vector3(pitch,yaw,roll))
	var neck:=Quaternion.from_euler(Vector3(pitch*.38,yaw*.42,-roll*.55))
	var pelvis:=Quaternion(Vector3.BACK,-.035*support) if not sitting and not lying else q
	rig.setup_body(hips,pelvis,spine,chest,neck)
	var shrug:float=maxf(life.face_cues.lids.w,life.face_cues.pose.z)
	if shrug>.001 and not life.occupied:
		for key in ["LCollar","RCollar"]:
			rig.world_rotation(key,Quaternion(Vector3.BACK,shrug*(.33 if key=="LCollar" else -.33)))
	for side in ["L","R"]:
		var s:=1. if side=="L" else -1.
		var lift:float=(hands.z if side=="L" else hands.w)*amp
		var accent:=beat if gesture_side==s else 0.
		var wrist:Vector3
		var angle:float
		var pole:=Vector3(.56*s,-1,-.36)
		if sitting:
			var foot:=Vector3(.125*s,.105,.445+.036*s)
			if mode==1 and idle.kind in [idle.TEMPLE,idle.HAIR_UP] and s==idle.side:
				foot=foot.lerp(Vector3(-s*.24,.245,.58),idle.amount)
				foot.y+=.144*sin(PI*idle.amount)
			rig.ankle_ik(side,foot,q,Vector3(.12*s+.16*support,1,1),false)
			wrist=Vector3(.149*s,.649,.214).lerp(Vector3(.165*s,.772,.34),table)
			wrist+=Vector3(-s*.077*lift+.024*turn,.115*lift+.014*inhale,.043*lean+.04*lift)
			angle=-1.26-lift*.55
		elif lying:
			var ankle:Vector3=rig.rest_point(side+"Foot")+Vector3(0,.094+.045*s+.052*lift,.063+.028*lift)
			if mode==3 and idle.kind in [idle.TEMPLE,idle.CHIN]:
				ankle+=Vector3(0,.295+.028*s,.15)*idle.amount
			rig.ankle_ik(side,ankle,q,Vector3(.14*s+.08*support,0,1),false)
			wrist=Vector3(.084*s,1.21+.075*s+.115*lift,.232+.025*lift+.007*inhale)
			angle=-1.92-.55*lift
			pole=Vector3(.31*s,-.82,.24)
			accent*=.38
		else:
			rig.ankle_ik(side,rig.rest_point(side+"Foot")+approach.foot(s),q,Vector3(.14*s,0,1))
			wrist=Vector3(.251*s+.03*support,.942+.202*lift,.05+.213*lift)
			wrist.x-=s*.142*lift
			wrist.z+=.05*sin(PI*lift)
			angle=-1.46*lift-.13
		# Route the wrist in front of the body before folding the elbow.
		if accent>.001 and not lying and gesture_kind in ["heart","chin"]:
			var chin:=gesture_kind=="chin"
			var goal:Vector3=rig.point("Head" if chin else "Chest")
			goal+=Vector3(.079*s,-.087 if chin else .049,.147 if chin else .18)
			var amount:=minf(1.,accent*(1.76 if not chin else 1.09))
			wrist=wrist.lerp(goal,amount)
			wrist.z+=.076*sin(PI*amount)
			angle=lerpf(angle,-2.04,amount)
		else:
			var spread:=.118 if gesture_kind=="wide" and not lying else .045
			wrist+=Vector3(spread*s*accent,.118*accent,.088*accent)
		var rot:=Quaternion.from_euler(Vector3(angle-.58*accent,-s*(.23*lift+.31*accent),s*.14*lift))
		var recorded:bool=mode==0 and idle.kind==idle.WAVE and s==idle.side and idle.amount>0. and wave.enabled and wave.chains.size()==2
		if idle.kind==idle.POINT and s==idle.side and idle.amount>0.:
			var origin:Vector3=rig.point(side+"UpperArm")
			var direction:Vector3=(idle.point_target-origin).normalized()
			var dest:=origin+direction*.430+Vector3(0,-.012,0)
			var axis:=Vector3(-.10*s,-1.,.055).normalized()
			var aim:=Quaternion(axis,(idle.point_target-dest).normalized())
			var offset:=aim*Vector3(.030*s,-.077,.035)
			aim=Quaternion(axis,(idle.point_target-dest-offset).normalized())
			wrist=wrist.lerp(dest,idle.amount)
			pole=pole.lerp(Vector3(.25*s,-1.,0),idle.amount)
			rot=rot.slerp(aim,idle.amount)
		elif idle.amount>0. and s==idle.side and not recorded:
			var weight:=idle.amount
			wrist=wrist.lerp(idle.goal(rig),weight)
			var arc:=sin(PI*weight)
			wrist+=Vector3(.104*s,.015,.155)*arc
			pole=pole.lerp(Vector3(.86*s,-.64,.12),weight)
			var bend:=-1.12 if idle.kind==idle.HIP else -2.82 if idle.kind==idle.WAVE else -2.36
			rot=rot.slerp(Quaternion.from_euler(Vector3(bend,-.4*s,.25*s)),weight)
		if idle.amount>0. and s!=idle.side and idle.kind in [idle.NECK,idle.HAIR_UP]:
			var paired:Vector3=rig.point("Head")+Vector3(.08*s,.175,-.035) if idle.kind==idle.HAIR_UP else hips+Vector3(.185*s,.058,.083)
			wrist=wrist.lerp(paired,idle.amount)
			wrist.z+=.17*sin(PI*idle.amount)
			rot=rot.slerp(Quaternion(Vector3.RIGHT,-2.9 if idle.kind==idle.HAIR_UP else -1.1),idle.amount)
		if life.stretch>0.:
			wrist=wrist.lerp(hips+Vector3(.29*s,1.01,.16),life.stretch)
			wrist.x+=s*.23*sin(PI*life.stretch)
			rot=rot.slerp(Quaternion(Vector3.RIGHT,-2.95),life.stretch)
		rig.wrist_ik(side,wrist,pole,rot)
		if recorded: wave.blend(rig.skeleton,side,idle.age,idle.amount)
	if mode==0: approach.pose(rig)
