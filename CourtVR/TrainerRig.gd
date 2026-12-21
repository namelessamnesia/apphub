extends Node3D
const Mechanics=preload("res://BlancheKinematics.gd")
## Imported trainer: shared deforming mesh, planted feet and a two-segment ponytail.
const MODEL = "res://assets/blanche.gltf"
var blend_from:Array[Quaternion]=[]
var blend_time:=0.
var gear
var skeleton: Skeleton3D
var bones := {}
var rests := {}
var details
const V3="res://assets/blanche_v3.gltf"
var ready_model := false
var preview_depth:=1.0
var motion := preload("res://BlancheMotion.gd").new()
var targets := {}
var toe_targets := {}

func setup(sport: bool=false, nika: bool=false, home: bool=false) -> bool:
	var source := "res://assets/nika.gltf" if nika else ("res://assets/sport.gltf" if sport else MODEL)
	if source==MODEL and home and ProjectSettings.get_setting("blanche/details_v3",true) and ResourceLoader.exists(V3):
		source=V3
	if not ResourceLoader.exists(source):
		return false
	var scene := load(source) as PackedScene
	if scene == null:
		return false
	var model := scene.instantiate()
	add_child(model)
	var found := model.find_children("*", "Skeleton3D", true, false)
	if found.is_empty():
		return false
	skeleton = found[0] as Skeleton3D
	for i in range(skeleton.get_bone_count()):
		var name := skeleton.get_bone_name(i)
		bones[name] = i
		rests[name] = skeleton.get_bone_global_rest(i)
	for name in ["Hips", "Spine", "Chest", "Neck", "Head", "Ponytail", "PonytailTip"]:
		if not bones.has(name):
			return false
	for side in ["L", "R"]:
		for part in ["Thigh", "Shin", "Foot", "Toe", "Collar", "UpperArm", "Forearm", "Hand"]:
			if not bones.has(side + part):
				return false
	if not motion.setup(model): return false
	if not motion.sport:
		motion.life=preload("res://BlancheLife.gd").new()
		motion.life.setup(self)
		if source in [MODEL,V3]: motion.life.posture.wave.bind(skeleton)
		if source==V3:
			details=preload("res://BlancheDetails.gd").new()
			details.bind(skeleton)
			motion.life.posture.idle.point_enabled=true
	gear=preload("res://TrainingGear.gd").new()
	add_child(gear)
	ready_model = true
	return true

func rest_point(name: String) -> Vector3:
	return rests[name].origin

func point(name: String) -> Vector3:
	return skeleton.get_bone_global_pose(bones[name]).origin

func world_rotation(name: String, rotation: Quaternion) -> void:
	var index: int = bones[name]
	var p := skeleton.get_bone_parent(index)
	var parent_rotation := Quaternion.IDENTITY
	if p >= 0:
		parent_rotation = skeleton.get_bone_global_pose(p).basis.get_rotation_quaternion()
	skeleton.set_bone_pose_rotation(index, (parent_rotation.inverse() * rotation).normalized())
	skeleton.force_update_all_bone_transforms()

func aim(name: String, child: String, direction: Vector3) -> void:
	var reference := (rest_point(child) - rest_point(name)).normalized()
	if direction.length_squared() > 0.000001:
		world_rotation(name, Quaternion(reference, direction.normalized()))

func leg(side: String, target: Vector3, foot_rot: Quaternion, amount: float) -> void:
	var thigh := side + "Thigh"
	var shin := side + "Shin"
	var foot := side + "Foot"
	var toe := side + "Toe"
	var hip := point(thigh)
	var line := target - hip
	var axis := line.normalized()
	var length_a := rest_point(thigh).distance_to(rest_point(shin))
	var length_b := rest_point(shin).distance_to(rest_point(foot))
	var distance := clampf(line.length(), absf(length_a - length_b) + 0.00001, length_a + length_b - 0.00001)
	var rest_axis := (rest_point(foot) - rest_point(thigh)).normalized()
	var bend := rest_point(shin) - rest_point(thigh)
	bend = (bend - rest_axis * bend.dot(rest_axis)).normalized()
	var outward := 1.0 if side == "L" else -1.0
	bend = bend.lerp(Vector3(outward * 0.18, 0, 1).normalized(), amount).normalized()
	bend = (bend - axis * bend.dot(axis)).normalized()
	var along := (length_a * length_a - length_b * length_b + distance * distance) / (2.0 * distance)
	var height := sqrt(maxf(0.0, length_a * length_a - along * along))
	var knee := hip + axis * along + bend * height
	aim(thigh, shin, knee - hip)
	aim(shin, foot, target - point(shin))
	world_rotation(foot, foot_rot)
	world_rotation(toe, Quaternion.IDENTITY)
	targets[foot] = target
	toe_targets[toe] = rest_point(toe)

# Blend the upper body between compatible standing demonstrations only.
# Foot IK and exercise-specific equipment constraints stay authoritative.
const FREE=[0,1,2,3,4,5,10,11,14,82,83,94]
func begin_change(next:int):
	blend_from.clear()
	if not motion.last_id in FREE or not next in FREE or next==motion.last_id: return
	capture_upper_body()

func capture_upper_body():
	blend_from.clear()
	for i in range(skeleton.get_bone_count()):
		blend_from.append(skeleton.get_bone_pose_rotation(i))
	blend_time=0.

func apply_pose(exercise: int, phase: float, active_side: int = 0, dt: float = 0.0) -> void:
	if not ready_model: return
	# A home gesture must not resume after an exercise or a scripted pose.
	var life=motion.life
	if life and (life.home_pose<0 or life.study.index>=0 or life.alarm_pose>=0):
		var idle=life.posture.idle
		if idle.kind in [idle.WAVE,idle.POINT]:
			if life.home_pose<0 and life.posture.mode==0 and exercise in FREE and idle.amount>0.:
				capture_upper_body()
			idle.reset()
	gear.begin()
	primary_pose(exercise,phase,active_side)
	if motion.life and motion.life.home_pose>=0: at_home(dt)
	if motion.life and motion.life.home_pose<0 and motion.life.resting and (motion.life.stretch>.001 or motion.life.celebrate>0.):
		var victory:float=motion.life.pulse(2.6-motion.life.celebrate,0.,.52,1.64,2.6)
		for side in ["L","R"]:
			var s:=1. if side=="L" else -1.
			var u:float=maxf(motion.life.stretch,victory)
			var target:Vector3=point("Hips")+Vector3((.32+.26*victory)*s,1.-.12*victory,.16)
			var wrist:Vector3=point(side+"Hand").lerp(target,u)
			wrist.x+=.32*s*sin(PI*u)
			wrist_ik(side,wrist,Vector3(s,-1,-.33),Quaternion(Vector3.RIGHT,-2.9*u))
	gear.finish()
	if not blend_from.is_empty():
		blend_time+=clampf(dt,0.,.06)
		var t:=smoothstep(0.,.42,blend_time)
		for key in ["Spine","Chest","Neck","Head","LCollar","RCollar","LUpperArm","RUpperArm","LForearm","RForearm","LHand","RHand"]:
			var i:int=bones[key]
			skeleton.set_bone_pose_rotation(i,blend_from[i].slerp(skeleton.get_bone_pose_rotation(i),t))
		skeleton.force_update_all_bone_transforms()
		if t>=1.: blend_from.clear()
	if motion.life: Mechanics.finish(self)
	motion.update(self,exercise,active_side,phase,dt)

func primary_pose(exercise: int, phase: float, active_side: int) -> void:
	if not ready_model:
		return
	if exercise>=2:
		animate_extra(exercise,phase,active_side)
		return
	targets.clear()
	toe_targets.clear()
	var midpoint := 0.56 if exercise == 0 else 0.5
	var u := clampf(phase / midpoint if phase < midpoint else (1.0 - phase) / (1.0 - midpoint), 0.0, 1.0)
	if exercise == 1:
		u = minf(1.0, u * 1.5)
	var t := u*u*u*(10.0 + u*(-15.0 + 6.0*u))
	var squat := t if exercise == 0 else 0.0
	var lift := t if exercise == 1 else 0.0
	var foot_rot := Quaternion(Vector3.RIGHT, 0.43 * lift)
	skeleton.reset_bone_poses()
	var bias:=0.
	if motion.life:
		bias=.008*sin(motion.age*1.25)*squat
	var depth:=.353 if motion.life and motion.life.home_pose<0 else .275
	var delta := Vector3(bias, -depth * squat, -.201 * squat)
	if exercise == 1:
		var ankle := rest_point("LFoot")
		var toe := rest_point("LToe")
		delta = toe + foot_rot * (ankle - toe) - ankle
	skeleton.set_bone_pose_position(bones["Hips"], rest_point("Hips") + delta)
	skeleton.force_update_all_bone_transforms()
	world_rotation("Spine", Quaternion(Vector3.RIGHT, 0.36 * squat + .05 * squat * squat))
	world_rotation("Chest", Quaternion(Vector3.RIGHT, 0.51 * squat + .022*motion.life.fatigue*squat if motion.life else .51*squat))
	world_rotation("Neck", Quaternion(Vector3.RIGHT, 0.10 * squat))
	world_rotation("Head", Quaternion(Vector3.RIGHT, 0.04 * squat))
	for side in ["L", "R"]:
		var ankle := rest_point(side + "Foot")
		var toe := rest_point(side + "Toe")
		var target := toe + foot_rot * (ankle - toe)
		if t > 0.000001:
			leg(side, target, foot_rot, squat)
		else:
			targets[side + "Foot"] = ankle
			toe_targets[side + "Toe"] = toe
		var upper: String = side + "UpperArm"
		var fore: String = side + "Forearm"
		var hand: String = side + "Hand"
		var sign_x := 1.0 if side == "L" else -1.0
		var rest_upper := (rest_point(fore) - rest_point(upper)).normalized()
		var rest_fore := (rest_point(hand) - rest_point(fore)).normalized()
		aim(upper, fore, rest_upper.lerp(Vector3(sign_x*0.23,-0.46,0.86).normalized(), squat))
		aim(fore, hand, rest_fore.lerp(Vector3(sign_x*0.13,0.04,0.98).normalized(), squat))
	skeleton.force_update_all_bone_transforms()

func validate_pose() -> bool:
	for name in bones:
		if not point(name).is_finite():
			return false
	for name in targets:
		if point(name).distance_to(targets[name]) > 0.004:
			push_error("%s misses by %.5f m"%[name,point(name).distance_to(targets[name])])
			return false
	for name in toe_targets:
		if point(name).distance_to(toe_targets[name]) > 0.004:
			return false
	return true

# Shared analytical two-segment IK. Poles specify the anatomical bend plane;
# target positions are kept independent of upper-body rotation.
func solve_link(first: String, middle: String, last: String, target: Vector3, pole: Vector3) -> Vector3:
	var start := point(first)
	var delta := target - start
	var axis := delta.normalized()
	if delta.length_squared() < 0.000001: axis = Vector3.DOWN
	var a := rest_point(first).distance_to(rest_point(middle))
	var b := rest_point(middle).distance_to(rest_point(last))
	var minimum:=absf(a-b)+.0001
	if motion.life and middle.ends_with("Shin"):
		minimum=.15
	if motion.life and middle.ends_with("Forearm"):
		minimum=sqrt(a*a+b*b+2.*a*b*cos(2.54))
	var length := clampf(delta.length(), minimum, a+b-0.0001)
	# Blend toward a stable anatomical pole near collinearity.
	var bend := pole - axis * pole.dot(axis)
	if bend.length_squared()<.0025:
		var fallback:=Vector3.BACK if middle.ends_with("Shin") else Vector3.FORWARD
		if absf(axis.z)>.94: fallback=Vector3.RIGHT if first.begins_with("L") else Vector3.LEFT
		bend+=(fallback-axis*axis.dot(fallback))*(.05-bend.length())
	if bend.length_squared()<0.00001: bend = axis.cross(Vector3.RIGHT)
	if bend.length_squared()<0.00001: bend = axis.cross(Vector3.FORWARD)
	bend = bend.normalized()
	var along := (a*a-b*b+length*length)/(2.0*length)
	var joint := start+axis*along+bend*sqrt(maxf(0.0,a*a-along*along))
	var end := start+axis*length
	aim(first,middle,joint-start)
	aim(middle,last,end-point(middle))
	return end

func setup_body(hips: Vector3, rotation: Quaternion, spine: Quaternion, chest: Quaternion, neck: Quaternion) -> void:
	skeleton.set_bone_pose_position(bones["Hips"],hips)
	world_rotation("Hips",rotation)
	world_rotation("Spine",spine)
	world_rotation("Chest",chest)
	world_rotation("Neck",neck)
	world_rotation("Head",neck)

func ankle_ik(side: String, at: Vector3, rot: Quaternion, pole: Vector3, planted: bool = true) -> void:
	var result := solve_link(side+"Thigh",side+"Shin",side+"Foot",at,pole)
	world_rotation(side+"Foot",rot)
	world_rotation(side+"Toe",rot)
	if planted:
		targets[side+"Foot"]=at
		toe_targets[side+"Toe"]=at+rot*(rest_point(side+"Toe")-rest_point(side+"Foot"))
	else:
		targets[side+"Foot"]=result

func wrist_ik(side: String, at: Vector3, pole: Vector3, rot: Quaternion, planted: bool = false) -> void:
	solve_link(side+"UpperArm",side+"Forearm",side+"Hand",at,pole)
	if motion.life and at.y<.10 and absf(rot.y)<.2:
		var contact:=1.-smoothstep(.06,.10,at.y)
		rot=rot.slerp(Mechanics.support(side,.12),contact)
	world_rotation(side+"Hand",rot)
	if planted: targets[side+"Hand"]=at

func arm_directions(side: String, upper: Vector3, fore: Vector3) -> void:
	aim(side+"UpperArm",side+"Forearm",upper)
	aim(side+"Forearm",side+"Hand",fore)
	if motion.life:
		# Keep the unloaded hand in line with the forearm.
		skeleton.set_bone_pose_rotation(bones[side+"Hand"],Quaternion.IDENTITY)

func smooth_curve(u: float) -> float:
	u=clampf(u,0.0,1.0)
	return u*u*(3.0-2.0*u)

func pulse(p: float) -> float:
	return smooth_curve(1.0-absf(2.0*p-1.0))

func animate_extra(exercise: int, p: float, active_side: int = 0) -> void:
	skeleton.reset_bone_poses()
	skeleton.force_update_all_bone_transforms()
	targets.clear()
	toe_targets.clear()
	var base := rest_point("Hips")
	var t := pulse(p)
	var angle := TAU*p
	var q := Quaternion.IDENTITY
	var hips := base
	var sgn := -1.0 if active_side==1 else 1.0
	var side_active := "R" if active_side==1 else "L"
	# Upright routines.
	if exercise in range(89,94):
		seated_yoga(exercise,p)
	elif exercise in [20,21,22,32]:
		side_support(exercise,p,sgn)
	elif exercise in [19, 26, 27, 29, 30, 31, 33, 34, 35, 36, 37, 38, 39, 40, 41, 43, 44, 45, 46, 47, 48, 49, 50, 51, 52, 53, 54, 55, 56, 57, 58, 59, 60, 61, 63, 64, 65, 66, 67, 68, 69, 70, 71, 72, 73, 74, 75, 76, 77, 78, 79, 80, 84, 85, 86, 88]:
		extend_pose(exercise,p,sgn)
	elif exercise==94:
		# Two 1.5 s hops. Each flight lasts 0.30 s at normal tempo.
		var local := fposmod(p, .5)*3.
		var air := clampf((local-.54)/.30,0.,1.)
		var spread := smooth_curve(air)
		if p>=.5: spread=1.-spread
		var arc := 4.905*.30*.30*air*(1.-air)
		# Match the vertical speed of the ballistic arc at takeoff and touchdown.
		var push := clampf((local-.35)/.19,0.,1.)
		var catch_time := clampf((1.03-local)/.19,0.,1.)
		var dip := smooth_curve((local-.05)/.30)*(1.-push*push)
		var absorb := (1.-catch_time*catch_time)*(1.-smooth_curve((local-1.03)/.42))
		var bend := dip+absorb
		hips+=Vector3(0.,arc-.1397925*bend-.024*spread,-.082*bend)
		q=Quaternion(Vector3.RIGHT,.28*bend)
		setup_body(hips,Quaternion.IDENTITY,q,q,Quaternion(Vector3.RIGHT,.05*bend))
		for side in ["L","R"]:
			var sign_x := 1. if side=="L" else -1.
			var foot := rest_point(side+"Foot")+Vector3(sign_x*.093*spread,arc,0.)
			ankle_ik(side,foot,Quaternion.IDENTITY,Vector3(sign_x*(.14+.31*spread),0,1),true)
			var sweep := smooth_curve((local-.29)/.62)
			if p>=.5: sweep=1.-sweep
			var arc_angle:=.21+2.16*sweep
			var arm:=Vector3(sign_x*sin(arc_angle),-cos(arc_angle),.12+.37*bend)
			arm_directions(side,arm,arm+Vector3(-.12*sign_x,.08,.13))
	elif exercise in [82,83]:
		var lean := 1.04*t if exercise==83 else 0.0
		var shift := .082 if exercise==82 else .082*smooth_curve(t*3.)
		hips+=Vector3(-sgn*shift,-.022-.045*t,-.074*lean)
		q=Quaternion(Vector3.RIGHT,lean)
		setup_body(hips,q,q,q,Quaternion(Vector3.RIGHT,.79*lean))
		for side in ["L","R"]:
			var s := 1. if side=="L" else -1.
			if side!=side_active:
				ankle_ik(side,rest_point(side+"Foot"),Quaternion.IDENTITY,Vector3(.09*s,0,1))
			elif exercise==82:
				aim(side+"Thigh",side+"Shin",Vector3(s*.15,-.29,1))
				aim(side+"Shin",side+"Foot",Vector3(0,-1,-.08))
				world_rotation(side+"Foot",Quaternion(Vector3.RIGHT,.18))
			else:
				# Keep the trailing thigh in line with the torso through the hinge.
				aim(side+"Thigh",side+"Shin",q*Vector3(s*.045,-1,.11))
				aim(side+"Shin",side+"Foot",q*Vector3(s*.045,-1,-.23+.17*t))
				world_rotation(side+"Foot",q)
				world_rotation(side+"Toe",q)
			arm_directions(side,Vector3(s*.37,-.91,.08),Vector3(s*.24,-.94,.22))
	elif exercise in [16,17,18,25,87]:
		all_fours(exercise,p,sgn)
	elif exercise in [23,24,28,62]:
		mat_pose(exercise,p)
	elif exercise in [2,3,4,5,10,11,14]:
		if exercise==2:
			hips += Vector3(-0.052*sin(angle),-0.04+0.012*sin(2.0*angle),0)
		if exercise==4:
			hips += Vector3(0.043*sin(angle),-0.026,0.035*cos(angle))
		if exercise==5:
			hips += Vector3(-0.045*sgn*t,-0.255*t,-0.15*t)
		if exercise==10:
			q=Quaternion(Vector3(0,0,1),sgn*preview_depth*(.34+.018*sin(angle)))
		if exercise==2:
			var sway := .065*sin(angle)
			setup_body(hips,Quaternion(Vector3.UP,-sway),Quaternion(Vector3.UP,sway*.35),Quaternion(Vector3.UP,sway),Quaternion.IDENTITY)
		else:
			setup_body(hips,Quaternion.IDENTITY,q,q,Quaternion.IDENTITY)
		for side in ["L","R"]:
			var s := 1.0 if side=="L" else -1.0
			if exercise==2:
				world_rotation(side+"Collar",Quaternion(Vector3.UP,.065*sin(angle))*Quaternion(Vector3.BACK,s*.025*cos(angle)))
			if exercise==3 or (exercise==10 and side==side_active):
				var shrug := .22+.065*cos(angle) if exercise==3 else .34
				world_rotation(side+"Collar",q*Quaternion(Vector3.BACK,s*shrug))
			var at := rest_point(side+"Foot")
			var rot := Quaternion.IDENTITY
			if exercise==2:
				var lift := smooth_curve(maxf(0.0,s*sin(angle)))
				at+=Vector3(-0.015*s*lift,0.29*lift,0.20*lift)
				rot=Quaternion(Vector3.RIGHT,.15*lift*cos(angle)*s)
			if exercise==5 and side==side_active:
				var travel := smooth_curve(minf(p*3.0,(1.0-p)*3.0))
				at+=Vector3(0,0.04*sin(PI*travel),-0.48*travel)
				rot=Quaternion(Vector3.RIGHT,0.45*travel)
				at.y+=0.062*travel
			ankle_ik(side,at,rot,Vector3(s*0.16,0,1),exercise!=2 and not (exercise==5 and side==side_active))
			match exercise:
				2:
					var swing := -s*sin(angle-.12)
					arm_directions(side,Vector3(s*0.16,-0.94,swing*0.48),Vector3(s*0.15,-0.64,0.55+swing*0.38))
				3:
					var dir := Vector3(s*0.93,0.16*cos(angle),0.20+0.16*sin(angle))
					arm_directions(side,dir,dir+Vector3(0,-0.08,0.08))
					world_rotation(side+"Hand",skeleton.get_bone_global_pose(bones[side+"Forearm"]).basis.get_rotation_quaternion())
				4:
					arm_directions(side,Vector3(s*0.50,-0.86,0.08),Vector3(-s*0.75,-0.35,0.4))
				5:
					arm_directions(side,Vector3(s*0.18,-0.94,0.18*t),Vector3(s*0.10,-0.63,0.7*t))
				10:
					if side==side_active:
						arm_directions(side,q*Vector3(s*.11,.98,.07),q*Vector3(-s*.25,.93,.08))
					else:
						arm_directions(side,Vector3(-sgn*.18,-.96,0),Vector3(sgn*.18,-.98,.11))
				11:
					var center := Vector3(s*0.056,1.20,0.31)
					wrist_ik(side,center+Vector3(0.012*s*cos(angle),0.025*sin(angle),0.012*cos(angle)),Vector3(s,-0.8,-0.5),Quaternion(Vector3.FORWARD,0.36*sin(angle))*Quaternion(Vector3.RIGHT,-PI*0.5))
				14:
					var draw:=.015*cos(angle)+.12*(1.-preview_depth)
					if side==side_active:
						arm_directions(side,Vector3(-s,.015,.49+draw),Vector3(-s,.04,.035))
					else:
						var elbow:Vector3=point("Chest")+Vector3(.065*s,.065,.226+draw)
						wrist_ik(side,elbow,Vector3(s,-1,.47),Quaternion(Vector3.RIGHT,-2.65))
	# Floor positions, with planted hands or elbows. Hips travel around the fixed
	# base of support; never use a standing animation under a floor exercise name.
	elif exercise in [6,7,8,12,42]:
		var knees := exercise==6
		var plank := exercise==8
		var scap := exercise==12
		# Solve the shoulder arc around a fixed knee or foot. The hands stay
		# planted while the chest and pelvis descend on the same beat.
		var down:=smooth_curve(p/.49) if p<.49 else 1.-smooth_curve((p-.515)/.485)
		var pitch:=1.408+.130*down
		if exercise==42: pitch=1.414+.116*down
		if scap: pitch=1.408+.024*down
		if knees: pitch=1.205+.179*down
		if plank: pitch=1.486
		q=Quaternion(Vector3.RIGHT,pitch)
		var ankle:=Vector3(.123,.230,-.99)
		hips=ankle-q*(rest_point("LFoot")-base)
		hips.x=0.
		if knees:
			hips=Vector3(0,.076,-.44)-q*(rest_point("LShin")-base)
			hips.x=0.
		var breath:=breath_wave()
		var effort:=motion.exertion
		var tremor:=effort*effort*.002*sin(19.*motion.age)
		var chest:=Quaternion(Vector3.RIGHT,pitch+(.024*down if scap else .007*breath))
		var head_q:=Quaternion(Vector3.RIGHT,pitch-.055+.014*breath)
		setup_body(hips,q,q,chest,head_q)
		if plank:
			# Correct from measured shoulder and arm length on the loaded rig.
			var upper:=minf(upper_length("L"),upper_length("R"))
			var elbow:=Vector3(.176,.064,.218)
			var shoulder:=point("LUpperArm")
			var span:=Vector2(elbow.x-shoulder.x,elbow.z-shoulder.z).length_squared()
			hips.y+=elbow.y+sqrt(maxf(0.,upper*upper-span))-shoulder.y
			hips.x=tremor
			setup_body(hips,q,q,chest,head_q)
		for side in ["L","R"]:
			var s := 1.0 if side=="L" else -1.0
			if knees:
				var knee_at := Vector3(s*rest_point("LShin").x,.076,-.44)
				targets[side+"Shin"]=knee_at
				aim(side+"Thigh",side+"Shin",knee_at-point(side+"Thigh"))
				aim(side+"Shin",side+"Foot",Vector3(0,0.4,-1))
				world_rotation(side+"Foot",Quaternion(Vector3.RIGHT,1.10))
				world_rotation(side+"Toe",Quaternion(Vector3.RIGHT,1.10))
			else:
				ankle_ik(side,Vector3(s*ankle.x,ankle.y,ankle.z),Quaternion(Vector3.RIGHT,1.16),q*Vector3(0,0,1),true)
			if plank:
				var arm_len:=upper_length(side)
				var spread:=sqrt(maxf(0.,arm_len*arm_len-pow(point(side+"UpperArm").y-.064,2)-pow(point(side+"UpperArm").z-.218,2)))
				var at:=Vector3(s*(absf(rest_point(side+"UpperArm").x)+spread),.064,.218)
				aim(side+"UpperArm",side+"Forearm",at-point(side+"UpperArm"))
				targets[side+"Forearm"]=at
				aim(side+"Forearm",side+"Hand",Vector3(0,0.0,1))
				world_rotation(side+"Hand",Mechanics.support(side))
			else:
				wrist_ik(side,Vector3(s*(.078 if exercise==42 else .214),.025,.205),Vector3(s*(.56 if exercise==42 else .52),-.08,-1),Mechanics.support(side,-.32 if exercise==42 else .12),true)
	# Supine routines.
	elif exercise in [9,13,15,81]:
		var h := .162+.175*smooth_curve(minf(p,1.-p)*2.38) if exercise in [9,81] else .17
		hips=Vector3(0,h,-0.02)
		var tilt := -acos(clampf((.183-h)/.405,-1,1))
		q=Quaternion(Vector3.RIGHT,tilt)
		var head_rot := Quaternion(Vector3.RIGHT,-PI*0.5)
		setup_body(hips,q,q,q,head_rot)
		for side in ["L","R"]:
			var s := 1.0 if side=="L" else -1.0
			var at := Vector3(s*0.14,rest_point(side+"Foot").y,0.46)
			if exercise==81 and side!=side_active:
				aim(side+"Thigh",side+"Shin",Vector3(s*.06,.77,.64))
				aim(side+"Shin",side+"Foot",Vector3(0,.73,.69))
				world_rotation(side+"Foot",Quaternion(Vector3.RIGHT,-.88))
				wrist_ik(side,Vector3(s*.26,.025,-.022),Vector3(s,-.36,0),Mechanics.support(side,.08),true)
			elif exercise==15:
				var lift := t if side==side_active else 0.0
				var thigh_dir := Vector3(s*0.07,0.96,0.23).lerp(Vector3(s*0.07,0.20,0.97),lift)
				aim(side+"Thigh",side+"Shin",thigh_dir)
				aim(side+"Shin",side+"Foot",Vector3(0,0,1).lerp(Vector3(0,0.13,1),lift))
				world_rotation(side+"Foot",Quaternion(Vector3.RIGHT,-PI*0.4))
				arm_directions(side,Vector3(s*0.06,1,0).lerp(Vector3(s*0.08,0.10,-0.99),t if side!=side_active else 0.0),Vector3(s*0.05,1,0).lerp(Vector3(s*0.05,0.12,-0.99),t if side!=side_active else 0.0))
			else:
				ankle_ik(side,at,Quaternion.IDENTITY,Vector3(s*0.18,1,0),true)
				if exercise in [9,81]:
					wrist_ik(side,Vector3(s*.26,.025,-.022),Vector3(s,-.36,0),Mechanics.support(side,.08),true)
				else:
					wrist_ik(side,Vector3(s*0.045,0.28+0.009*t,-0.15 if s>0 else -0.31),Vector3(s*0.9,-0.1,0.5),Quaternion(Vector3.RIGHT,-PI*0.5+0.05*sin(angle)))
		# Lay the ponytail along the floor instead of leaving it under the neck.
		world_rotation("Ponytail",head_rot)
		world_rotation("PonytailTip",head_rot)
	skeleton.force_update_all_bone_transforms()

# Knees and palms are anchored in world coordinates. A diagonal pair releases
# for bird dog, with a short plateau at full extension.
func all_fours(id: int,p: float,sgn: float):
	var arc := -cos(TAU*p) if id==17 else 0.
	var reach := smooth_curve(minf(p,1.-p)*2.6) if id==25 else 0.
	var shift := .033*sin(TAU*p) if id==16 else (-.025+.012*sin(TAU*p) if id==87 else 0.)
	var twist := .73*sgn*pulse(p) if id==18 else 0.
	var flat := Quaternion(Vector3.RIGHT,PI*.5)
	var hips := Vector3(0,0,-.16+shift)
	# Solve the root height from the actual rest length, including the rotated hip offset.
	var offset := flat*(rest_point("LThigh")-rest_point("Hips"))
	var thigh_length := rest_point("LThigh").distance_to(rest_point("LShin"))
	var horizontal := Vector2(.104-offset.x,-.16-hips.z-offset.z)
	hips.y=.065-offset.y+sqrt(maxf(0.,thigh_length*thigh_length-horizontal.length_squared()))
	var spine := Quaternion(Vector3.RIGHT,PI*.5+.082-.135*arc)
	var chest := Quaternion(Vector3.BACK,twist)*Quaternion(Vector3.RIGHT,PI*.5+.082+.095*arc)
	var neck := Quaternion(Vector3.BACK,twist)*Quaternion(Vector3.RIGHT,PI*.5+.52*arc)
	setup_body(hips,flat,spine,chest,neck)
	for side in ["L","R"]:
		var s := 1. if side=="L" else -1.
		var leg_lift := reach if s==sgn else 0.
		var knee := Vector3(s*.104,.065,-.16)
		var d := (knee-point(side+"Thigh")).normalized()
		aim(side+"Thigh",side+"Shin",d.slerp(Vector3.FORWARD,leg_lift))
		aim(side+"Shin",side+"Foot",Vector3(0,.25*(1.-leg_lift),-1))
		world_rotation(side+"Foot",Quaternion(Vector3.RIGHT,1.92-.80*leg_lift))
		if leg_lift==0.: targets[side+"Shin"]=knee
		if id==18 and s==sgn:
			wrist_ik(side,point("Head")+chest*Vector3(s*.076,0,-.07),chest*Vector3(s,.2,.45),chest)
		else:
			var palm := Vector3(s*.176,.031,.259)
			var lift := reach if s!=sgn else 0.
			var shoulder := point(side+"UpperArm")
			var arm := (palm-shoulder).slerp(Vector3(0,0,.429),lift)
			var hand := Mechanics.support(side,.42 if id==87 else .10).slerp(Quaternion(Vector3.RIGHT,-PI*.5),lift)
			wrist_ik(side,shoulder+arm,Vector3(s*.24,0,-1),hand,lift==0.)

func mat_pose(id: int,p: float):
	var prone := id==62
	var raised := id==28
	var rock := .118*sin(TAU*p) if id==24 else 0.
	var tilt := PI*.5 if prone else -PI*.5
	var curl := -.12 if prone else (0. if raised else .29)
	var base := Quaternion(Vector3.RIGHT,tilt+rock)
	var chest := Quaternion(Vector3.RIGHT,tilt+rock+curl)
	var head_q := Quaternion(Vector3.RIGHT,tilt+rock+curl*1.55)
	setup_body(Vector3(0,.157,0),base,base,chest,head_q)
	for side in ["L","R"]:
		var s := 1. if side=="L" else -1.
		var elevation := .17 if prone else .24+rock
		if raised: elevation=.12+1.42*smooth_curve(p/.4 if p<.4 else (1.-p)/.6)
		var direction := Vector3(s*.04,sin(elevation),cos(elevation)*(-1. if prone else 1.))
		aim(side+"Thigh",side+"Shin",direction)
		aim(side+"Shin",side+"Foot",direction+Vector3(0,-.046,0))
		if raised:
			# Follow the sagittal arc continuously as the legs reach vertical.
			var axis:Vector3=point(side+"Foot")-point(side+"Shin")
			var ref:Vector3=rest_point(side+"Foot")-rest_point(side+"Shin")
			var arc:=Quaternion(Vector3.RIGHT,tilt-elevation)
			world_rotation(side+"Shin",Quaternion(arc*ref.normalized(),axis.normalized())*arc)
		world_rotation(side+"Foot",Quaternion(Vector3.RIGHT,tilt-elevation if raised else tilt+elevation))
		if raised:
			wrist_ik(side,Vector3(s*.09,.07,-.012),Vector3(s,-.4,.2),base)
		else:
			var arm := Vector3(s*.135,.19-rock,1. if prone else -1.)
			arm_directions(side,arm,arm)
			world_rotation(side+"Hand",chest)

func extend_pose(id:int,p:float,sign_side:float):
	var t:=pulse(p)
	var base:=rest_point("Hips")
	var hips:=base
	var q:=Quaternion.IDENTITY
	var chest:=q
	var head_rot:=q
	var active:="L" if sign_side>0 else "R"
	var bend:=0.
	var lift:=0.
	var pole_x:=0.
	var shoulder:Vector3=rest_point("LUpperArm")-base
	var arm_len:=rest_point("LUpperArm").distance_to(rest_point("LForearm"))+rest_point("LForearm").distance_to(rest_point("LHand"))
	var other:=rest_point("RUpperArm").distance_to(rest_point("RForearm"))+rest_point("RForearm").distance_to(rest_point("RHand"))
	var reach:=minf(arm_len,other)-.026
	var torso:=shoulder.y
	var bar_y:=2.12
	var half:=PI*.5
	var leg_size:=rest_point("LThigh").distance_to(rest_point("LShin"))+rest_point("LShin").distance_to(rest_point("LFoot"))
	var flag:=id in [33,34,35,36,37]
	var hanging:=id>=65 and id<=75
	var supine:=id in [26,46,47,59,86]
	var seated:=id in [27,38,39,57,88]
	if flag:
		var angle:=.81 if id==33 else half
		if id==35: angle=half-.77*smooth_curve(p/.83 if p<.83 else (1.-p)/.17)
		q=Quaternion(Vector3.BACK,-sign_side*angle)
		hips=Vector3.ZERO
		hips.y=.235+leg_size*cos(angle) if id==33 else 1.18
		pole_x=sign_side*(torso+.18)
		gear.rod(Vector3(pole_x,0,0),Vector3(pole_x,2.14,0),.024)
		gear.box(Vector3(pole_x,.025,0),Vector3(.52,.05,.59))
		if id==35: hips.y=1.18-torso*cos(angle)
		hips.x=pole_x-sign_side*.18-(q*Vector3.UP*torso).x
	elif hanging:
		gear.frame(bar_y)
		if id in [68,69]: lift=.34*t
		if id==66: lift=.046*t
		if id==67: lift=.34*(1.-smooth_curve(p/.84 if p<.84 else (1.-p)/.16))
		if id in [72,73]:
			lift=(.348 if id==72 else 1.52*reach)*smooth_curve(p/.32 if p<.32 else (1.-p)/.68)
		hips=Vector3(0,bar_y-reach-torso+lift,-.043-.096*sin(PI*minf(1.,lift/.42)))
		if id==73: hips.z=-.05-.18*sin(PI*lift/(1.52*reach))
		if id in [74,75]:
			q=Quaternion(Vector3.RIGHT,-half)
			hips=Vector3(0,bar_y-reach+.035,torso)
	elif id in [52,53]:
		gear.rails()
		q=Quaternion(Vector3.RIGHT,.17+.16*t if id==52 else .06)
		hips=Vector3(0,1.20+reach-torso-(.205*t if id==52 else 0.),-.065)
	elif id==51:
		gear.bench(-.36)
		hips=Vector3(0,.45-.19*t,0)
	elif id==64:
		gear.bench(-.04)
		hips=Vector3(0,.565,0)
		q=Quaternion(Vector3.RIGHT,.34)
	elif supine:
		q=Quaternion(Vector3.RIGHT,-half+(.27 if id==26 else 0.))
		hips=Vector3(0,.155,0)
	elif seated:
		hips=Vector3(0,.163 if id not in [38,39] else .118,0)
		q=Quaternion(Vector3.RIGHT,-.61 if id==27 else .09+preview_depth*(.46+.026*sin(TAU*p)) if id==88 else .03)
	elif id in [40,45,84]:
		q=Quaternion(Vector3.RIGHT,2.29 if id!=84 else 1.82+.018*sin(TAU*p))
		hips=Vector3(0,.685-(.116*t if id==45 else 0.),0) if id!=84 else Vector3(0,.268,-.20)
	elif id==41:
		q=Quaternion(Vector3.RIGHT,PI)
		hips=Vector3(0,torso+reach+.056,0)
		gear.box(Vector3(0,1.1,-.235),Vector3(1.28,2.2,.065),4)
	elif id in [43,44,61]:
		q=Quaternion(Vector3.RIGHT,1.57 if id==61 else 1.36+.165*t)
		hips=Vector3(.105*sign_side*t if id==43 else 0.,.158 if id==61 else .345-.13*t,0.)
	elif id==19:
		hips+=Vector3(0,-.41,-.04)
		q=Quaternion(Vector3.RIGHT,1.12)
	elif id in [29,31,85]:
		bend=sign_side*(.38*preview_depth if id==85 else -.30*t if id==29 else .85*t)
		q=Quaternion(Vector3.BACK,bend)
		if id==31: hips+=Vector3(.09*sign_side*t,-.12*t,0.)
	elif id in [54,55,56,60,79,80]:
		var hinge:=1.03*t if id>=79 else 1.09
		q=Quaternion(Vector3.RIGHT,hinge)
		hips+=Vector3(0,-.104*hinge,-.161*hinge)
	elif id==78:
		hips+=Vector3(0,-.272*t,-.194*t)
		q=Quaternion(Vector3.RIGHT,.32*t)
	chest=q
	if id==19: chest=Quaternion(Vector3.BACK,sign_side*1.09*t)*q
	if id==26: chest=Quaternion(Vector3.BACK,.48*sin(TAU*p))*q
	if id==27: chest=q*Quaternion(Vector3.UP,.82*sin(TAU*p))
	head_rot=chest
	if id==31: head_rot=q*Quaternion(Vector3.UP,sign_side*.78*t)
	setup_body(hips,q,q,chest,head_rot)
	for side in ["L","R"]:
		var s:=1. if side=="L" else -1.
		var main:bool=side==active
		var foot:=rest_point(side+"Foot")
		var knee_dir:=Vector3(s*.13,0,1)
		var foot_q:=Quaternion.IDENTITY
		var straight:=Vector3.ZERO
		var lower:=Vector3.ZERO
		if flag:
			straight=q*Vector3(.06*s,-1.,0.)
			if id==36: straight=q*Vector3(.74*s,-1.,0)
			if id==34:
				straight=Vector3.BACK
				lower=q*Vector3.DOWN
			foot_q=q
		elif hanging or id in [52,53]:
			var raise_angle:=half*t if id in [70,71] else .08
			straight=Vector3(.04*s,-cos(raise_angle),sin(raise_angle))
			if id==70: lower=Vector3.DOWN
			if id in [74,75]:
				straight=Vector3(s*.05,1,.09 if id==74 else .86)
				lower=Vector3(0,-.83,1)
			foot_q=Quaternion(Vector3.RIGHT,-raise_angle)
		elif id in [51,64]:
			foot=Vector3(.125*s,.108,.42 if id==64 else .647)
			knee_dir=Vector3(0,1,1)
		elif supine:
			if id==26:
				var cycle:=.5+.5*s*sin(TAU*p)
				foot=Vector3(.10*s,.27+.095*cycle,.68-.48*cycle)
				knee_dir=Vector3.UP
			elif id==86:
				straight=Vector3(.11*s,-.05,1)
				foot_q=q
			else:
				foot=Vector3(.143*s,.115,.50)
				knee_dir=Vector3.UP
		elif seated:
			if id in [27,38] or (id==88 and not main):
				foot=Vector3(s*.124,.24 if id==38 else .113,.30 if id==38 else .47)
				knee_dir=Vector3(s*.2,1.,0.)
			else:
				straight=Vector3(s*.05,.115 if id==39 else -.032,1)
				foot_q=Quaternion(Vector3.RIGHT,-half)
		elif id in [40,45]:
			foot=Vector3(s*.123,.124,-.415)
			knee_dir=Vector3.BACK
		elif id==41:
			straight=Vector3(.03*s,1,-.16)
			foot_q=q
		elif id==84:
			var knee_pos:=Vector3(.125*s,.07,.10)
			straight=knee_pos-point(side+"Thigh")
			lower=Vector3(0,.062,-1)
			foot_q=Quaternion(Vector3.RIGHT,2.14)
		elif id in [43,44,61]:
			straight=Vector3(.025*s,-.052,-1) if id==61 else Vector3.ZERO
			foot=Vector3(.115*s,.207,-leg_size+.021)
			knee_dir=Vector3.UP
			foot_q=Quaternion(Vector3.RIGHT,2.08 if id==61 else 1.32)
		elif id==19:
			foot=Vector3(.16*s,.125 if main else .19,.43 if main else -.64)
			knee_dir=Vector3(0,1,1) if main else Vector3.DOWN
			if not main: foot_q=Quaternion(Vector3.RIGHT,1.08)
		elif id==54:
			foot.z+=-.19 if main else .19
		if straight!=Vector3.ZERO:
			aim(side+"Thigh",side+"Shin",straight)
			aim(side+"Shin",side+"Foot",lower if lower!=Vector3.ZERO else straight)
			world_rotation(side+"Foot",foot_q)
		else:
			ankle_ik(side,foot,foot_q,knee_dir,false)
		arm_pose(id,side,s,main,t,p,q,chest,reach,bar_y,pole_x)
	hardware(id,active)

func arm_pose(id:int,side:String,s:float,main:bool,t:float,p:float,q:Quaternion,chest:Quaternion,reach:float,bar_y:float,pole_x:float):
	var shoulder:=point(side+"UpperArm")
	var palm:=shoulder+Vector3(.08*s,-reach,.04)
	var pole:=Vector3(s*.3,-.3,-1)
	var rot:=Quaternion.IDENTITY
	var head_at:=point("Head")
	var center:=point("Chest")
	var floor_hand:=Quaternion(Vector3.RIGHT,-PI*.5)
	var anchor:=false
	match id:
		19:
			palm=Vector3(.068*s,.071,.414)
			if main: palm=palm.lerp(shoulder+Vector3(s*.11,reach,0.),t)
			else: rot=floor_hand
		26: palm=head_at+Vector3(s*.11,.05,0)
		27: palm=center+chest*Vector3(s*.063,-.08,.288)
		29:
			if not main: palm=head_at+Vector3(s*.085,.042,-.07)
		31,85:
			if main: palm=shoulder+q*Vector3(s*.06,reach,0.)
		33,34,35,36,37:
			palm=Vector3(pole_x,(center.y if id==33 else 1.18)+(.32 if not main else -.32),0.)
			pole=Vector3(0,0,-1)
			anchor=true
		38,39:
			palm=Vector3(s*.195,.057,0.)
			rot=floor_hand
		40,45,84:
			palm=Vector3(s*.172,.064,.49 if id==84 else .515)
			pole=Vector3(s*.42,0,-1)
			rot=floor_hand
		41:
			palm=Vector3(s*.19,.058,0.)
			rot=floor_hand
		43,44:
			palm=Vector3(s*(.315 if id==43 else .191),.065,.39 if id==43 else .228)
			rot=floor_hand
		46,47:
			palm=Vector3(s*(.22 if id==47 else .22+.056*t),shoulder.y+reach-.21*t,shoulder.z+.035)
			pole=Vector3(s,-.52,.25)
		48:
			palm=shoulder+Vector3(s*(.096-.08*t),.055+reach*.85*t,.11-.09*t)
			pole=Vector3(s,-1,0)
		49:
			palm=shoulder+Vector3(s*reach*sin(.17+t*1.38),-reach*cos(.17+t*1.38),.065)
		50:
			var a:=2.24*t
			palm=shoulder+Vector3(-s*.10,.21+.19*cos(a),-.04-.19*sin(a))
			pole=Vector3(s,.95,.25)
		51:
			palm=Vector3(s*.21,.47,-.19)
			rot=floor_hand
		52,53:
			palm=Vector3(s*.24,1.20,0)
			anchor=true
		54,55,56:
			if id==54 and not main:
				palm=point(side+"Thigh").lerp(point(side+"Shin"),.64)+Vector3(0,.06,.07)
			else:
				palm=shoulder+Vector3(.081*s,-reach+.276*t,.035-.204*t)
				pole=Vector3(s*.35,1,-1)
		57:
			palm=shoulder+Vector3(s*.072,-.08-.1*t,reach-.27*t)
		58:
			palm=shoulder+Vector3(s*reach*sin(1.41*t),-.035,reach*cos(1.41*t))
		59:
			palm=shoulder+Vector3(-s*.106,.388*cos(1.65*t),-.388*sin(1.65*t))
			pole=Vector3(s,-.3,-1)
		60:
			palm=shoulder+Vector3(s*reach*sin(.09+t*1.39),-reach*cos(.09+t*1.39),-.036)
		61:
			var shape:=p*3.
			var keys:=[Vector3(.24*s,.07,.34),Vector3(.41*s,.07,0.),Vector3(.26*s,.07,.11),Vector3(.24*s,.07,.34)]
			var key:=mini(2,int(shape))
			palm=shoulder+keys[key].lerp(keys[key+1],smooth_curve(shape-key))
			pole=Vector3(s*.3,.2,-1)
		64:
			if main:
				palm=Vector3(.127*s,.615,.38)
				rot=Quaternion(Vector3.RIGHT,-1.1-1.05*t)*Quaternion(Vector3.UP,PI)
		65,66,67,68,69,70,71,72,73,74,75:
			palm=Vector3(s*(.168 if id==69 else .228),bar_y,0.)
			pole=Vector3(s*.6,-1,-.5)
			rot=Quaternion(Vector3.RIGHT,PI)*Quaternion(Vector3.UP,PI if id==69 else 0.)
			anchor=true
		76,77:
			var a:=.15+2.40*t
			arm_directions(side,Vector3(s*.27,-1.,.03),Vector3(s*.08,-cos(a),sin(a)))
			world_rotation(side+"Hand",Quaternion(Vector3.RIGHT,-a)*Quaternion(Vector3.UP,PI*.5*s if id==77 else PI))
			return
		78: palm=center+chest*Vector3(s*.063,.045,.23)
		79,80: palm=shoulder+Vector3(s*.066,-reach+.038,.154-.15*t)
		86: palm=shoulder+Vector3(.39*s,-.064,0.)
		88: palm=Vector3((.095 if main else -.095)*s+.089*s,.205,.305+.299*preview_depth)
	wrist_ik(side,palm,pole,rot,anchor)

func hardware(id:int,active:String):
	var left:=point("LHand")
	var right:=point("RHand")
	if motion.life and id in [29,30,31,46,47,48,49,54,55,56,60,63,64,76,77,79,80]:
		left+=skeleton.get_bone_global_pose(bones.LHand).basis*Vector3(-.012,-.069,.003)
		right+=skeleton.get_bone_global_pose(bones.RHand).basis*Vector3(.012,-.069,.003)
	var mid:=(left+right)*.5
	var axis:=(left-right).normalized()
	match id:
		27,50,59,78: gear.weight(mid,Vector3.UP)
		29,30,31,54,64:
			var grip:=point(active+"Hand")
			if motion.life: grip=left if active=="L" else right
			elif id==64: grip+=skeleton.get_bone_global_pose(bones[active+"Hand"]).basis*Vector3.DOWN*.075
			gear.weight(grip,Vector3.RIGHT if id in [31,64] else Vector3.BACK)
		46,48,49,55,60,63,76,77,79:
			for hand in [left,right]:
				gear.weight(hand,Vector3.BACK if id in [49,55,60,63,77] else Vector3.RIGHT)
		47,56,80: gear.weight(mid,axis,true)
		57:
			var l:=point("LToe")
			var r:=point("RToe")
			gear.rod(left,l,.009,2)
			gear.rod(l,r,.009,2)
			gear.rod(r,right,.009,2)
		58: gear.rod(left,right,.009,2)

func at_home(dt:float):
	targets.clear()
	toe_targets.clear()
	if motion.life.alarm_pose>=0:
		var study=motion.life.study
		var old:float=study.age
		study.age=motion.life.alarm_time
		study.sample_pose(self,motion.life.alarm_pose)
		study.age=old
		return
	if motion.life.study.index>=0:
		motion.life.study.pose(self,motion.life)
		return
	motion.life.posture.pose(self,motion.life,dt)
	if motion.life.travel:
		motion.life.travel.pose(self)
		return
	if motion.life.reach_out>.001:
		for key in ["L","R"]:
			var s:=1. if key=="L" else -1.
			var at:Vector3=point(key+"UpperArm")+Vector3(s*.17,-.05,.33)
			wrist_ik(key,point(key+"Hand").lerp(at,motion.life.reach_out),Vector3(.81*s,-.63,-.24),Quaternion(Vector3.RIGHT,-1.42))

func upper_length(side:String)->float:
	return rest_point(side+"UpperArm").distance_to(rest_point(side+"Forearm"))

func breath_wave()->float:
	var cycle:=motion.breath_phase if motion.breath_phase>=0. else motion.age/4.4
	return -cos(TAU*cycle)

func side_support(id:int,p:float,sgn:float):
	var t:=pulse(p)
	var upper:="L" if sgn>0. else "R"
	var lower:="R" if sgn>0. else "L"
	var roll:=.298+(.326*t if id==21 else .007*breath_wave())
	var twist:=-sgn*.81*t if id==32 else 0.
	var q:=Quaternion(Vector3.BACK,sgn*(PI*.5-roll))
	var chest:=q*Quaternion(Vector3.UP,twist)
	var neck:=q*Quaternion(Vector3.UP,twist*.84+.045*sgn)
	var hips:=Vector3(0,.335,0)
	setup_body(hips,q,q,chest,neck)
	var elbow:=Vector3(-sgn*.423,.064,0)
	var length:=rest_point(lower+"UpperArm").distance_to(rest_point(lower+"Forearm"))
	var shoulder:=point(lower+"UpperArm")
	var delta:=Vector2(shoulder.x-elbow.x,shoulder.z-elbow.z)
	hips.y+=elbow.y+sqrt(maxf(.001,length*length-delta.length_squared()))-shoulder.y
	setup_body(hips,q,q,chest,neck)
	aim(lower+"UpperArm",lower+"Forearm",elbow-point(lower+"UpperArm"))
	aim(lower+"Forearm",lower+"Hand",Vector3.BACK)
	world_rotation(lower+"Hand",Quaternion(Vector3.RIGHT,-PI*.5))
	targets[lower+"Forearm"]=elbow
	var dir:=Vector3.UP
	if id==32:
		dir=Vector3(.53*sgn*sin(PI*t),cos(2.46*t),sin(2.46*t))
	arm_directions(upper,dir,dir+Vector3(0.,-.03,.04))
	for side in [upper,lower]:
		var high:bool=side==upper
		var foot:=Vector3(sgn*.74,.183 if high else .079,0.)
		if high and id==22: foot+=Vector3(-sgn*.106,.325,0.)*t
		ankle_ik(side,foot,Quaternion(Vector3.BACK,sgn*1.26),Vector3(0,0,1),false)

func seated_yoga(id:int,p:float):
	var wave:=sin(TAU*p)
	var breath:=breath_wave()
	var hips:=Vector3(0,.14,-.09)
	var turn:=.53*wave if id==93 else 0.
	var spine:=Quaternion.from_euler(Vector3(.035-.012*breath,.42*turn,0.))
	var chest:=Quaternion.from_euler(Vector3(.025-.014*breath,turn,0.))
	var head:=Quaternion.from_euler(Vector3(.04,turn+(.66*wave if id==90 else 0.),.32*wave if id==91 else 0.))
	setup_body(hips,Quaternion.IDENTITY,spine,chest,head)
	if id==92:
		var lift:=.27*pulse(p)
		world_rotation("LCollar",Quaternion(Vector3.BACK,lift))
		world_rotation("RCollar",Quaternion(Vector3.BACK,-lift))
	for side in ["L","R"]:
		var s:=1. if side=="L" else -1.
		# One ankle in front, one under the opposite thigh. Rest on the shoe edges.
		var foot:=Vector3(-.163*s,.076+.002*s,.273+.12*s)
		var result:=solve_link(side+"Thigh",side+"Shin",side+"Foot",foot,Vector3(s,.35,.12))
		var shin:=skeleton.get_bone_global_pose(bones[side+"Shin"]).basis.get_rotation_quaternion()
		# Relative rotation keeps the sock from twisting against the ankle.
		var yaw:=.125 if s>0. else .325
		var roll:=-.24 if s>0. else .06
		var rot:=shin*Quaternion(Vector3.RIGHT,.76)*Quaternion(Vector3.UP,yaw)*Quaternion(Vector3.BACK,roll)
		world_rotation(side+"Foot",rot)
		world_rotation(side+"Toe",rot)
		targets[side+"Foot"]=result
		var hand:=point(side+"Shin")+Vector3(-.041*s,.049+.004*s,.018)
		wrist_ik(side,hand,Vector3(.46*s,-.36,-.87),Quaternion.from_euler(Vector3(-1.16,0.,s*.47)))
