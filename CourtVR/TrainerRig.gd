extends Node3D
## Imported trainer: shared deforming mesh, planted feet and a two-segment ponytail.
const MODEL = "res://assets/blanche.gltf"
var skeleton: Skeleton3D
var bones := {}
var rests := {}
var ready_model := false
var targets := {}
var toe_targets := {}

func setup() -> bool:
	if not ResourceLoader.exists(MODEL):
		return false
	var scene := load(MODEL) as PackedScene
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

func apply_pose(exercise: int, phase: float) -> void:
	if not ready_model:
		return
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
	world_rotation("Spine", Quaternion(Vector3.RIGHT, 0.41 * squat))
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
	# Low-cost secondary motion; no soft-body or cloth simulation.
	var swing := sin(TAU * phase - 0.22) * 0.095 * t + 0.17 * squat
	skeleton.set_bone_pose_rotation(bones["Ponytail"], Quaternion(Vector3.RIGHT, swing))
	skeleton.set_bone_pose_rotation(bones["PonytailTip"], Quaternion(Vector3.RIGHT, swing * 0.48 - 0.04 * squat))
	skeleton.force_update_all_bone_transforms()

func validate_pose() -> bool:
	for name in bones:
		if not point(name).is_finite():
			return false
	for name in targets:
		if point(name).distance_to(targets[name]) > 0.004:
			return false
	for name in toe_targets:
		if point(name).distance_to(toe_targets[name]) > 0.004:
			return false
	return true
