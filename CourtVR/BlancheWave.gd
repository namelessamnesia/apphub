extends RefCounted

const Data = preload("res://BlancheWaveData.gd")
const PARTS = ["Collar","UpperArm","Forearm","Hand"]
var enabled: bool = ProjectSettings.get_setting("blanche/wave_v3",true)
var chains := {}

func bind(sk:Skeleton3D):
	chains.clear()
	for side in ["R","L"]:
		var indices:=PackedInt32Array()
		var parent:=sk.find_bone("Chest")
		for j in PARTS.size():
			var i:=sk.find_bone(side+PARTS[j])
			if parent<0 or i<0 or sk.get_bone_parent(i)!=parent: return
			var rest:=sk.get_bone_rest(i)
			var expected:Vector3=Data.REST[j]
			if side=="L": expected.x*=-1.
			if rest.origin.distance_to(expected)>.001 or not rest.basis.is_equal_approx(Basis.IDENTITY): return
			indices.append(i)
			parent=i
		chains[side]=indices

# The raw retarget overextends the elbow. Use the recorded collar only.
# Unfold through the front hemisphere to keep the elbow below the wrist.
func blend(sk:Skeleton3D,side:String,age:float,weight:float):
	var ids:PackedInt32Array=chains[side]
	var s:=1. if side=="L" else -1.
	var frame:=clampf((age-.24)*120./224.,0.,1.)*95.
	var k:=mini(int(frame),94)
	var a:Quaternion=Data.TRACKS[0][k]
	var collar:=a.slerp(Data.TRACKS[0][k+1],frame-k)
	if s>0.: collar=Quaternion(collar.x,-collar.y,-collar.z,collar.w)
	var upper:=sk.get_bone_global_pose(ids[1]).basis.get_rotation_quaternion()
	var fore:=sk.get_bone_global_pose(ids[2]).basis.get_rotation_quaternion()
	var wrist:=sk.get_bone_pose_rotation(ids[3])
	var phase:=(age-.56)*TAU*1.65
	var pulse:=smoothstep(.43,.77,age)*(1.-smoothstep(1.51,1.94,age))
	var sway:=pulse*sin(phase)
	var u:=weight
	var c:=sk.get_bone_pose_rotation(ids[0]).slerp(collar,.42*u)
	sk.set_bone_pose_rotation(ids[0],c)
	var parent:=sk.get_bone_global_pose(ids[0]).basis.get_rotation_quaternion()
	var rest:=sk.get_bone_rest(ids[2]).origin.normalized()
	var aim:=Vector3(s*(.76+.028*sway),-.29+.024*sway,.62).normalized()
	var arm:=upper.slerp(Quaternion(rest,aim),u)
	sk.set_bone_pose_rotation(ids[1],(parent.inverse()*arm).normalized())
	var lift:=Quaternion(Vector3.RIGHT,-2.88)
	var roll:=Quaternion(Vector3.UP,-s*1.42)
	var align:=Quaternion(sk.get_bone_rest(ids[3]).origin.normalized(),Vector3.DOWN)
	var lean:=Quaternion(Vector3.BACK,s*(.20-.17*sway))
	var raised:=lean*lift*roll*align
	var mid:=Quaternion(Vector3.RIGHT,-1.42)*Quaternion(Vector3.UP,-s*.60)*align
	var q:=fore.slerp(mid,u).slerp(mid.slerp(raised,u),u)
	sk.set_bone_pose_rotation(ids[2],(arm.inverse()*q).normalized())
	var flutter:=Quaternion(Vector3.BACK,-s*.16*pulse*sin(phase-.48))
	var fingers:=flutter*lean*lift*roll*Quaternion(Vector3.BACK,-s*.19)
	sk.set_bone_pose_rotation(ids[3],wrist.slerp(raised.inverse()*fingers,u).normalized())
	sk.force_update_all_bone_transforms()
