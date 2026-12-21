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

# Layer on this frame's ordinary arm IK. Keep the existing wrist limits downstream.
func blend(sk:Skeleton3D,side:String,age:float,weight:float):
	var frame:=clampf((age-.24)*120./224.,0.,1.)*95.
	var k:=mini(int(frame),94)
	var ids:PackedInt32Array=chains[side]
	for j in ids.size():
		var track:Array=Data.TRACKS[j]
		var a:Quaternion=track[k]
		var target:=a.slerp(track[k+1],frame-k).normalized()
		if side=="L": target=Quaternion(target.x,-target.y,-target.z,target.w)
		var i:=ids[j]
		var base:=sk.get_bone_pose_rotation(i)
		sk.set_bone_pose_rotation(i,base.slerp(target,weight).normalized())
	sk.force_update_all_bone_transforms()
