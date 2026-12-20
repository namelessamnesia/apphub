extends Node3D
## Imported trainer: shared deforming mesh, planted feet and a two-segment ponytail.
const MODEL = "res://assets/blanche.gltf"
var skeleton: Skeleton3D
var bones := {}
var rests := {}
var ready_model := false
var motion := preload("res://BlancheMotion.gd").new()
var targets := {}
var toe_targets := {}

func setup(sport: bool=false, nika: bool=false) -> bool:
	var source := "res://assets/nika.gltf" if nika else ("res://assets/sport.gltf" if sport else MODEL)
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

func apply_pose(exercise: int, phase: float, active_side: int = 0, dt: float = 0.0) -> void:
	if not ready_model: return
	primary_pose(exercise,phase,active_side)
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
	var delta := Vector3(0, -0.275 * squat, -0.215 * squat)
	if exercise == 1:
		var ankle := rest_point("LFoot")
		var toe := rest_point("LToe")
		delta = toe + foot_rot * (ankle - toe) - ankle
	skeleton.set_bone_pose_position(bones["Hips"], rest_point("Hips") + delta)
	skeleton.force_update_all_bone_transforms()
	world_rotation("Spine", Quaternion(Vector3.RIGHT, 0.36 * squat + .05 * squat * squat))
	world_rotation("Chest", Quaternion(Vector3.RIGHT, 0.51 * squat))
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
	var length := clampf(delta.length(), absf(a-b)+0.0001, a+b-0.0001)
	var bend := pole - axis * pole.dot(axis)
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
	world_rotation(side+"Hand",rot)
	if planted: targets[side+"Hand"]=at

func arm_directions(side: String, upper: Vector3, fore: Vector3) -> void:
	aim(side+"UpperArm",side+"Forearm",upper)
	aim(side+"Forearm",side+"Hand",fore)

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
	if exercise==94:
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
			var sweep := sin(PI*smooth_curve(air))
			arm_directions(side,Vector3(sign_x*(.23+.55*sweep),-.91,.42*sweep-.42*dip),Vector3(sign_x*.21,-.76,.45+.42*sweep))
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
			q=Quaternion(Vector3(0,0,1),sgn*0.24)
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
						arm_directions(side,Vector3(s*0.34,0.91,0.1),Vector3(-s*0.26,0.96,0.12))
					else:
						arm_directions(side,Vector3(-sgn*0.24,-0.96,0),Vector3(-sgn*0.14,-0.98,0))
				11:
					var center := Vector3(s*0.056,1.20,0.31)
					wrist_ik(side,center+Vector3(0.012*s*cos(angle),0.025*sin(angle),0.012*cos(angle)),Vector3(s,-0.8,-0.5),Quaternion(Vector3.FORWARD,0.36*sin(angle))*Quaternion(Vector3.RIGHT,-PI*0.5))
				14:
					if side==side_active:
						wrist_ik(side,Vector3(-s*0.15,1.27,0.21),Vector3(s*0.5,-0.6,0.5),Quaternion(Vector3.RIGHT,-1.1))
					else:
						wrist_ik(side,Vector3(s*0.065,1.24,0.25),Vector3(s,-0.9,0.6),Quaternion(Vector3.RIGHT,-1.1))
	# Floor positions, with planted hands or elbows. Hips travel around the fixed
	# base of support; never use a standing animation under a floor exercise name.
	elif exercise in [6,7,8,12,42]:
		var knees := exercise==6
		var plank := exercise==8
		var scap := exercise==12
		var pitch := (1.37+0.14*t) if not plank else 1.51
		if exercise==42: pitch=1.42+.095*t
		if scap: pitch=1.37+0.02*t
		if knees: pitch=1.04+0.24*t
		var offset := Quaternion(Vector3.RIGHT,pitch)*(rest_point("LFoot")-base)
		var hip_y := 0.229-offset.y
		var hip_z := -0.99-offset.z
		if knees:
			hip_y=0.082+0.372*cos(pitch)
			hip_z=-0.44+0.372*sin(pitch)
		q=Quaternion(Vector3.RIGHT,pitch)
		hips=Vector3(0,hip_y,hip_z)
		setup_body(hips,q,q,q,q)
		for side in ["L","R"]:
			var s := 1.0 if side=="L" else -1.0
			if knees:
				var knee_at := Vector3(s*0.11,0.082,-0.44)
				aim(side+"Thigh",side+"Shin",knee_at-point(side+"Thigh"))
				aim(side+"Shin",side+"Foot",Vector3(0,0.4,-1))
				world_rotation(side+"Foot",Quaternion(Vector3.RIGHT,1.10))
				world_rotation(side+"Toe",Quaternion(Vector3.RIGHT,1.10))
			else:
				ankle_ik(side,Vector3(s*0.123,0.229,-0.99),Quaternion(Vector3.RIGHT,1.16),q*Vector3(0,0,1),true)
			if plank:
				aim(side+"UpperArm",side+"Forearm",Vector3(s*0.14,-1,0.04))
				aim(side+"Forearm",side+"Hand",Vector3(0,0.0,1))
				world_rotation(side+"Hand",Quaternion(Vector3.RIGHT,-PI/2.0))
			else:
				wrist_ik(side,Vector3(s*(.051 if exercise==42 else .19),0.075,0.18),Vector3(s*(.32 if exercise==42 else .72),0,-1),Quaternion(Vector3.RIGHT,-PI/2.0),true)
	# Supine routines.
	elif exercise in [9,13,15,81]:
		var h := 0.162+0.175*t if exercise in [9,81] else 0.17
		hips=Vector3(0,h,-0.02)
		var tilt := -acos(clampf((0.205-h)/0.49,-1,1))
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
				wrist_ik(side,Vector3(s*.246,.055,-.053),Vector3(s,-1,0),Quaternion(Vector3.RIGHT,-PI/2.0),true)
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
					wrist_ik(side,Vector3(s*.246,.055,-.053),Vector3(s,-1,0),Quaternion(Vector3.RIGHT,-PI/2.0),true)
				else:
					wrist_ik(side,Vector3(s*0.045,0.28+0.009*t,-0.15 if s>0 else -0.31),Vector3(s*0.9,-0.1,0.5),Quaternion(Vector3.RIGHT,-PI*0.5+0.05*sin(angle)))
		# Lay the ponytail along the floor instead of leaving it under the neck.
		world_rotation("Ponytail",head_rot)
		world_rotation("PonytailTip",head_rot)
	skeleton.force_update_all_bone_transforms()

# Knees and palms are anchored in world coordinates. A diagonal pair releases
# for bird dog, with a short plateau at full extension.
func all_fours(id: int,p: float,sgn: float):
	var arc := sin(TAU*p) if id==17 else 0.
	var reach := smooth_curve(minf(p,1.-p)*2.6) if id==25 else 0.
	var shift := .049*sin(TAU*p) if id==16 else (-.06 if id==87 else 0.)
	var twist := .73*sgn*pulse(p) if id==18 else 0.
	var flat := Quaternion(Vector3.RIGHT,PI*.5)
	var hips := Vector3(0,0,-.16+shift)
	# Solve the root height from the actual rest length, including the rotated hip offset.
	var offset := flat*(rest_point("LThigh")-rest_point("Hips"))
	var thigh_length := rest_point("LThigh").distance_to(rest_point("LShin"))
	var horizontal := Vector2(.104-offset.x,-.16-hips.z-offset.z)
	hips.y=.065-offset.y+sqrt(maxf(0.,thigh_length*thigh_length-horizontal.length_squared()))
	var spine := Quaternion(Vector3.RIGHT,PI*.5-.19*arc)
	var chest := Quaternion(Vector3.BACK,twist)*Quaternion(Vector3.RIGHT,PI*.5+.16*arc)
	var neck := Quaternion(Vector3.BACK,twist)*Quaternion(Vector3.RIGHT,PI*.5+.52*arc)
	setup_body(hips,flat,spine,chest,neck)
	for side in ["L","R"]:
		var s := 1. if side=="L" else -1.
		var leg_lift := reach if s==sgn else 0.
		var knee := Vector3(s*.104,.065,-.16)
		var d := (knee-point(side+"Thigh")).normalized()
		aim(side+"Thigh",side+"Shin",d.slerp(Vector3.FORWARD,leg_lift))
		aim(side+"Shin",side+"Foot",Vector3(0,.17*(1.-leg_lift),-1))
		world_rotation(side+"Foot",Quaternion(Vector3.RIGHT,1.52-.40*leg_lift))
		if leg_lift==0.: targets[side+"Shin"]=knee
		if id==18 and s==sgn:
			wrist_ik(side,point("Head")+chest*Vector3(s*.076,0,-.07),chest*Vector3(s,.2,.45),chest)
		else:
			var palm := Vector3(s*.163,.075,.239)
			var lift := reach if s!=sgn else 0.
			var shoulder := point(side+"UpperArm")
			var arm := (palm-shoulder).slerp(Vector3(0,0,.429),lift)
			var hand := Quaternion(Vector3.RIGHT,PI*.5 if id==87 else -PI*.5)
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
		world_rotation(side+"Foot",Quaternion(Vector3.RIGHT,tilt+elevation))
		if raised:
			wrist_ik(side,Vector3(s*.09,.07,-.012),Vector3(s,-.4,.2),base)
		else:
			var arm := Vector3(s*.135,.19-rock,1. if prone else -1.)
			arm_directions(side,arm,arm)
			world_rotation(side+"Hand",chest)
