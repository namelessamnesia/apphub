extends SceneTree

func _initialize(): call_deferred("run")

func run():
	var rig=preload("res://TrainerRig.gd").new()
	root.add_child(rig)
	assert(rig.setup(false,false,OS.get_cmdline_user_args().has("--v3")))
	var life=rig.motion.life
	life.home_pose=0
	var study=life.study
	var camera:=Camera3D.new()
	root.add_child(camera)
	camera.position=Vector3(.15,1.34,.73)
	camera.rotation.y=.41
	camera.current=true
	var mesh:MeshInstance3D=rig.find_child("BodySurface",true,false)
	var arrays:=[]
	for idx in mesh.mesh.get_surface_count(): arrays.append(mesh.mesh.surface_get_arrays(idx))
	var origin:Transform3D=rig.transform
	var previous:=Vector3.ZERO
	for id in [180,181,182,183,184,185,186,187,188,189,190,191,192,193,194,195,196,197,198,199,200,205,206,201,202,207,208,203,204,209,-1]:
		if id<0: study.close(rig)
		else: study.select(rig,id)
		var frames:=0
		while not study.settled() or frames==0:
			study.tick(rig,.04)
			var angles:Vector3=rig.motion.neck_angles
			assert(absf(angles.y)<=1.151 and absf(angles.z)<=.511 and angles.x>=-.641 and angles.x<=.771)
			assert(angles.distance_to(previous)<.107)
			previous=angles
			if study.transfer.current>=200 or study.transfer.next>=200:
				var head:Vector3=rig.transform*rig.point("Head")
				assert(head.distance_to(camera.position)>.244,str([id,head]))
			frames+=1
			assert(frames<600,str(id))
		if id<0: break
		assert(not study.bench.visible)
		check_surface(rig,mesh,arrays,id+1)
		if id>=200:
			var pos:Transform3D=rig.transform
			camera.rotation.y+=.23
			study.tick(rig,.04)
			assert(pos.is_equal_approx(rig.transform))
			assert(absf(rig.position.y)<.001)
		for bone in rig.bones:
			if "Pony" not in bone: assert(rig.point(bone).y>=-.001,str([id,bone]))
		if id in [180,181,182,188,192]:
			for side in ["L","R"]: assert(rig.point(side+"Hand").y<.092,str(id))
	assert(rig.transform.is_equal_approx(origin))
	print("NEARBY_OK")
	quit()

# Use skin weights before the vertex shader masks floor penetration.
func check_surface(rig,mesh:MeshInstance3D,arrays:Array,number:int):
	var sk:Skeleton3D=rig.skeleton
	var matrices:Array[Transform3D]=[]
	for i in mesh.skin.get_bind_count():
		var bone:=mesh.skin.get_bind_bone(i)
		if bone<0: bone=sk.find_bone(mesh.skin.get_bind_name(i))
		assert(bone>=0)
		matrices.append(sk.get_bone_global_pose(bone)*mesh.skin.get_bind_pose(i))
	var bottom:=INF
	var shoe:=INF
	for surface in arrays:
		var verts:PackedVector3Array=surface[Mesh.ARRAY_VERTEX]
		var joints:PackedInt32Array=surface[Mesh.ARRAY_BONES]
		var weights:PackedFloat32Array=surface[Mesh.ARRAY_WEIGHTS]
		for i in verts.size():
			var at:=Vector3.ZERO
			for k in range(4*i,4*i+4):
				at+=(matrices[joints[k]]*verts[i])*weights[k]
			bottom=minf(bottom,at.y)
			if verts[i].y<.17: shoe=minf(shoe,at.y)
	assert(bottom>=-.005 and bottom<=.006,str([number,bottom]))
	assert(shoe>=-.001,str([number,shoe]))
	for side in ["L","R"]:
		for joint in ["Hand","Foot"]:
			var angle:=sk.get_bone_pose_rotation(rig.bones[side+joint]).angle_to(Quaternion.IDENTITY)
			assert(angle<1.39,str([number,side,joint,angle]))
