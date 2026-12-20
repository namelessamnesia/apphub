extends RefCounted
const Travel=preload("res://BlancheTravel.gd")
const Guest=preload("res://HomeVisitors.gd")
var threat:=Guest.new()
var start:=Transform3D.IDENTITY
var guest_start:=Vector3.ZERO
var guest_end:=Vector3.ZERO
var shelter:=Vector3.ZERO
var warning:=""
var guest_line:=""
var guest_spoke:=false
var previous_route:=PackedVector3Array()
var saved_pose:=-1
var sound_origin:=Vector3.ZERO
var direction:=1.

func begin(h,c,id:int):
	var guest=h.visitors
	var life=h.actor.motion.life
	start=h.actor.transform
	saved_pose=life.home_pose
	life.posture.idle.reset()
	life.startle=1.
	c.voice.silence()
	h.queued=""
	threat.begin(h,c,id)
	guest.dark_delay=threat.dark_delay
	var other:=1 if h.mode==0 else 0
	var studio:bool=h.memory.house!=0
	sound_origin=Travel.view(h.mode,studio)*Travel.anchor(other,studio)+Vector3.UP*1.32
	threat.cue("wind" if id==5 else "metal",sound_origin)
	direction=1. if threat.route[0].x<start.origin.x else -1.
	shelter=start.origin+Vector3(direction*1.18,0,-.62)
	if h.mode in [1,2]: shelter=Vector3(-1.32,0,-.22)
	if h.mode>=3: shelter=Vector3(-1.14,0,1.24)
	guest_spoke=false
	guest_line=""
	if guest.model:
		if is_instance_valid(guest.guest_voice): guest.guest_voice.stop()
		previous_route=guest.route.duplicate()
		guest_start=guest.model.position
		guest_end=guest_start+Vector3(direction*.91,0,-.72)
		if h.mode>=3: guest_end=guest_start+Vector3(.67,0,-1.16)
		guest.route[0]=guest_start
		guest.route[1]=guest_end
	h.say(c,"alarm_hall" if other==0 else "alarm_room")
	warning=h.status

func finish(h,c):
	if threat.id>=0: threat.stop(h)
	c.voice.silence()
	h.queued=""
	h.wait=0.
	h.actor.transform=start
	var life=h.actor.motion.life
	life.home_pose=saved_pose
	life.startle=0.
	life.alarm_pose=-1
	life.attention=Vector3.INF
	var guest=h.visitors
	if guest.model:
		guest.route=previous_route
		guest.model.position=guest_start
		guest.age=0.
		if is_instance_valid(guest.guest_voice): guest.guest_voice.stop()
		life.occupied=true
		if guest.phase=="chat": guest.speak(c,0)
	h.caption.text=""

func tick(h,c,dt:float,viewer:Vector3):
	var guest=h.visitors
	var life=h.actor.motion.life
	var t:=threat.age+dt
	var length:float=[12.,10.,11.][threat.id-5]
	threat.tick(h,c,dt,viewer)
	if threat.id<0:
		finish(h,c)
		return
	var from:=start.origin
	var u:=smoothstep(1.42,2.55,t)-smoothstep(length-2.1,length-.48,t)
	var returning:=t>=length-2.1
	var running:=u>.001 and u<.999
	var heading:=shelter-from
	if returning: heading=-heading
	var turn:=atan2(heading.x,heading.z)
	var facing:=atan2(threat.route[0].x-shelter.x,threat.route[0].z-shelter.z)
	var stand:=smoothstep(.52,1.4,t)*(1.-smoothstep(length-.46,length,t))
	var yaw:=lerp_angle(turn,facing,smoothstep(.78,1.,u))
	var base:=Transform3D(Basis(Vector3.UP,yaw),Vector3(from.x,0,from.z).lerp(shelter,u))
	h.actor.transform=start.interpolate_with(base,stand)
	life.alarm_pose=(43 if running else 7) if stand>.5 else -1
	life.alarm_time=t
	if threat.model: life.attention=h.actor.skeleton.to_local(threat.model.to_global(Vector3.UP*1.4))
	else: life.attention=h.actor.skeleton.to_local(h.to_global(sound_origin))
	h.actor.apply_pose(0,0.,0,dt)
	if guest.model:
		var v:=smoothstep(1.06,2.18,t)-smoothstep(length-1.85,length-.26,t)
		guest.animate(v,1. if v>.001 and v<.999 else 0.,dt,threat.model.position if threat.model else sound_origin)
		if not guest_spoke and t>2. and not c.voice.talking:
			guest_spoke=true
			guest_line=guest.NAMES[guest.id]+" · "+guest.ALARM[threat.id-5]
			guest.speak(c,threat.id+5)
	if t<2. or c.voice.talking: h.caption.text=warning+"\nY  Вернуть свет"
	elif guest_line!="" and t<6.: h.caption.text=guest_line+"\nY  Вернуть свет"
	else: h.caption.text=threat.ALERT[threat.id-5]+"\nY  Вернуть свет"
