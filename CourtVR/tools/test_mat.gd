extends SceneTree

func _initialize():
	call_deferred("run")

func run():
	var rig=preload("res://TrainerRig.gd").new()
	root.add_child(rig)
	assert(rig.setup())
	var m=rig.motion
	var max_drift:=0.
	for id in [6,7,8,9,12,20,21,22,25,32,42,81,89,90,91,92,93]:
		for side in 2:
			var contact:=[]
			var base:={}
			var peak:=0.
			var press:=0.
			var lower:="R" if side==0 else "L"
			match id:
				6: contact=["LShin","RShin","LHand","RHand"]
				7,12,42: contact=["LToe","RToe","LHand","RHand"]
				8: contact=["LForearm","RForearm","LToe","RToe"]
				9: contact=["LFoot","RFoot","LHand","RHand"]
				20,21,22,32: contact=[lower+"Forearm",lower+"Hand"]
				25: contact=[lower+"Shin",("L" if side==0 else "R")+"Hand"]
				81: contact=[("L" if side==0 else "R")+"Foot"]
				_: contact=["Hips","LFoot","RFoot"]
			for frame in 73:
				var p:=frame/72.
				m.breath_phase=p
				rig.apply_pose(id,p,side,1./72.)
				assert(rig.validate_pose())
				if id>=89 and frame==0: check_shoes(rig)
				for key in contact:
					var point:Vector3=rig.point(key)
					if frame==0: base[key]=point
					var d:=point.distance_to(base[key])
					max_drift=maxf(max_drift,d)
					assert(d<.003,"%d %s drift %f"%[id,key,d])
				peak=maxf(peak,m.expansion)
				press=maxf(press,m.press)
				if id in [20,21,22,32] and frame==36:
					var diff:float=m.right_load.z-m.left_load.z
					assert(diff*(1 if side==0 else -1)>.35)
			if id==7: assert(press>.25)
			if id==89: assert(peak>.007)
	print("MAT_OK max drift ",max_drift)
	quit()

# Check the skinned shoe vertices before the shader clamps them against the floor.
func check_shoes(rig):
	var sk:Skeleton3D=rig.skeleton
	var mesh:MeshInstance3D=rig.find_child("BodySurface",true,false)
	var arrays:=mesh.mesh.surface_get_arrays(0)
	var verts:PackedVector3Array=arrays[Mesh.ARRAY_VERTEX]
	var joints:PackedInt32Array=arrays[Mesh.ARRAY_BONES]
	var weights:PackedFloat32Array=arrays[Mesh.ARRAY_WEIGHTS]
	var matrices:Array[Transform3D]=[]
	for i in mesh.skin.get_bind_count():
		var bone:=mesh.skin.get_bind_bone(i)
		if bone<0: bone=sk.find_bone(mesh.skin.get_bind_name(i))
		assert(bone>=0)
		matrices.append(sk.get_bone_global_pose(bone)*mesh.skin.get_bind_pose(i))
	var floor_y:=[INF,INF]
	for i in verts.size():
		if verts[i].y>.17: continue
		var at:=Vector3.ZERO
		for k in range(4*i,4*i+4):
			at+=(matrices[joints[k]]*verts[i])*weights[k]
		var side:=int(verts[i].x>0.)
		floor_y[side]=minf(floor_y[side],at.y)
	for height in floor_y: assert(height>=0. and height<.006,str(floor_y))
	for side in ["L","R"]:
		var shin:=sk.get_bone_global_pose(rig.bones[side+"Shin"]).basis
		var foot:=sk.get_bone_global_pose(rig.bones[side+"Foot"]).basis
		assert(shin.get_rotation_quaternion().angle_to(foot.get_rotation_quaternion())<.90)
	print("YOGA_SHOES_OK ",floor_y)
