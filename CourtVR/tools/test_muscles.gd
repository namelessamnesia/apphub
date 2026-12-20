extends SceneTree

func _initialize():
	call_deferred("run")

func run():
	var rig=preload("res://TrainerRig.gd").new()
	root.add_child(rig)
	assert(rig.setup())
	var m=rig.motion
	for exercise in [0,1,9,81]:
		for side in 2:
			rig.apply_pose(exercise,0.,side,0.)
			var begin:Vector3=m.posterior_l
			var heel:float=m.left_load.y
			for i in range(1,73):
				rig.apply_pose(exercise,i/144.,side,1./72.)
				for load in [m.posterior_l,m.posterior_r,m.left_load,m.right_load]:
					assert(load.is_finite() and load[load.max_axis_index()]<=1.001)
					assert(load.x>=0. and load.y>=0. and load.z>=0.)
			print(exercise,"/",side," ",begin," -> ",m.posterior_l," ",m.posterior_r," calf ",heel," -> ",m.left_load.y)
			if exercise==0: assert(m.posterior_l.x>begin.x+.35)
			if exercise==1: assert(m.left_load.y>heel+.6)
			if exercise==9: assert(m.posterior_l.x>begin.x+.5 and m.posterior_l.z<.05)
			if exercise==81:
				var support:Vector3=m.posterior_l if side==0 else m.posterior_r
				var free:Vector3=m.posterior_r if side==0 else m.posterior_l
				assert(support.x>free.x+.65 and support.y>free.y+.35)
				assert((m.right_load.y if side==0 else m.left_load.y)<.08)
	m.life.home_pose=1
	rig.apply_pose(0,0.,0,0.)
	assert(m.posterior_l.z>.8 and m.posterior_r.x<.1)
	for i in 180:
		m.life.study.select(rig,i)
		m.life.study.transfer.current=i
		m.life.study.transfer.next=i
		rig.apply_pose(0,0.,0,.016)
		assert(m.posterior_l.is_finite() and m.posterior_r.is_finite())
	print("MUSCLES_OK")
	quit()
