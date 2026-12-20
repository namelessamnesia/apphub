extends RefCounted
# Independent focus targets, with eye lead, head follow and brief idle glances.
var touch:=preload("res://BlancheTouch.gd").new()
var accent:=0.
var joy:=.9
var eyes:=Vector4.ZERO
var look:=Vector2.ZERO
var nod:=Vector2.ZERO
var fatigue:=0.
var jaw:=0.
var speaking:=false
var speech:=Vector3.ZERO
var affection:=0.
var relaxed:=0.
var time:=0.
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
var beat:=-1.
var sequence:=0
var handed:=1.

func pulse(t:float,a:float,b:float,c:float,d:float)->float:
	return smoothstep(a,b,t)*(1.-smoothstep(c,d,t))

func respond(dt:float,available:bool):
	cooldown=maxf(0.,cooldown-dt)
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

func focus(rig,dt:float,ground:bool,effort:float,working:bool)->Quaternion:
	time+=dt
	fatigue=lerpf(fatigue,.3+.7*effort if working else 0.,1.-exp(-dt/(32. if working else 12.)))
	var head:Transform3D=rig.skeleton.get_bone_global_pose(rig.bones.Head)
	var cam:Camera3D=rig.get_viewport().get_camera_3d() if rig.is_inside_tree() else null
	var target:=Vector3(0.,0.,3.)
	if cam:
		target=head.affine_inverse()*rig.skeleton.to_local(cam.global_position)-Vector3(0,.078,.052)
	var present:=cam!=null and not ground and target.z>.35 and target.z<4. and absf(target.x)<target.z*1.07
	if present and not seen and near_time<=0.:
		greeting=1.
		near_time=9.
	affection=maxf(0.,affection-dt*.35)
	relaxed=lerpf(relaxed,1. if not working and not ground else 0.,1.-exp(-dt*5.))
	respond(dt,not touch.active and not speaking and present and not working and absf(target.x)<.52*target.z and absf(target.y)<.52*target.z)
	seen=present
	near_time=maxf(0.,near_time-dt)
	greeting=maxf(0.,greeting-dt*.45)
	var glance:=fposmod(time,11.4)
	var side:=1. if int(time/11.4)%2==0 else -1.
	var scan:=side*(.088*(smoothstep(3.4,3.51,glance)-smoothstep(4.04,4.15,glance))-.108*(smoothstep(7.9,8.01,glance)-smoothstep(8.45,8.56,glance)))
	var aim:=Vector2(atan2(target.x,target.z),atan2(target.y,target.z)) if present else Vector2.ZERO
	aim=aim.clamp(Vector2(-.42,-.21),Vector2(.42,.21))
	aim+=Vector2(glance_x if beat>=0. else scan*(.08 if speaking else 1.),.007*sin(time*3.2)-.024*fatigue)
	if touch.owner!=[-1,-1] and not touch.hugging:
		aim=aim.lerp(Vector2(touch.side*.28,-.25),.42+.36*sin(time*2.))
	if ground: aim*=.22
	look=look.lerp(aim,1.-exp(-dt*34.))
	nod=nod.lerp(aim*(.36 if working else .56),1.-exp(-dt*5.))
	var offset:=(look-nod).clamp(Vector2(-.18,-.092),Vector2(.18,.092))
	var vergence:=clampf(.027/target.z-.009,0.,.044) if present else 0.
	eyes=Vector4(offset.x-vergence,-offset.y,offset.x+vergence,-offset.y)
	# Avoid a spontaneous blink closing the other eye during a wink.
	if beat>=0. and beat<1.05:
		next_blink=maxf(next_blink,time+.32)
	if gesture.w>.9: next_blink=time+3.1
	var elapsed:=time-next_blink
	blink=smoothstep(0.,.061,elapsed)*(1.-smoothstep(.084,.202,elapsed))
	if elapsed>.21: next_blink=time+3.42+1.05*sin(time*1.62)-.5*fatigue
	accent=lerpf(accent,speech.x if speaking else 0.,1.-exp(-dt*9.))
	blink=maxf(blink,touch.embrace*.84)
	var approval:=.057*pulse(1.-affection,.01,.095,.105,.21)
	var inclination:=relaxed*(.016*sin(.89*time)+.013*sin(1.39*time))
	return Quaternion.from_euler(Vector3(-nod.y-.044*gesture.y+approval+.076*accent+.065*sin(touch.pat*PI),nod.x,tilt+.14*touch.embrace+.074*touch.side*sin(touch.pat*PI)-.018*sin(PI*greeting)+inclination))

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
	locks.visible=not ex in preload("res://WorkoutSession.gd").FLOOR_IDS
	var strain:=clampf(.64*m.exertion+.62*fatigue,0.,1.)
	jaw=lerpf(jaw,smoothstep(.26,.9,strain)*(.54-.46*cos(TAU*(cycle-.19))),1.-exp(-dt*13.))
	m.face.set_shader_parameter("focus",eyes)
	var warmth:=maxf(smile,.32*sin(greeting*PI)*(1.-strain))*(1.-gesture.y)
	warmth=maxf(warmth,affection*.73*(1.-gesture.y))
	var desired:float=(.86+.043*sin(time*1.72)+.035*sin(time*.71))*(1.-strain)*relaxed
	if touch.active: desired=1.
	if speaking: desired*=.04
	joy=lerpf(joy,desired*(1.-gesture.y),1.-exp(-dt*(25. if speaking else 6.)))
	m.face.set_shader_parameter("joy",joy)
	warmth=maxf(warmth,.52*joy)
	m.face.set_shader_parameter("articulation",speech)
	m.face.set_shader_parameter("gesture",gesture)
	m.face.set_shader_parameter("squint",squint)
	m.face.set_shader_parameter("mood",Vector3((speech.x if speaking else maxf(speech.x,jaw))*(1.-gesture.y),strain,warmth))
	for i in range(2):
		var hand:Basis=rig.skeleton.get_bone_global_pose(rig.bones["LHand" if i==0 else "RHand"]).basis
		m.body.set_shader_parameter("hand_l" if i==0 else "hand_r",hand)
		var grasp:=ex in WEIGHTS or (ex>=65 and ex<=75) or (ex in ONE_HAND and active==i)
		for j in range(5):
			var index:=5*i+j
			var value:=.085+.017*j+.038*sin(1.77*time+index)+.04*strain
			value=lerpf(value,.61+.027*j-.39*touch.embrace,touch.weights[i])
			if grasp: value=.82+.045*sin(index+time)+.02*j
			elif ex in [6,7,8,12,16,17,18,25,42]: value=0.
			curls[index]=lerpf(curls[index],value,1.-exp(-dt*(15.+j)))
	m.body.set_shader_parameter("curl",curls)
