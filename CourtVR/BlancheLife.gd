extends RefCounted
# Independent focus targets, with eye lead, head follow and brief idle glances.
var touch:=preload("res://BlancheTouch.gd").new()
var accent:=0.
var joy:=.9
var cheek_lift:=Vector2.ZERO
var eyes:=Vector4.ZERO
var gaze:=preload("res://BlancheGaze.gd").new()
var look:=Vector2.ZERO
var nod:=Vector2.ZERO
var fatigue:=0.
var jaw:=0.
var speaking:=false
var speech:=Vector3.ZERO
var affection:=0.
var relaxed:=0.
var time:=0.
var object_grip:=""
var blink:=0.
var next_blink:=2.85
var curls:=PackedFloat32Array()
var rings:Array[Node3D]=[]
var locks:MeshInstance3D
var sway:=Vector2.ZERO
var velocity:=Vector2.ZERO
var greeting:=0.
var seen:=false
var near_time:=0.
const WEIGHTS=[27,33,34,35,36,37,46,47,48,49,50,52,53,55,56,57,58,59,60,63,76,77,78,79,80]
const ONE_HAND=[29,30,31,54,64]

# Signed wink, pucker, release and bilateral lid closure.
var gesture:=Vector4.ZERO
var squint:=0.
var smile:=0.
var tilt:=0.
var glance_x:=0.
var contact:=0.
var cooldown:=0.
var playful_touch:=false
var beat:=-1.
var sequence:=0
var handed:=1.

func pulse(t:float,a:float,b:float,c:float,d:float)->float:
	return smoothstep(a,b,t)*(1.-smoothstep(c,d,t))

func respond(dt:float,available:bool):
	cooldown=maxf(0.,cooldown-dt)
	if playful_touch:
		playful_touch=beat>=0. and not study.transfer.moving() and not asleep and not speaking and not tired and mood>-.15
		available=playful_touch
	if not available:
		contact=0.
		beat=-1.
		var decay:=exp(-dt*15.)
		gesture*=decay
		squint*=decay
		smile*=decay
		tilt*=decay
		glance_x*=decay
		return
	contact+=dt
	if beat<0.:
		if contact<.7 or cooldown>0. or blink>.01: return
		beat=0.
		handed=1. if sequence%2==0 else -1.
		cooldown=16.+3.*sin(sequence*2.3)
	beat+=dt
	var kiss:=sequence%3==0
	var wink:=sequence%3!=2
	var t:=beat
	glance_x=-handed*.115*pulse(t,0.,.12,.35,.49)
	tilt=handed*.084*pulse(t,.14,.66,.96,1.49)
	# The cheek anticipates closure and relaxes after the upper lid opens.
	squint=handed*pulse(t,.48,.72,.86,1.18) if wink else 0.
	gesture.x=handed*pulse(t,.59,.70,.82,1.055) if wink else 0.
	gesture.y=pulse(t,1.15,1.64,1.96,2.29) if kiss else 0.
	gesture.z=pulse(t,1.92,2.07,2.14,2.36) if kiss else 0.
	gesture.w=pulse(t,1.56,1.72,1.95,2.21) if kiss else 0.
	smile=pulse(t,.2,.75,.98,1.37)*.78+pulse(t,2.19,2.63,3.04,3.68) if kiss else pulse(t,.22,.86,1.42,2.14)
	if t>=(3.7 if kiss else 2.15):
		beat=-1.
		sequence+=1
		playful_touch=false

func setup(rig):
	curls.resize(10)
	var hoop:=TorusMesh.new()
	hoop.inner_radius=.011
	hoop.outer_radius=.013
	hoop.rings=28
	hoop.ring_segments=6
	var gold:=StandardMaterial3D.new()
	gold.albedo_color=Color("e5ad60")
	gold.metallic=.64
	gold.roughness=.29
	hoop.material=gold
	for i in range(2):
		var pivot:=Node3D.new()
		rig.add_child(pivot)
		rings.append(pivot)
		var ring:=MeshInstance3D.new()
		pivot.add_child(ring)
		ring.mesh=hoop
		ring.rotation.x=PI*.5
		ring.position.y=-.012
		ring.cast_shadow=GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	# Thin curved ribbons at the temples and ponytail. One shared draw call.
	var mesh:=SurfaceTool.new()
	mesh.begin(Mesh.PRIMITIVE_TRIANGLES)
	var rng:=RandomNumberGenerator.new()
	rng.seed=2407
	for s in [-1.,1.]:
		for n in range(44):
			var back:=n>=16
			var w:=rng.randf_range(.00019,.00065)
			var tint:=Color("a67950").lerp(Color("f5d6a1"),rng.randf_range(.12,.97))
			var length:=rng.randf_range(.11,.245) if back else rng.randf_range(.044,.12)
			var z:=rng.randf_range(-.122,-.078) if back else rng.randf_range(-.025,.012)
			var prev:=Vector3.ZERO
			for k in range(13):
				var t:=float(k)/12.
				var d:=sin(12.*t+n)*.004
				var x:=.044+.045*sin(t*2.) if back else .058+.018*sin(t*2.8)
				var pos:=Vector3(s*(x+d),(.135 if back else .109)-length*t,z+d-.025*t)
				if k>0:
					var span:=Vector3.RIGHT*w
					var tip:=span*(1.-t*.92)
					var start:=span*(1.-(t-1./12.)*.92)
					for p in [prev-start,prev+start,pos-tip,pos-tip,prev+start,pos+tip]:
						mesh.set_color(tint)
						mesh.set_normal(Vector3(s*.55,.24,.8).normalized())
						mesh.add_vertex(p)
				prev=pos
	locks=MeshInstance3D.new()
	locks.mesh=mesh.commit()
	var mat:=StandardMaterial3D.new()
	mat.vertex_color_use_as_albedo=true
	mat.cull_mode=BaseMaterial3D.CULL_DISABLED
	mat.roughness=.68
	locks.material_override=mat
	locks.cast_shadow=GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	rig.add_child(locks)

var daylight:=.65
var pupil:=0.
var flirt_time:=0.
var blush:=0.

func focus(rig,dt:float,ground:bool,effort:float,working:bool)->Quaternion:
	time+=dt
	celebrate=maxf(0.,celebrate-dt) if resting else 0.
	drowsiness(dt,working)
	duration=maxf(0.,duration-dt)
	face_cues.tick(dt,self)
	affect=affect.lerp(FACES[feeling] if duration>0. else Vector4.ZERO,1.-exp(-dt*5.))
	fatigue=lerpf(fatigue,.3+.7*effort if working else (.44 if tired and home_pose>=0 else 0.),1.-exp(-dt/(32. if working else 12.)))
	var head:Transform3D=rig.skeleton.get_bone_global_pose(rig.bones.Head)
	var cam:Camera3D=rig.get_viewport().get_camera_3d() if rig.is_inside_tree() else null
	var target:=Vector3(0.,0.,3.)
	if cam:
		target=head.affine_inverse()*rig.skeleton.to_local(cam.global_position)-Vector3(0,.078,.052)
	var present:=cam!=null and (not ground or study.index>=180) and target.z>(.12 if study.index>=180 else .35) and target.z<4. and absf(target.x)<target.z*1.07
	if present and not seen and near_time<=0.:
		greeting=1.
		near_time=9.
	affection=maxf(0.,affection-dt*.35)
	relaxed=lerpf(relaxed,1. if not working and not ground else 0.,1.-exp(-dt*5.))
	respond(dt,not study.transfer.moving() and face_cues.strength<.08 and (home_pose<0 or (mood>-.15 and not occupied and not tired)) and not asleep and duration<=0. and not touch.active and not speaking and present and not working and absf(target.x)<.52*target.z and absf(target.y)<.52*target.z)
	seen=present
	near_time=maxf(0.,near_time-dt)
	greeting=maxf(0.,greeting-dt*.45)
	var aim:=Vector2(atan2(target.x,target.z),atan2(target.y,target.z)) if present else Vector2.ZERO
	aim=aim.clamp(Vector2(-.42,-.21),Vector2(.42,.21))
	if study.transfer.moving(): aim=aim*.31+study.transfer.look_ahead()
	if working: aim=aim.lerp(Vector2(0.,-.066),.24+.43*effort)
	aim+=Vector2(glance_x if beat>=0. else 0.,-.024*fatigue)
	var depth:=target.z if present else 4.
	if touch.owner!=[-1,-1] and not touch.hugging:
		aim=aim.lerp(Vector2(touch.side*.28,-.25),.42+.36*sin(time*2.))
	if ground: aim*=.22
	if travel:
		aim=Vector2(travel.head_lead*.73,-.09-.19*absf(travel.incline) if not travel.direct else -.04)
	if attention.is_finite() and home_pose>=0:
		var hand_target:Vector3=head.affine_inverse()*attention
		depth=maxf(.28,hand_target.length())
		aim=aim.lerp(Vector2(atan2(hand_target.x,maxf(hand_target.z,.05)),atan2(hand_target.y,maxf(hand_target.z,.05))).limit_length(.46),.72)
	if duration>0. and speaking:
		var thoughtful:=smoothstep(.32,.91,sin(time*1.8))
		if style=="sad": aim.y-=.127*thoughtful*(1.-face_cues.strength)
		elif style=="think": aim+=Vector2(-.145,.071)*thoughtful
		elif style=="fear": aim.x+=.075*sin(time*5.)
	if reading:
		aim=gaze.read_line(dt)
		depth=.43
	elif asleep: aim=Vector2.ZERO
	elif feeling==10 and duration>0.: aim.y-=.09
	flirt_time=maxf(0.,flirt_time-dt)
	if flirt_time>0. and not asleep and not working:
		aim.y-=.14*pulse(3.1-flirt_time,.02,.18,.38,.84)
	blush=lerpf(blush,1. if flirt_time>0. else 0.,1.-exp(-dt*1.6))
	var target_pupil:=.16-.25*daylight-.055*(1.-smoothstep(.3,1.,depth))
	pupil=lerpf(pupil,target_pupil,1.-exp(-dt*2.8))
	var free_look:bool=present and not (reading or attention.is_finite() or travel or touch.active or beat>=0. or face_cues.strength>.32)
	look=gaze.sample(aim,depth,dt,free_look,working,speaking,asleep)
	if gaze.blink_due and time<next_blink-.28 and beat<0.: next_blink=time+.018
	if gaze.head_delay<=0.:
		nod=nod.lerp(aim*(.36 if working else .56),1.-exp(-dt*5.))
	var offset:=(look-nod).clamp(Vector2(-.18,-.092),Vector2(.18,.092))
	var vergence:=gaze.convergence
	eyes=Vector4(offset.x-vergence,-offset.y,offset.x+vergence,-offset.y)
	var cue:=face_cues.gaze
	if not reading and not attention.is_finite() and not asleep:
		var cue_look:=Vector2(cue.x,cue.y)
		if face_cues.current==38: cue_look.x+=.095*sin(time*8.)*face_cues.strength
		eyes=eyes*(1.-.74*face_cues.strength)+Vector4(cue_look.x,cue_look.y,cue_look.x,cue_look.y)
	eyes=eyes.clamp(Vector4(-.215,-.112,-.215,-.112),Vector4(.215,.112,.215,.112))
	# Avoid a spontaneous blink closing the other eye during a wink.
	if beat>=0. and beat<1.05:
		next_blink=maxf(next_blink,time+.32)
	if gesture.w>.9: next_blink=time+3.1
	if duration>0. and style=="fear": next_blink=minf(next_blink,time+1.4)
	var elapsed:=time-next_blink
	var reopen:=.202+.059*fatigue+(.054 if tired else 0.)
	blink=smoothstep(0.,.056,elapsed)*(1.-smoothstep(.089,reopen+.016,elapsed))
	if elapsed>reopen: next_blink=time+gaze.rng.randf_range(2.5,4.65)-.5*fatigue
	accent=lerpf(accent,speech.x if speaking else 0.,1.-exp(-dt*9.))
	blink=maxf(blink,maxf(touch.embrace*.84,maxf(affect.y*(1.-face_cues.strength),touch.caress*.69)))
	blink=maxf(blink,startle*.89)
	blink=maxf(blink,.94*yawn)
	if asleep: blink=1.
	var attitude:=.13*touch.caress*touch.side+.12*affect.w*(1.-face_cues.strength)
	if feeling==3 and duration>0. and face_cues.strength<.15: attitude+=.13*sin(time*3.)*affect.x
	var approval:=.057*pulse(1.-affection,.01,.095,.105,.21)
	var inclination:=relaxed*(.016*sin(.89*time)+.013*sin(1.39*time))
	var pose:=face_cues.pose
	return Quaternion.from_euler(Vector3(pose.y-.16*yawn+cue.z-.22*cue.y-nod.y-.044*gesture.y+approval-.116*startle+.076*accent+.065*sin(touch.pat*PI),nod.x+cue.x*.62+pose.x,tilt+cue.w+attitude+.14*touch.embrace+.074*touch.side*sin(touch.pat*PI)-.018*sin(PI*greeting)+inclination))

func drive(rig,ex:int,active:int,dt:float,cycle:float,accel:Vector3,reset:bool):
	var m=rig.motion
	var h:Transform3D=rig.skeleton.get_bone_global_pose(rig.bones.Head)
	var neck:Transform3D=rig.skeleton.get_bone_global_pose(rig.bones.Neck)
	for material in [m.face,m.body]:
		material.set_shader_parameter("neck_axis",neck.basis.y)
		material.set_shader_parameter("Neck",neck.origin)
	var local:=h.basis.inverse()*(Vector3.DOWN*9.81-accel)
	if reset:
		sway=Vector2.ZERO
		velocity=Vector2.ZERO
	var step:=dt/4.
	for n in range(4):
		velocity+=(Vector2(local.z,local.x)*7.-sway*162.-velocity*14.)*step
		sway=(sway+velocity*step).limit_length(.52)
	for i in range(2):
		var sign_x:=1. if i==0 else -1.
		rings[i].transform=h*Transform3D(Basis.from_euler(Vector3(-sway.x,.49*sign_x,sway.y)),Vector3(sign_x*.068,.044,.009))
	locks.transform=h*Transform3D(Basis.from_euler(Vector3(sway.x*.059,0.,sway.y*.067)),Vector3.ZERO)
	locks.visible=not ex in preload("res://WorkoutSession.gd").FLOOR_IDS and not study.on_floor()
	var calm:=ex in [13,84,89,90,91,92,93]
	var exhale:=smoothstep(.48,.68,cycle)*(1.-smoothstep(.84,1.,cycle))
	var strain:=clampf(.64*m.exertion+.62*fatigue+.13*m.press+.064*m.bracing,0.,1.)
	if calm: strain*=.32
	elif home_pose<0 and m.breath_phase<0.:
		strain=clampf(.79*m.recovery.wind+.32*fatigue,0.,1.)
	jaw=lerpf(jaw,smoothstep(.26,.9,strain)*(.14+.72*exhale)+(.09*exhale if calm else 0.),1.-exp(-dt*13.))
	m.face.set_shader_parameter("focus",eyes)
	m.face.set_shader_parameter("portrait_light",Vector3(pupil,daylight,blush))
	var warmth:=maxf(smile,.32*sin(greeting*PI)*(1.-strain))*(1.-gesture.y)
	warmth=maxf(warmth,affection*.73*(1.-gesture.y))
	var desired:float=(.86+.043*sin(time*1.72)+.035*sin(time*.71))*(1.-strain)*relaxed
	if home_pose>=0: desired*=clampf(.65+mood*.53,.08,1.12)
	if duration>0.: desired=maxf(0.,affect.x)
	if reading: desired=.18
	if touch.active: desired=.45 if touch.hugging else .89
	if feeling==12 and duration>0.: desired=0.
	if calm and not speaking: desired=.29+.076*exhale
	if asleep: desired=.06
	var shape:=face_cues.lips
	var lids:=face_cues.lids
	var a:=face_cues.strength
	var blend:=affect*(1.-a)
	blend.x+=shape.x
	blend.y+=lids.x
	blend.z+=face_cues.brow.y
	blend.w+=lids.z
	m.face.set_shader_parameter("affect",blend)
	var brow:=face_cues.brow
	var exert:=smoothstep(.33,.88,strain)*(1.-a)
	brow.y+=.24*exert
	lids.x+=.105*exert+.064*exhale if not asleep else 0.
	m.face.set_shader_parameter("brow_cue",brow)
	m.face.set_shader_parameter("lip_cue",shape)
	m.face.set_shader_parameter("skin_cue",face_cues.detail)
	m.face.set_shader_parameter("lid_cue",lids)
	m.face.set_shader_parameter("nuance",face_cues.nuance)
	desired=desired*(1.-a)+maxf(0.,shape.x)
	if speaking: desired*=.04+.36*a
	joy=lerpf(joy,desired*(1.-gesture.y)*(1.-yawn),1.-exp(-dt*(25. if speaking else 6.)))
	# Let the cheek lift survive individual syllables. The two sides settle separately.
	var intent:=clampf(maxf(joy,shape.x*.74)*(1.-gesture.y),0.,1.) if not asleep else 0.
	var skew:=clampf(.16*shape.z+.08*gesture.x,-.2,.2)
	var goal:=Vector2(intent*(1.+skew),intent*(1.-skew)).clamp(Vector2.ZERO,Vector2.ONE)
	if reset: cheek_lift=goal
	cheek_lift.x=lerpf(cheek_lift.x,goal.x,1.-exp(-dt*(10. if goal.x>cheek_lift.x else 6.)))
	cheek_lift.y=lerpf(cheek_lift.y,goal.y,1.-exp(-dt*(8. if goal.y>cheek_lift.y else 7.)))
	m.face.set_shader_parameter("cheek_lift",cheek_lift)
	m.face.set_shader_parameter("joy",joy)
	warmth=maxf(warmth*(1.-a),.52*joy)
	m.face.set_shader_parameter("articulation",speech)
	m.face.set_shader_parameter("gesture",gesture)
	m.face.set_shader_parameter("squint",squint)
	m.face.set_shader_parameter("mood",Vector3((speech.x if speaking else maxf(speech.x,maxf(jaw,yawn)))*(1.-gesture.y),strain,warmth))
	for i in range(2):
		var hand:Basis=rig.skeleton.get_bone_global_pose(rig.bones["LHand" if i==0 else "RHand"]).basis
		m.body.set_shader_parameter("hand_l" if i==0 else "hand_r",hand)
		var grasp:=ex in WEIGHTS or (ex>=65 and ex<=75) or (ex in ONE_HAND and active==i)
		for j in range(5):
			var index:=5*i+j
			var value:=.085+.017*j+.038*sin(1.77*time+index)+.04*strain
			value=lerpf(value,.61+.027*j-.39*touch.embrace,touch.weights[i])
			if study.index>=180:
				var resting_palm:float=1.-smoothstep(.08,.15,rig.point("LHand" if i==0 else "RHand").y)
				value=lerpf(value,.018+.008*j,resting_palm)
				if study.index in [184,197]: value=.24+.063*j+.035*sin(time*2.+.43*j)
				if study.index in [201,206,204,209]: value=.137+.039*j+.024*sin(time*1.32+.55*j)
			if travel and not travel.direct: value=lerpf(value,.021+.012*j,travel.pressure)
			if study.index==150 and i==1: value=.015 if j==1 else .29+.07*j
			elif study.index in [143,154,157]: value=.06+.03*j+.03*sin(2.4*time+j)
			if object_grip=="book": value=.19 if j==0 else .35+.035*j
			if i==1 and object_grip in ["offer","sip","tea","breakfast"]: value=.55 if j==0 else .71+.034*j
			if grasp: value=.82+.045*sin(index+time)+.02*j
			elif ex in [6,7,8,12,16,17,18,20,21,22,25,32,40,42,43,44,45,84,87] and rig.point("LHand" if i==0 else "RHand").y<.16: value=0.
			curls[index]=lerpf(curls[index],value,1.-exp(-dt*(15.+j)))
	m.body.set_shader_parameter("curl",curls)

# Mouth corners, eyelids, inner brow lift and tear sheen.
const FACES=[
	Vector4(.23,.0,.0,0), Vector4(.97,.11,.05,0), Vector4(.32,.03,.06,0),
	Vector4(1.,.34,.15,0), Vector4(0.,0.,0.,0.), Vector4(.38,.09,.13,0),
	Vector4(.08,0.,.17,0.), Vector4(.26,.22,.04,0.), Vector4(.48,.08,.13,0.),
	Vector4(.84,.2,-.15,0.), Vector4(.0,.36,.06,0.), Vector4(-.2,.04,.63,0.),
	Vector4(-.38,.13,1.,1.), Vector4(-.09,.02,.44,.0)]
var feeling:=0
var duration:=0.
var affect:=Vector4.ZERO
var asleep:=false
var home_pose:=-1
var face_cues:=preload("res://BlancheExpressions.gd").new()
var travel:RefCounted
var posture:=preload("res://BlanchePosture.gd").new()
var occupied:=false
var breath_phase:=0.
var study:=preload("res://BlancheStudy.gd").new()
var tired:=false
var sleep_clock:=0.
var next_yawn:=randf_range(28.,62.)
var yawn:=0.
var stretch:=0.
var resting:=false
var celebrate:=0.
var hour:=12
var check_hour:=0.

func drowsiness(dt:float,working:bool):
	check_hour-=dt
	if check_hour<=0.:
		hour=Time.get_time_dict_from_system().hour
		check_hour=60.
	var allowed:bool=(home_pose>=0 or resting) and not (working or speaking or asleep or occupied or travel or touch.active or reading or reach_out>.01 or study.index>=0 or duration>0.)
	if not allowed:
		sleep_clock=minf(sleep_clock,next_yawn-2.)
		yawn=move_toward(yawn,0.,dt*5.)
		stretch=move_toward(stretch,0.,dt*3.)
		return
	var sleepy:=tired or hour>=22 or hour<6
	sleep_clock+=dt*(1. if sleepy or sleep_clock>=next_yawn else .12+.44*fatigue)
	var t:=sleep_clock-next_yawn
	yawn=pulse(t,.28,1.43,1.87,3.17)
	stretch=pulse(t,0.,1.36,2.4,4.24) if home_pose in [0,1] or resting else 0.
	if t>4.3:
		next_yawn=randf_range(58.,127.)
		sleep_clock=0.
var attention:=Vector3.INF
var alarm_pose:=-1
var alarm_time:=0.
var startle:=0.
var style:="soft"
var reading:=false
var reach_out:=0.
var mood:=.3
func feel(event:String):
	style=preload("res://BlancheAlbum.gd").tone(event)
	if event in ["hem_flirt","knee_flirt"]:
		style="fun"
		flirt_time=3.1
	face_cues.begin(event,self)
	var options:Array={
		"hem_flirt":[1,2,9],"knee_flirt":[1,2,9],"jump":[6,8,3],"again":[3,9],"offer":[1,2],"sip":[7,5],"invite_hug":[2,7],
		"invite_read":[5,6],"invite_rest":[7,10],"take":[9,5],"hello":[1,2],"welcome":[1,9],"laugh":[3],"story":[5,8,9],"hard":[11,12,13],
		"pat":[6,8],"hold":[2,5,7],"both":[3,9],"cheek":[7,9],"hug":[0,7],
		"linger":[7],"comfort":[2,7],"listen":[0,5],"night":[10],"wake":[10],
		"quiet":[4,7],"rest":[7,10],"tea":[5,8],"sofa":[1,2],"release":[0,2],
		"train_pause":[4,6,10],"train_mid":[4,6,8],"train_set":[1,5,9],"train_done":[1,3,9],
		"train_start":[1,2],"train_next":[0,6,8],"go":[6],"done":[3],"set":[9],"next":[5]
	}.get(event,[0,2])
	if event.begins_with("memo_"):
		options={"fun":[3,5,9],"soft":[0,2,7],"sad":[11,13],"fear":[6,13],"think":[4,6,8]}[style]
	if event in ["space","guard","pause","drop"]: options=[11,13]
	if event=="stare": options=[5,8,9]
	feeling=options.pick_random()
	duration=5. if event=="hard" else randf_range(2.2,3.6)
