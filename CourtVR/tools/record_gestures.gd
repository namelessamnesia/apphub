extends SceneTree
func _initialize(): call_deferred("run")
func run():
	ProjectSettings.set_setting("blanche/details_v3",true)
	var out=FileAccess.open(OS.get_cmdline_user_args()[0],FileAccess.WRITE)
	var keys=JSON.parse_string(FileAccess.get_file_as_string("res://assets/blanche_v3.gltf")).nodes.slice(3)
	for action in [0,1]:
		for sign_side in [-1.,1.]:
			seed(27)
			var rig=preload("res://TrainerRig.gd").new()
			root.add_child(rig)
			assert(rig.setup(false,false,true))
			var life=rig.motion.life
			life.home_pose=0
			life.posture.wave.enabled=true
			for t in 216:
				if t==18:
					var idle=life.posture.idle
					idle.point_target=Vector3(sign_side*.44,1.58,1.15)
					idle.begin(idle.WAVE if action==0 else idle.POINT,sign_side)
				rig.apply_pose(0,0.,0,1./72.)
				if t%2: continue
				var data=PackedVector3Array()
				for k in keys:
					var tr:Transform3D=rig.skeleton.get_bone_global_pose(rig.bones[k.name])
					data.append_array(PackedVector3Array([tr.basis.x,tr.basis.y,tr.basis.z,tr.origin]))
				out.store_buffer(data.to_byte_array())
			rig.free()
	out.close()
	quit()
