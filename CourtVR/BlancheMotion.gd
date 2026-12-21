extends RefCounted
const FLOOR_IDS = preload("res://WorkoutSession.gd").FLOOR_IDS
## Shape response and secondary motion, in metres, radians and seconds.
const SURFACE = preload("res://Blanche.gdshader")
const PORTRAIT = preload("res://assets/blanche_portrait.jpg")
var tissue:=preload("res://TissueDynamics.gd").new()
var guides:=preload("res://GuideDynamics.gd").new()
var life
var sport:=false
var face: ShaderMaterial
var exertion := 0.0
var press:=0.
var bracing:=0.
var hair_style:=0
var swing := Vector2.ZERO
var swing_rate := Vector2.ZERO
var last_axis := Vector3.BACK
var last_stride := 0.
var previous_hips := Vector3.ZERO
var hip_velocity := Vector3.ZERO
var spring := Vector2.ZERO
var spring_speed := Vector2.ZERO
var fabric:={}
var body: ShaderMaterial
var age := 0.0
var last_id := -1
var last_side := -1
var previous_head := Vector3.ZERO
var previous_velocity := Vector3.ZERO
var acceleration := Vector3.ZERO
var lag := Vector2.ZERO
var lag_rate := Vector2.ZERO
var end_lag := Vector2.ZERO
var end_rate := Vector2.ZERO
var follow := Vector2.ZERO
var follow_rate := Vector2.ZERO
# Hip extension, knee flexion under load, seat contact. Left and right
# are independent even when the pose is mirrored.
var posterior_l:=Vector3.ZERO
var posterior_r:=Vector3.ZERO
var left_load := Vector3.ZERO
var right_load := Vector3.ZERO
var breath_phase := -1.0
var expansion := 0.0
var recovery:=preload("res://BlancheRecovery.gd").new()
static var grain: NoiseTexture2D

func setup(model: Node) -> bool:
	if grain==null:
		var n:=FastNoiseLite.new()
		n.seed=1729
		n.frequency=0.33
		n.fractal_octaves=2
		grain=NoiseTexture2D.new()
		grain.width=128
		grain.height=128
		grain.seamless=true
		grain.generate_mipmaps=true
		grain.noise=n
	var count:=0
	for part in model.find_children("*","MeshInstance3D",true,false):
		var original=part.mesh.surface_get_material(0)
		if not original is StandardMaterial3D or original.albedo_texture==null: return false
		var surface:=ShaderMaterial.new()
		surface.shader=SURFACE
		surface.set_shader_parameter("guides",guides.map)
		surface.set_shader_parameter("base_map",original.albedo_texture)
		surface.set_shader_parameter("detail",grain)
		if part.name=="SportSurface":
			sport=true
			body=surface
			face=surface
			surface.set_shader_parameter("sport",true)
			surface.set_shader_parameter("angelina",model.scene_file_path.ends_with("nika.gltf"))
		elif part.name=="BodySurface":
			var fmt: int=part.mesh.surface_get_format(0)
			if (fmt & Mesh.ARRAY_FORMAT_COLOR)==0 or (fmt & Mesh.ARRAY_FORMAT_TEX_UV2)==0: return false
			body=surface
			body.set_shader_parameter("body",true)
		else:
			face=surface
			surface.set_shader_parameter("portrait",PORTRAIT)
		if part.mesh.get_surface_count()>1:
			part.set_surface_override_material(0,surface)
		else:
			part.material_override=surface
		count+=1
	return count==(1 if sport else 2) and body!=null and face!=null

func bend(a: Vector3,b: Vector3,c: Vector3) -> float:
	return (b-a).angle_to(c-b)

func posterior(rig,side:String,demo:int,rise:float)->Vector3:
	var hip:Vector3=rig.point(side+"Thigh")
	var knee:Vector3=rig.point(side+"Shin")
	var foot:Vector3=rig.point(side+"Foot")
	var supported:=1.-smoothstep(.035,.17,foot.y-rig.rest_point(side+"Foot").y)
	var fold:=smoothstep(.16,1.64,bend(hip,knee,foot))
	var flexion:=smoothstep(.13,1.55,bend(rig.point("Chest"),hip,knee))
	var study_id:int=life.study.index if life else -1
	var seated:bool=life!=null and ((study_id<0 and life.home_pose in [1,2,3,4] and life.alarm_pose<0) or (study_id>=0 and life.study.transfer.chair(study_id)))
	if seated or study_id in [191,197] or study_id>=200: return Vector3(.035,.04,.92)
	if study_id in [188,189,195,198,199]: return Vector3(.04,.05,.67)
	if demo in [9,81]:
		var drive:=smoothstep(.165,.328,rig.point("Hips").y)
		return Vector3(.06+supported*(.14+.78*drive),.06+supported*(.12+.52*drive),.75*(1.-drive))
	if study_id in [20,21,22,23,25,168,175] or demo in [13,15,26,46,47,59,86]:
		return Vector3(.045,.05,.7)
	var effort:=maxf(flexion,.68*fold)
	var push:=smoothstep(.015,.39,rise)*effort
	var idle:bool=life!=null and life.home_pose>=0 and study_id<0 and life.alarm_pose<0
	var factor:=.26 if idle else 1.
	var glute:=.055+factor*supported*(.61*effort+.28*push)
	var ham:=.04+factor*(.18*fold+.31*supported*flexion+.16*push)
	return Vector3(glute,ham,0.)

func tension(rig,side: String,ex: int) -> Vector3:
	var knee:=bend(rig.point(side+"Thigh"),rig.point(side+"Shin"),rig.point(side+"Foot"))
	var elbow:=bend(rig.point(side+"UpperArm"),rig.point(side+"Forearm"),rig.point(side+"Hand"))
	var heel: float=rig.point(side+"Foot").y-rig.rest_point(side+"Foot").y
	var quad:=smoothstep(.15,1.50,knee)*(1.0 if ex in [0,5,9,81,83] else .34)
	# Lifting the whole leg is not a calf raise. Check the toe contact.
	var toe:float=rig.point(side+"Toe").y-rig.rest_point(side+"Toe").y
	var tiptoe:=smoothstep(.002,.052,heel-toe)*(1.-smoothstep(.018,.088,toe))
	var calf:=maxf(.18*quad,tiptoe)
	var arm:=smoothstep(.18,1.86,elbow)*(.95 if ex in [6,7,12,42] else .48)
	if ex in [27,29,30,31,46,47,48,49,50,52,53,54,55,56,57,58,59,60,63,64,68,69,72,73,76,77,78,79,80]:
		arm=maxf(arm,.24+.68*smoothstep(.16,1.75,elbow))
	if ex in [10,14,27,51,61,78,79,80,94]: quad=maxf(quad,.83*smoothstep(.1,1.51,knee))
	if life and life.home_pose>=0 and life.study.index<0 and not life.travel and life.home_pose>0:
		return Vector3(.045,.025,arm*.32)
	if life and life.study.index>=0:
		if life.study.transfer.moving(): return Vector3(quad,calf,arm)*.62
		if life.study.index>=180:
			var support:=1.-smoothstep(.075,.15,rig.point(side+"Hand").y)
			return Vector3(.045,.025,arm*.32) if life.study.index>=200 else Vector3(.12*quad,.06*calf,.24*arm+.33*support)
		if life.study.index in range(90,95):
			var planted:=1.-smoothstep(.02,.12,heel)
			return Vector3(.16+.42*planted,.09+.36*planted,.21)
		if life.study.index>=70 and life.study.exercise_id()<0: return Vector3(quad,calf,arm)*.36
		if life.study.exercise_id()>=0: return floor_load(rig,side,ex,elbow,quad,arm)
		if life.study.index>=60: return Vector3(quad,.27*quad,.32*arm)
		if life.study.index<30: return Vector3(quad,calf,arm)*.28
		var planted:=1.-smoothstep(.008,.09,heel)
		quad=.19+.52*planted+.25*smoothstep(.4,1.6,knee)
		calf=maxf(tiptoe,.12+.42*planted)
	elif ex in [2,5,82,83]:
		var support:=1.-smoothstep(.012,.11,heel)
		quad=maxf(quad,.34*support+.42*smoothstep(.42,1.52,knee))
		calf=maxf(calf,.41*support)
	elif ex in [6,7,8,12,40,41,42,43,44,45,51,52,53]:
		arm=maxf(arm,.38+.49*smoothstep(.17,1.4,elbow))
	if ex in FLOOR_IDS or ex in range(89,94): return floor_load(rig,side,ex,elbow,quad,arm)
	return Vector3(quad,calf,arm)

func floor_load(rig,side:String,id:int,elbow:float,quad:float,arm:float)->Vector3:
	var fore:float=rig.point(side+"Forearm").y
	var palm:float=rig.point(side+"Hand").y
	var ankle:float=rig.point(side+"Foot").y
	var planted:=1.-smoothstep(.09,.18,minf(fore,palm))
	match id:
		6,7,12,42,43,44,45:
			var load:=.39+.39*smoothstep(.12,1.7,elbow)+.19*press
			if id==6: load*=.77
			if id==43: load*=clampf(.83+rig.point("Hips").x*(1.7 if side=="L" else -1.7),.58,1.)
			return Vector3(.19 if id==6 else .44,.17,load)
		8,20,21,22,32,40:
			return Vector3(.36+.16*bracing,.22,.12+planted*(.53+.17*bracing))
		9,81:
			var drive:=smoothstep(.16,.337,rig.point("Hips").y)
			var contact:=1.-smoothstep(.14,.3,ankle)
			return Vector3(.23+(.24+.41*drive)*contact,.045+.215*contact,.14)
		16,17,18,25,87: return Vector3(.14+.21*smoothstep(.17,.4,ankle),.11,.12+.41*planted)
		15,23,24,26,28,62: return Vector3(.36,.18,.16)
		13,84,89,90,91,92,93: return Vector3(.085,.05,.08)
	return Vector3(quad,.23*quad,arm)

func update(rig,ex: int,side: int,phase: float,dt: float):
	var head: Vector3=rig.point("Head")
	var hips: Vector3=rig.point("Hips")
	var reset: bool=last_id!=ex or last_side!=side or dt>.12 or dt<=0.0
	if reset:
		previous_hips=hips
		hip_velocity=Vector3.ZERO
		spring=Vector2.ZERO
		spring_speed=Vector2.ZERO
		exertion=0.
		last_id=ex
		last_side=side
		previous_head=head
		previous_velocity=Vector3.ZERO
		acceleration=Vector3.ZERO
		lag=Vector2.ZERO
		lag_rate=Vector2.ZERO
		end_lag=Vector2.ZERO
		end_rate=Vector2.ZERO
		follow=Vector2.ZERO
		follow_rate=Vector2.ZERO
	var delta:=clampf(dt,0.,.06)
	age+=delta
	var rate := (hips-previous_hips)/maxf(.001,dt)
	var impulse := ((rate-hip_velocity)/maxf(.001,dt)).limit_length(7.)
	hip_velocity=rate
	previous_hips=hips
	var vel: Vector3=(head-previous_head)/maxf(.001,dt)
	var accel: Vector3=(vel-previous_velocity)/maxf(.001,dt)
	previous_head=head
	previous_velocity=vel
	acceleration=acceleration.lerp(accel.limit_length(9.),1.-exp(-delta*16.))
	var demo:=ex
	if life and life.study.exercise_id()>=0: demo=life.study.exercise_id()
	var seated:=demo in range(89,94)
	var floor_pose:bool=ex in FLOOR_IDS or seated or (life!=null and life.study.on_floor())
	var reaction:=Quaternion.IDENTITY
	if life:
		reaction=life.focus(rig,delta,floor_pose,exertion,breath_phase>=0. and demo!=13 and not seated)
	if life and life.study.index<0 and ex in [0,1,2,3,4,11] and phase<.12:
		# Keep the planted feet fixed. Do not alter weighted or floor poses.
		var ease:float=life.relaxed*(1.-smoothstep(.0,.12,phase))
		var chest:int=rig.bones.Chest
		var shift:=Quaternion.from_euler(Vector3(.007*sin(age*1.45),.034*sin(age*.83),.019*sin(age*1.17)) * ease)
		shift*=Quaternion.from_euler(Vector3(-.105*life.startle+.115*life.touch.embrace+.024*life.accent,0.,-.048*life.touch.side*sin(PI*life.touch.pat)))
		rig.skeleton.set_bone_pose_rotation(chest,rig.skeleton.get_bone_pose_rotation(chest)*shift)
	if not floor_pose or (life and life.study.index>=180):
		var micro := Quaternion.from_euler(Vector3(.009*sin(age*1.42),.022*sin(age*.81)+.011*sin(age*1.71),.006*sin(age*1.26)))
		var head_id: int=rig.bones["Head"]
		var overlay:=micro*reaction
		if life and life.study.transfer.moving():
			# The outgoing frame already includes the previous gaze correction.
			overlay=Quaternion.IDENTITY.slerp(overlay,smoothstep(.0,.89,life.study.transfer.progress()))
		rig.skeleton.set_bone_pose_rotation(head_id,rig.skeleton.get_bone_pose_rotation(head_id)*overlay)
		rig.skeleton.force_update_all_bone_transforms()
	if life and life.study.index<0 and ex==0 and phase==0.: life.touch.pose(rig)
	if life and life.home_pose>=0: limit_neck(rig,dt)
	else: neck_valid=false
	var orientation: Basis=rig.skeleton.get_bone_global_pose(rig.bones["Head"]).basis
	var stride: float=rig.point("LShin").z-rig.point("RShin").z
	if reset:
		last_axis=orientation.z
		last_stride=stride
		swing=Vector2.ZERO
		swing_rate=Vector2.ZERO
	var turn_rate := ((orientation.z-last_axis)/maxf(.001,dt)).limit_length(3.)
	var step_rate := clampf((stride-last_stride)/maxf(.001,dt),-2.,2.)
	last_axis=orientation.z
	last_stride=stride
	var stroke:Vector3=life.touch.brush if life and life.home_pose>=0 and life.touch.brushing>=0 else Vector3.ZERO
	guides.tick(delta,reset,-impulse,-acceleration+turn_rate*1.5+stroke*8.,step_rate,floor_pose)
	var cloth_target := Vector2(-impulse.x*.006+step_rate*.008,-impulse.z*.005-rate.z*.01).limit_length(.016)
	if floor_pose: cloth_target=Vector2.ZERO
	var drive:=Vector2(acceleration.z-.34*acceleration.y,-acceleration.x)
	var aim:=Vector2(.055 if ex in [0,2,5] else .015,0.)+drive*.045
	aim+=Vector2(-turn_rate.y*.062,turn_rate.x*.09)-Vector2(0.,orientation.x.y*.38)
	if rig.details:
		# Swing the tip behind a turning head, with a separate restoring force.
		var local_turn:=orientation.inverse()*turn_rate
		aim.y-=clampf(local_turn.x*.036,-.085,.085)
		aim.x+=clampf(local_turn.y*.022,-.048,.048)
	if hair_style==1: aim.x+=.145
	if hair_style==2: aim.y-=.16
	if hair_style==3: aim.x-=.11
	if hair_style==4: aim.y+=.16
	if hair_style==5: aim+=Vector2(.135,-.129)
	if hair_style==6: aim+=Vector2(-.112,.127)
	aim+=Vector2(-stroke.z,stroke.x)*.19
	if floor_pose: aim=Vector2.ZERO
	if life and life.home_pose>=0:
		var local_fall:=orientation.inverse()*Vector3.DOWN
		aim+=Vector2(-local_fall.z,local_fall.x)*(.055 if floor_pose else .092)
	var force:=clampf(-acceleration.y+.25*acceleration.z,-5.,5.)
	var steps:=maxi(1,ceili(delta*120.))
	var h:=delta/steps
	for i in range(steps):
		swing_rate+=h*(151.*(cloth_target-swing)-17.*swing_rate)
		swing=(swing+h*swing_rate).limit_length(.018)
		spring_speed+=h*(-Vector2(impulse.y,impulse.x)*.28-275.*spring-22.*spring_speed)
		spring=(spring+h*spring_speed).limit_length(.004)
		lag_rate+=h*(115.*(aim-lag)-13.*lag_rate)
		lag=(lag+h*lag_rate).limit_length(.21)
		var tip_target:=lag
		if rig.details and not floor_pose:
			tip_target+=Vector2(-orientation.y.z,orientation.y.x)*.035
		end_rate+=h*(82.*(tip_target-end_lag)-12.*end_rate)
		end_lag=(end_lag+h*end_rate).limit_length(.18)
		follow_rate+=h*(Vector2(force*.29,force*.42)-Vector2(420.,190.)*follow-Vector2(25.,15.)*follow_rate)
		follow=(follow+h*follow_rate).clamp(Vector2(-.002,-.006),Vector2(.002,.006))
	if not floor_pose or (life and life.home_pose>=0):
		rig.skeleton.set_bone_pose_rotation(rig.bones["Ponytail"],Quaternion.from_euler(Vector3(lag.x,0,lag.y)))
		rig.skeleton.set_bone_pose_rotation(rig.bones["PonytailTip"],Quaternion.from_euler(Vector3(end_lag.x*.8,0,end_lag.y*.8)))
		rig.skeleton.force_update_all_bone_transforms()
	# Exponential recruitment and release avoid a pop when loading a joint.
	var alpha := 1. if reset else 1.-exp(-delta*14.)
	var lift:=smoothstep(.01,.29,rate.y) if demo in [6,7,42,43,44,45] else 0.
	press=lerpf(press,lift,alpha)
	bracing=lerpf(bracing,.63+.37*life.fatigue if life and demo in [8,20,21,22,32,40] else 0.,alpha)
	left_load=left_load.lerp(tension(rig,"L",demo),alpha)
	right_load=right_load.lerp(tension(rig,"R",demo),alpha)
	if not sport:
		posterior_l=posterior_l.lerp(posterior(rig,"L",demo,rate.y),alpha)
		posterior_r=posterior_r.lerp(posterior(rig,"R",demo,rate.y),alpha)
		body.set_shader_parameter("posterior_l",posterior_l)
		body.set_shader_parameter("posterior_r",posterior_r)
	var load_level:=maxf(left_load.length(),right_load.length())
	var demand:=clampf(load_level*.64+rate.length()*.33,0.,1.)
	if life and breath_phase<0. and life.home_pose<0: demand*=.12
	exertion=lerpf(exertion,demand,1.-exp(-delta*5.))
	recovery.tick(delta,breath_phase,left_load,right_load,exertion,demo==13 or seated)
	var cycle:=recovery.cycle
	if ex==13 and breath_phase<0. and (not life or not life.resting): cycle=phase
	var depth:=.009 if demo==13 or seated else .0032+.002*exertion+.0013*bracing+.0023*recovery.wind
	var wave:=.5-.5*cos(TAU*cycle)
	expansion=lerpf(expansion,depth*wave,1.-exp(-delta*16.))
	if not sport:
		body.set_shader_parameter("warmth",recovery.warmth)
		face.set_shader_parameter("warmth",recovery.warmth)
	var blink_time := fposmod(age,8.7)
	var blink := 1.-smoothstep(.026,.122,minf(absf(blink_time-3.25),absf(blink_time-7.92)))
	if life:
		life.drive(rig,demo,side,delta,cycle,acceleration,reset)
		blink=life.blink
	var basis: Basis=rig.skeleton.get_bone_global_pose(rig.bones["Head"]).basis
	face.set_shader_parameter("head_up",basis.y)
	face.set_shader_parameter("head_out",basis.z)
	face.set_shader_parameter("expression",Vector3(blink,exertion,.5-.5*cos(age*1.49)))
	tissue.tick(rig,delta,reset,body)
	for key in ["LThigh","RThigh","LShin","RShin","Chest","Neck","LUpperArm","RUpperArm","LForearm","RForearm"]:
		body.set_shader_parameter(key,rig.point(key))
	body.set_shader_parameter("hem_shift",swing)
	body.set_shader_parameter("spring_m",spring)
	body.set_shader_parameter("left_load",recovery.contract(left_load,recovery.left,age))
	body.set_shader_parameter("right_load",recovery.contract(right_load,recovery.right,age+.037))
	body.set_shader_parameter("breath_m",expansion)
	body.set_shader_parameter("follow_m",follow)

	for cloth in fabric:
		if fabric[cloth]==0:
			cloth.set_shader_parameter("breath",expansion)
			continue
		cloth.set_shader_parameter("swing",swing)
		cloth.set_shader_parameter("seated",minf(posterior_l.z,posterior_r.z))
		cloth.set_shader_parameter("l_hip",rig.point("LThigh"))
		cloth.set_shader_parameter("r_hip",rig.point("RThigh"))
		cloth.set_shader_parameter("l_knee",rig.point("LShin"))
		cloth.set_shader_parameter("r_knee",rig.point("RShin"))
		cloth.set_shader_parameter("l_offset",tissue.x[2])
		cloth.set_shader_parameter("r_offset",tissue.x[3])
		cloth.set_shader_parameter("shape",Vector2(.0055*posterior_l.x-.006*posterior_l.z,.0055*posterior_r.x-.006*posterior_r.z))

	if rig.details: rig.details.animate(rig,delta,reset,impulse)

# Limit the combined rotation after body animation, IK, tracking and expression.
# Work in chest space so reclining or turning the whole actor costs no neck range.
var neck_angles:=Vector3.ZERO
var neck_valid:=false


func limit_neck(rig,dt:float):
	var sk:Skeleton3D=rig.skeleton
	var chest:Basis=sk.get_bone_global_pose(rig.bones.Chest).basis
	var relative:=chest.inverse()*sk.get_bone_global_pose(rig.bones.Head).basis
	var angles:=relative.get_euler(EULER_ORDER_YXZ)
	angles=angles.clamp(Vector3(-.64,-1.15,-.51),Vector3(.77,1.15,.51))
	# Less lateral bend at the end of a turn.
	var limits:=Vector3(.77 if angles.x>0. else .64,1.15,.51)
	angles=(angles/limits).limit_length(1.)*limits
	if neck_valid and dt>0.:
		angles=neck_angles+(angles-neck_angles).limit_length(2.65*minf(.05,dt))
	neck_angles=angles
	neck_valid=true
	var q:=Quaternion.from_euler(angles)
	var neck:=Quaternion.IDENTITY.slerp(q,.55)
	sk.set_bone_pose_rotation(rig.bones.Neck,neck)
	sk.set_bone_pose_rotation(rig.bones.Head,neck.inverse()*q)
	sk.force_update_all_bone_transforms()
