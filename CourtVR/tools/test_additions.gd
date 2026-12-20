extends SceneTree

func _initialize():
	call_deferred("run")

func run():
	var transfer=preload("res://BlancheTransfer.gd")
	for i in 180:
		for j in 180:
			var step:int=i
			for t in 32:
				if step==j: break
				step=transfer.route(step,j)
			assert(step==j,str([i,j,step]))
	var path=preload("res://BlancheTravel.gd")
	assert(path.around(Vector3.ZERO,Vector3.RIGHT*2.,Vector3.RIGHT).size()==2)
	assert(path.around(Vector3.ZERO,Vector3(2,.5,0),Vector3.RIGHT).is_empty())
	var music=preload("res://DanceMusic.gd").new()
	music.begin()
	assert(absf(music.stream.get_length()-3.2)<.001)
	music.free()
	var rig=preload("res://TrainerRig.gd").new()
	root.add_child(rig)
	assert(rig.setup())
	rig.motion.life.home_pose=0
	var study=rig.motion.life.study
	for i in range(120,180):
		study.select(rig,i)
		study.transfer.current=i
		study.transfer.next=i
		study.transfer.seat=float(transfer.chair(i))
		assert(study.tick(rig,.016)!="" and study.bench.visible==transfer.chair(i),str(i))
		for t in range(96):
			study.age=t/12.
			rig.apply_pose(0,0.,0,.016)
			for bone in rig.bones: assert(rig.point(bone).is_finite())
	print("ADDITIONS_OK")
	quit()
