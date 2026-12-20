extends SceneTree

func _initialize(): call_deferred("run")

func run():
	var rig=preload("res://TrainerRig.gd").new()
	root.add_child(rig)
	assert(rig.setup())
	var life=rig.motion.life
	life.home_pose=0
	var study=life.study
	var camera:=Camera3D.new()
	root.add_child(camera)
	camera.position=Vector3(.15,1.34,.73)
	camera.rotation.y=.41
	camera.current=true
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
			if study.cushion.visible:
				var head:Vector3=rig.transform*rig.point("Head")
				assert(head.distance_to(camera.position)>.244,str([id,head]))
			frames+=1
			assert(frames<600,str(id))
		if id<0: break
		if id>=200:
			var pos:Transform3D=rig.transform
			camera.rotation.y+=.23
			study.tick(rig,.04)
			assert(pos.is_equal_approx(rig.transform))
			assert(study.cushion.visible)
		for bone in rig.bones:
			if "Pony" not in bone: assert(rig.point(bone).y>=-.001,str([id,bone]))
		if id in [180,181,182,188,192]:
			for side in ["L","R"]: assert(rig.point(side+"Hand").y<.092,str(id))
	assert(rig.transform.is_equal_approx(origin))
	print("NEARBY_OK")
	quit()
