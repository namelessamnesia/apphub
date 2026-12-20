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
var base_pitch:=1.
var energy:=0.
var contour:=0.

func react(kind:String,life,enabled:bool):
	if not enabled or talking: return
	life.affection=1.
	# Keep exercise praise and countdown cues exclusive to training.
	if ResourceLoader.exists("res://voice/home/hug0.wav"):
		line(kind,life,true)
		return
	speak("idle",life,true,1 if kind=="hug" else -1)
	kiss_after=false
	greeted=true
	base_pitch*=.978 if kind=="hug" else 1.014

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

func speak(group:String,life,enabled:bool,preferred:int=-1):
	if not enabled or not life or not is_inside_tree(): return
	if talking and group in ["go","idle","hello"]: return
	if talking: silence()
	softness=0.
	var bank:String={"go":"train_start","set":"train_set","next":"train_next","done":"train_done","idle":"train_pause"}.get(group,"")
	if bank!="" and ResourceLoader.exists("res://voice/home/"+bank+"0.wav"):
		alternator[group]=int(alternator.get(group,0))+1
		if alternator[group]%3!=0:
			if group=="go": greeted=true
			line(bank,life,true)
			return
	life.feel(group)
	var size:int=SIZES[group]
	var pick:=randi_range(0,size-1)
	if pick==last.get(group,-1): pick=(pick+1)%size
	if not life.seen and (group=="set" and pick==5 or group=="done" and pick==1):
		pick=2 if last.get(group,-1)!=2 else 0
	if preferred>=0: pick=preferred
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
	energy=0.
	contour=randf_range(-.26,.26)
	base_pitch=randf_range(.986,1.016)*(1.024 if reward or group=="go" else .995)
	pitch_scale=base_pitch
	volume_db=-3.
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
	elif idle and not life.touch.active and life.seen and not talking and life.beat<0.:
		waiting+=dt
		if not greeted and waiting>.34:
			greeted=true
			speak("hello",life,true)
		elif waiting>idle_limit:
			speak("idle",life,true)
	elif not idle or not life.seen: waiting=0.
	if talking:
		elapsed=maxf(elapsed,get_playback_position()+(AudioServer.get_time_since_last_mix()-latency)*pitch_scale)
		life.speech=articulate(track,elapsed,life.speech,dt)
		# Follow recorded vowels and soften phrase endings. Lip timing stays on the stream clock.
		var t:=clampf(elapsed/maxf(track.size()/150.,.1),0.,1.)
		energy=lerpf(energy,life.speech.x,1.-exp(-dt*11.))
		var inflection:=.021*sin(PI*t)+.012*sin(TAU*t+contour)-.028*smoothstep(.68,.98,t)
		pitch_scale=lerpf(pitch_scale,base_pitch-.017*evening-.014*nearness+inflection+.026*(energy-.3),1.-exp(-dt*12.))
		attenuation_filter_cutoff_hz=lerpf(14500.,5100.,off_axis)
		volume_db=-3.35-softness*3.-4.2*nearness-3.*off_axis-evening+1.5*energy-.65*smoothstep(.8,1.,t)
	else:
		life.speech=life.speech.lerp(Vector3.ZERO,1.-exp(-dt*30.))

const Dialogue=preload("res://BlancheDialogue.gd")
var dialogue:=Dialogue.new()
var alternator:={}
var softness:=0.
var nearness:=0.
var evening:=0.
var off_axis:=0.
var cache:={}
var lru:=[]

func line(group:String,life,enabled:bool,resume:=false)->String:
	# The last draw is persisted with the deck. Replaying it must not consume another card.
	var i:=int(dialogue.last.get(group,-1)) if resume else -1
	if i<0 or i>=Dialogue.LINES[group].size(): i=dialogue.draw(group)
	var text:String=Dialogue.LINES[group][i]
	life.feel(group)
	if group=="hem_flirt":
		life.face_cues.begin("portrait_"+str([85,81,12,16][i]),life)
	elif group=="knee_flirt":
		life.face_cues.begin("portrait_"+str([81,85,12,41,76][i]),life)
	return play_recording(group,group+str(i),text,life,enabled)

func play_recording(group:String,key:String,text:String,life,enabled:bool)->String:
	var path:="res://voice/home/"+key+".wav"
	if not enabled or not ResourceLoader.exists(path): return text
	if talking: silence()
	if not cache.has(path):
		var audio:AudioStreamWAV=load(path)
		cache[path]=[audio,envelope(audio)]
		if lru.size()>=8: cache.erase(lru.pop_front())
	lru.erase(path)
	lru.append(path)
	var clip:AudioStreamWAV=cache[path][0]
	track=cache[path][1]
	life.duration=maxf(life.duration,clip.get_length()+.55)
	stream=clip
	target=life
	life.speaking=true
	life.beat=-1.
	life.cooldown=5.
	current=key
	talking=true
	reward=group in ["train_done","train_set"]
	kiss_after=false
	softness=1. if group in ["cheek","night","rest","comfort","quiet","linger","hard"] else 0.
	if group.begins_with("us_"): softness=.83 if group in ["us_pause","us_night","us_quiet"] else .5
	if life.style in ["fear","sad"]: softness=.94
	base_pitch=randf_range(.985,1.014)-softness*.046+(.028 if group in ["pat","laugh","train_done"] else 0.)
	if life.style=="fun": base_pitch+=.028
	if life.style=="think": base_pitch-=.019
	contour=randf_range(-.36,.36)
	pitch_scale=base_pitch
	volume_db=-3.-softness*3.
	energy=0.
	elapsed=0.
	waiting=0.
	idle_limit=randf_range(27.,44.)
	play()
	return text

static func articulate(data:PackedByteArray,at:float,prior:Vector3,dt:float)->Vector3:
	# Anticipate the shape of the next vowel without opening the jaw across
	# a pause or a short lip closure. The bank is sampled every 20 ms.
	var now:=shape(data,at)
	var soon:=shape(data,at+.036)
	var goal:=Vector3(now.x,lerpf(now.y,soon.y,.48),lerpf(now.z,soon.z,.32))
	var jaw_speed:=71. if goal.x<.055 else 54. if goal.x>prior.x else 38.
	var value:=prior.lerp(goal,1.-exp(-dt*32.))
	value.x=lerpf(prior.x,goal.x,1.-exp(-dt*jaw_speed))
	return value

static func envelope(clip:AudioStreamWAV)->PackedByteArray:
	# Sample the actual PCM in 20 ms windows. This bank uses mono 16-bit WAV.
	var data:=clip.data
	var step:=maxi(2,int(clip.mix_rate/50)*2)
	var out:=PackedByteArray()
	for start in range(0,data.size()-1,step):
		var peak:=0
		var diff:=0
		var energy:=0.
		var samples:=0
		var magnitude:=0
		# Adjacent PCM pairs avoid mistaking aliased sibilants for low vowels.
		for j in range(start,mini(start+step,data.size()-3),16):
			var sample:=data.decode_s16(j)
			energy+=float(sample)*sample
			samples+=1
			magnitude+=absi(sample)
			diff+=absi(data.decode_s16(j+2)-sample)
			peak=maxi(peak,absi(sample))
		var rms:=sqrt(energy/maxi(1,samples))
		var level:=clampf((peak*.45+rms*1.35)/19500.,0.,1.)*smoothstep(80.,450.,rms)
		var bright:=smoothstep(.11,.72,diff/maxf(1.,magnitude))
		var voiced:=sqrt(level)
		out.append(roundi(226.*voiced*(1.-.62*bright)))
		out.append(roundi(142.*voiced*(1.-bright)))
		out.append(roundi(161.*voiced*bright))
	return out
