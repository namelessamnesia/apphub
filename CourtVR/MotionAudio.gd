extends Node3D
## Short procedural Foley. All distances and speeds are in metres and m/s.
enum { STEP, BRUSH, LOW, CLOTH }
const RATE := 24000
# Estimated contact widths and damping for the three costumes/meshes.
const WIDTH := [.194, .186, .228]
const DAMP := [.67, .78, 1.]
var sounds := []
var voices := []
var rng := RandomNumberGenerator.new()
var previous := -1
var height := Vector2.ZERO
var raised := [false,false]
var velocity := Vector2.ZERO
var last_gap := 0.
var separated := false
var landing := 0.
var hip_speed := 0.
var chest_speed := 0.
var chest_y := 0.
var lock := [0.,0.,0.,0.]
var events := [0,0,0,0]

func _ready():
	rng.randomize()
	for kind in range(4):
		var variants := []
		for n in range(3): variants.append(sample_sound(kind))
		sounds.append(variants)
		var player := AudioStreamPlayer3D.new()
		player.unit_size=2.1
		player.max_distance=12.
		player.max_db=-6.
		add_child(player)
		voices.append(player)

func sample_sound(kind: int) -> AudioStreamWAV:
	var sound := AudioStreamWAV.new()
	sound.format=AudioStreamWAV.FORMAT_16_BITS
	sound.mix_rate=RATE
	var buf := PackedByteArray()
	var length := int(RATE*rng.randf_range(.16,.22))
	buf.resize(length*2)
	var low := 0.
	var mid := 0.
	var high := 0.
	var pitch := rng.randf_range(.86,1.12)
	for i in range(length):
		var t := float(i)/RATE
		var noise := rng.randf_range(-1.,1.)
		low+=.05*(noise-low)
		mid+=.21*(noise-mid)
		high+=.58*(noise-high)
		var bump := sin(TAU*pitch*(74.*t+.74*(1.-exp(-70.*t))))
		var v := 0.
		match kind:
			STEP: v=(bump*.52+low*1.5)*exp(-29.*t)+(high-mid)*exp(-100.*t)
			BRUSH: v=((mid-low)*1.6+low)*exp(-35.*t)+(high-mid)*.29*exp(-21.*t)
			LOW: v=(low*2.1+bump*.28)*exp(-32.*t)
			CLOTH: v=(high-low)*.63*sin(PI*i/length)*(.7+.3*sin(91.*t))
		v*=smoothstep(0.,.003,t)*(1.-smoothstep(.8,1.,float(i)/length))
		buf.encode_s16(i*2,int(30000.*tanh(v)))
	sound.data=buf
	return sound

func emit_contact(kind: int, point: Vector3, power: float, pitch: float, gain: float):
	if lock[kind]>0. or power<.025: return
	lock[kind]=.25 if kind in [LOW,CLOTH] else .15
	events[kind]+=1
	if voices.is_empty(): return
	var player: AudioStreamPlayer3D=voices[kind]
	player.position=point
	player.stream=sounds[kind][rng.randi_range(0,2)]
	player.pitch_scale=pitch*rng.randf_range(.93,1.07)
	player.volume_db=gain+linear_to_db(clampf(power,.025,1.))
	player.play()

func silence():
	if previous<0: return
	previous=-1
	for player in voices: player.stop()

func follow(rig, demo: int, coach: int, venue: int, dt: float):
	if dt<=0. or dt>.10:
		silence()
		return
	var feet := Vector2.ZERO
	var left: Vector3=rig.point("LThigh").lerp(rig.point("LShin"),.38)
	var right: Vector3=rig.point("RThigh").lerp(rig.point("RShin"),.38)
	var gap := left.distance_to(right)
	var chest: Vector3=rig.point("Chest")
	var hips: Vector3=rig.point("Hips")
	var speed: float=rig.motion.hip_velocity.y
	for i in range(2):
		var side := "L" if i==0 else "R"
		feet[i]=minf(rig.point(side+"Foot").y-rig.rest_point(side+"Foot").y,rig.point(side+"Toe").y-rig.rest_point(side+"Toe").y)
	if previous!=demo:
		previous=demo
		height=feet
		landing=0.
		velocity=Vector2.ZERO
		raised=[false,false]
		last_gap=gap
		separated=false
		chest_y=chest.y
		chest_speed=0.
		hip_speed=speed
		lock=[.06,.06,.06,.06]
		return
	for k in range(4): lock[k]=maxf(0.,lock[k]-dt)
	landing=maxf(0.,landing-dt)
	var current := (feet-height)/dt
	if demo in [2,5,82,83,94]:
		for i in range(2):
			if feet[i]>.035: raised[i]=true
			if raised[i] and feet[i]<.014:
				raised[i]=false
				var impact := maxf(-current[i],-velocity[i])
				var soft := venue in [0,2,4,6]
				var at: Vector3=rig.point("LFoot" if i==0 else "RFoot")
				if demo==94:
					at.x=0.
					landing=.19
				emit_contact(STEP,at,impact*1.2,.78 if soft else 1.04,-12. if soft else -8.)
	var closing := (last_gap-gap)/dt
	var width: float=WIDTH[coach]
	if gap>width+.012: separated=true
	if separated and gap<=width:
		separated=false
		emit_contact(BRUSH,(left+right)*.5,closing*3.,.95,-17.)
	var torso_speed := (chest.y-chest_y)/dt
	var load := (speed-hip_speed)/dt
	var torso_load := (torso_speed-chest_speed)/dt
	if (demo!=94 or landing>0.) and load>4. and hip_speed<-.12:
		emit_contact(LOW,hips,load*.05*DAMP[coach],.9,-17.)
	if (demo!=94 or landing>0.) and torso_load>3. and chest_speed<-.08:
		emit_contact(CLOTH,chest,torso_load*.06*DAMP[coach],1.1,-21.)
	velocity=current
	height=feet
	last_gap=gap
	hip_speed=speed
	chest_speed=torso_speed
	chest_y=chest.y
