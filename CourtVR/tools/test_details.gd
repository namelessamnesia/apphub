extends SceneTree
func _initialize():
	call_deferred("run")

func run():
	seed(27)
	var r=preload("res://TrainerRig.gd").new()
	root.add_child(r)
	assert(r.setup(false,false,true))
	var life=r.motion.life
	life.home_pose=0
	var idle=life.posture.idle
	assert(r.skeleton.get_bone_count()==117 and r.details!=null)
	var dt:=1./72.
	var worst:=0.
	var hair:=0.
	var hem:=0.
	for side in ["L","R"]:
		var s:=1. if side=="L" else -1.
		for cancel in [false,true]:
			life.touch.active=false
			life.mood=.6
			idle.cooldown=0.
			idle.reset()
			var target:=Vector3(.44*s,1.58,1.15)
			for k in 250:
				idle.observe(Vector3(0,1.6,1.5),true,[target,Vector3.INF],[false,false],dt)
				if k==135 and cancel: life.touch.active=true
				r.apply_pose(0,0.,0,dt)
				if k==65: assert(idle.kind==idle.POINT)
				if k==170 and cancel: assert(idle.kind==idle.NONE)
				if k in range(111,131):
					var p:Vector3=r.point(side+"Index1")
					var d:Vector3=(r.point(side+"Index3")-p).normalized()
					var miss:float=(target-p).cross(d).length()
					worst=maxf(worst,miss)
					assert(d.dot(target-p)>0.)
					assert(miss<.015)
					assert(r.skeleton.get_bone_pose_rotation(r.bones[side+"Middle2"]).get_angle()>.85)
				hair=maxf(hair,r.skeleton.get_bone_pose_rotation(r.bones.PonytailTip).angle_to(Quaternion.IDENTITY))
				hem=maxf(hem,r.skeleton.get_bone_pose_position(r.bones.Skirt_00_4).distance_to(r.skeleton.get_bone_rest(r.bones.Skirt_00_4).origin))
				assert(r.validate_pose())
			assert(idle.kind==idle.NONE)
		life.touch.active=false
		idle.begin(idle.WAVE,s)
		for k in 185:
			r.apply_pose(0,0.,0,dt)
			if k in range(58,110):
				var fore:Vector3=r.point(side+"Hand")-r.point(side+"Forearm")
				var mid:Vector3=r.point(side+"Middle3")-r.point(side+"Hand")
				assert(fore.angle_to(mid)<.38)
				assert(fore.normalized().y>.8)
		assert(idle.kind==idle.NONE)
	assert(hair>.001 and hem>.0001)
	print("DETAILS_OK worst miss ",worst," hair radians ",hair," hem metres ",hem)
	quit()
