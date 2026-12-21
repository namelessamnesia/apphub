extends RefCounted
# Short, interruptible actions between lines. Coordinates are skeleton-local.
enum { NONE, HAIR, COLLAR, HIP, WAVE, NECK, CHIN, KISS, TEMPLE, HAIR_UP }
const POINT=-1
var point_enabled:=false
var point_target:=Vector3.INF
var held:=Vector3.INF
var dwell:=0.
var kind:=NONE
var near_viewer:=false
var previous:=NONE
var side:=1.
var age:=0.
var amount:=0.
var delay:=randf_range(3.8,6.2)
var cooldown:=0.
var facing:=0.
var desired:=0.
var wave_side:=0.
var anchors:=[INF,INF]
var directions:=[0,0]
var expires:=[0.,0.]
var cancelling:=false

func reset():
	kind=NONE
	amount=0.
	facing=0.
	desired=0.
	delay=randf_range(3.8,6.2)
	clear_wave()

func clear_wave():
	wave_side=0.
	held=Vector3.INF
	dwell=0.
	anchors.fill(INF)
	directions.fill(0)

func observe(viewer:Vector3,visible:bool,palms:Array,closed:Array,dt:float):
	var prior_hand:=held
	held=Vector3.INF
	var front:=visible and viewer.z>.36
	near_viewer=front and viewer.z<2.2
	desired=clampf(atan2(viewer.x,viewer.z),-.8,.8) if front else 0.
	wave_side=0.
	if not front or cooldown>0. or kind!=NONE:
		clear_wave()
		return
	# Require a lateral stroke and reversal by the same raised open hand.
	for i in 2:
		var p:Vector3=palms[i]
		expires[i]-=dt
		if not p.is_finite() or closed[i] or p.y<viewer.y-.24 or p.z<.28 or p.distance_to(viewer)>.96:
			anchors[i]=INF
			continue
		if not held.is_finite() and absf(p.x)>.18 and absf(p.x)<.82 and p.y>1.43 and p.y<1.95 and p.z>.65 and p.z<2.2:
			held=p
			if prior_hand.is_finite() and prior_hand.distance_to(p)<.055:
				held=prior_hand
				dwell+=minf(dt,.06)
			else: dwell=0.
		var lateral:=p.x-viewer.x
		if anchors[i]==INF or expires[i]<=0.:
			anchors[i]=lateral
			directions[i]=0
			expires[i]=.85
		var dx:float=lateral-anchors[i]
		if absf(dx)<.125: continue
		var direction:=1 if dx>0. else -1
		if directions[i]==-direction:
			wave_side=1. if p.x>=0. else -1.
			return
		anchors[i]=lateral
		directions[i]=direction

func begin(action:int,s:float):
	kind=action
	side=s
	age=0.
	cancelling=false
	delay=randf_range(7.,14.)
	if kind in [WAVE,POINT]: cooldown=8.
	else: previous=kind

func tick(life,d:float,busy:bool,talking:bool):
	cooldown=maxf(0.,cooldown-d)
	var blocked:bool=(kind>=NECK and (life.tired or life.mood<0.)) or (life.home_pose==3 and (life.tired or life.mood<=.03)) or busy or life.asleep or life.travel!=null or life.home_pose not in [0,1,2,3] or life.study.index>=0 or life.reading or life.stretch>.001 or life.yawn>.001
	facing=lerpf(facing,0. if blocked else desired,1.-exp(-3.4*d))
	if blocked or talking:
		clear_wave()
		delay=maxf(delay,1.4)
		cancelling=true
	elif kind==NONE:
		delay-=d
		if wave_side!=0. and life.mood>-.22 and not life.tired:
			begin(WAVE,wave_side)
		elif point_enabled and life.home_pose==0 and held.is_finite() and dwell>.72 and life.mood>-.22 and not life.tired:
			point_target=held
			begin(POINT,signf(held.x))
		elif delay<=0.:
			var choices:=[HAIR,COLLAR]
			if life.home_pose==3: choices=[TEMPLE,CHIN,HAIR]
			elif life.mood>.03 and not life.tired:
				choices.append_array([NECK,CHIN,TEMPLE,HAIR_UP])
				if near_viewer: choices.append(KISS)
			if life.home_pose==0: choices.append(HIP)
			choices.erase(previous)
			begin(choices.pick_random(),-side)
			if kind>=NECK and not life.tired:
				delay=randf_range(4.,8.)
				life.face_cues.begin("portrait_"+str([81,85,87,80,10][kind-NECK]),life)
	wave_side=0.
	if kind==NONE: return
	if cancelling:
		amount=move_toward(amount,0.,d*2.8)
	else:
		age+=d
		var end:=2.65 if kind==HIP or kind>=NECK else 1.62 if kind in [WAVE,POINT] else 1.48
		amount=smoothstep(0.,.72,age)*(1.-smoothstep(end,end+.8,age))
		if age<end: return
	if amount<=0.: kind=NONE

func goal(rig)->Vector3:
	var u:=smoothstep(.68,1.49,age)
	match kind:
		NECK: return rig.point("Head")+Vector3(side*.125,-.105,.034)
		CHIN: return rig.point("Head")+Vector3(.043*side,-.094,.151)
		KISS: return rig.point("Head")+Vector3(.052*side,-.055,.166+.25*u)
		TEMPLE: return rig.point("Head")+Vector3(.13*side,.047,.082)
		HAIR_UP: return rig.point("Head")+Vector3(.081*side,.185,.005)
		HAIR: return rig.point("Head")+Vector3(side*(.144-.022*u),.012+.043*sin(PI*u),.095-.134*u)
		COLLAR: return rig.point("Chest")+Vector3(side*(.06+.063*u),.067-.032*u,.146)
		HIP: return rig.point("Hips")+Vector3(.178*side,.057,.086)
		WAVE: return rig.point("Head")+Vector3(side*(.32+.071*sin(13.*age)),.026,.205)
	return Vector3.ZERO
