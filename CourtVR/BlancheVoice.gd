extends AudioStreamPlayer3D

const CLIPS=preload("res://BlancheLines.gd").CLIPS
const SIZES={"hello":3,"go":3,"set":6,"next":5,"done":4,"idle":4}
var last:Dictionary={}
var track:=PackedByteArray()
var current:=""
var greeted:=false
var waiting:=0.
var idle_limit:=12.
var elapsed:=0.
var latency:=0.
var reward:=false
var kiss_after:=false
var target
var talking:=false

func _ready():
	unit_size=2.4
	max_db=1.
	volume_db=-3.
	panning_strength=.62
	latency=AudioServer.get_output_latency()
	finished.connect(finish_line)

static func completion(old_sets:int,old_total:int,session)->String:
	if session.total_finished>old_total: return "done" if session.finished else "next"
	if session.sets>old_sets: return "set"
	return ""

func silence():
	stop()
	talking=false
	waiting=0.
	kiss_after=false
	if target:
		target.speaking=false
		target.speech=Vector3.ZERO
	target=null

func finish_line():
	talking=false
	if target:
		target.speaking=false
		if reward or kiss_after: target.affection=1.
		if kiss_after and target.seen:
			target.contact=1.
			target.sequence=0
			target.beat=1.08
			target.handed=1.
			target.cooldown=21.
		elif reward and target.seen and randf()<.45:
			target.sequence=1
			target.beat=.12
			target.handed=-1.
			target.cooldown=18.
	kiss_after=false

func speak(group:String,life,enabled:bool):
	if not enabled or not life or not is_inside_tree(): return
	if talking and group in ["go","idle","hello"]: return
	if talking: silence()
	var size:int=SIZES[group]
	var pick:=randi_range(0,size-1)
	if pick==last.get(group,-1): pick=(pick+1)%size
	if not life.seen and (group=="set" and pick==5 or group=="done" and pick==1):
		pick=2 if last.get(group,-1)!=2 else 0
	last[group]=pick
	current=group+str(pick)
	reward=group in ["set","next","done"]
	kiss_after=current in ["set5","done1","idle1"]
	target=life
	target.speaking=true
	target.beat=-1.
	target.cooldown=maxf(target.cooldown,4.)
	if reward: target.affection=1.
	if group=="go": greeted=true
	stream=CLIPS[current][0]
	track=Marshalls.base64_to_raw(CLIPS[current][1])
	elapsed=0.
	waiting=0.
	idle_limit=randf_range(29.,48.)
	talking=true
	play()

static func shape(bytes:PackedByteArray,seconds:float)->Vector3:
	var frame:=maxf(seconds*50.,0.)
	var i:=int(frame)*3
	if i+5>=bytes.size(): return Vector3.ZERO
	return Vector3(bytes[i],bytes[i+1],bytes[i+2]).lerp(Vector3(bytes[i+3],bytes[i+4],bytes[i+5]),frame-floorf(frame))/255.

func follow(dt:float,rig,event:String,idle:bool,enabled:bool):
	var life=rig.motion.life
	if not enabled or not life:
		silence()
		return
	if target and target!=life: silence()
	global_position=rig.skeleton.to_global(rig.skeleton.get_bone_global_pose(rig.bones.Head)*Vector3(0,.035,.09))
	if event!="":
		speak(event,life,true)
	elif idle and life.seen and not talking and life.beat<0.:
		waiting+=dt
		if not greeted and waiting>.34:
			greeted=true
			speak("hello",life,true)
		elif waiting>idle_limit:
			speak("idle",life,true)
	elif not idle or not life.seen: waiting=0.
	if talking:
		elapsed=maxf(elapsed,get_playback_position()+AudioServer.get_time_since_last_mix()-latency)
		life.speech=shape(track,elapsed)
	else:
		life.speech=life.speech.lerp(Vector3.ZERO,1.-exp(-dt*30.))
