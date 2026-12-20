extends SceneTree

func _initialize():
	call_deferred("run")

func run():
	var rig=preload("res://TrainerRig.gd").new()
	root.add_child(rig)
	assert(rig.setup())
	rig.motion.life.home_pose=0
	rig.apply_pose(0,0.,0,.01)
	var study=rig.motion.life.study
	var origin:Transform3D=rig.transform
	var seen:={}
	var eye:=Vector3(0,1.59,.76)
	for hz in [36,72,90]:
		var dt:float=1./hz
		for choice in 2:
			study.start_dance(rig,choice)
			var order:=[]
			var old:={}
			for frame in 40*hz:
				study.observe(rig,eye,Vector3.FORWARD,dt)
				study.tick(rig,dt)
				if study.index<0: break
				if study.routine>=0 and study.settled() and study.index not in order:
					order.append(study.index)
					seen[study.index]=true
				for key in ["LHand","RHand","LFoot","RFoot","LShin","RShin","Head"]:
					var p:Vector3=rig.transform*rig.point(key)
					assert(p.is_finite() and p.y>-.01)
					var speed:=p.distance_to(old.get(key,p))/dt
					assert(speed<9. if study.transfer.current==115 and not study.transfer.moving() else speed<6.,str([hz,study.transfer.current,study.transfer.next,key,speed]))
					old[key]=p
			assert(order.size()==5 and study.index<0 and rig.transform.is_equal_approx(origin))
	assert(seen.size()==10)
	study.start_dance(rig,0)
	for i in 40: study.observe(rig,eye,Vector3.BACK,.05)
	assert(not study.leaving)
	study.observe(rig,eye,Vector3.FORWARD,.05)
	assert(study.away==0.)
	for i in 52: study.observe(rig,eye,Vector3.BACK,.05)
	assert(study.leaving)
	study.start_dance(rig,1)
	study.observe(rig,rig.skeleton.to_global(rig.point("Chest")),Vector3.FORWARD,.01)
	assert(study.leaving)
	study.tick(rig,.01)
	assert(study.index<0)
	# Interrupt a live leap. Return must wait for both feet to land.
	study.select(rig,115)
	for frame in 1000:
		study.tick(rig,1./72.)
		if study.settled() and study.age>.6: break
	assert(study.landing)
	study.close(rig)
	study.tick(rig,1./72.)
	assert(study.landing and not study.transfer.moving())
	for frame in 600:
		study.tick(rig,1./72.)
		if study.index<0: break
	assert(study.index<0 and rig.transform.is_equal_approx(origin))
	print("DANCE_OK")
	quit()
