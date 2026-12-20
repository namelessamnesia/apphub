extends SceneTree

func _initialize():
	call_deferred("test")

func test():
	var rig=preload("res://TrainerRig.gd").new()
	root.add_child(rig)
	assert(rig.setup())
	var life=rig.motion.life
	var touch=life.touch
	var viewer:=Vector3(0,1.63,.4)
	var lost:=[Vector3.INF,Vector3.INF]
	var open:=[false,false]
	for hz in [36,72,90]:
		var dt:=1./float(hz)
		touch.reset()
		for frame in range(hz):
			rig.apply_pose(0,0.,0,dt)
		assert(life.joy>.7)
		var wrist:Vector3=rig.point("LHand")
		var shoulder:Vector3=rig.point("LUpperArm")
		var palms:=[Vector3.INF,wrist+Vector3.DOWN*.04]
		for frame in range(hz):
			palms[1]=wrist+Vector3(0,.16,.22)*float(frame)/hz
			touch.update(rig,dt,palms,[false,true],viewer)
			rig.apply_pose(0,0.,0,dt)
			assert(rig.validate_pose())
		assert(touch.owner==[1,-1] and rig.point("LHand").z>wrist.z+.1)
		touch.update(rig,dt,lost,open,viewer)
		assert(touch.owner==[-1,-1])
		touch.update(rig,dt,[shoulder+Vector3.BACK*.23,Vector3.INF],open,viewer)
		touch.update(rig,dt,[shoulder,Vector3.INF],open,viewer)
		assert(touch.pat>.9)
		for frame in range(hz):
			touch.update(rig,dt,[shoulder,Vector3.INF],open,viewer)
			rig.apply_pose(0,0.,0,dt)
		assert(touch.pat==0. and not touch.hugging)
		for frame in range(hz):
			touch.update(rig,dt,[rig.point("RUpperArm"),rig.point("LUpperArm")],open,viewer)
			rig.apply_pose(0,0.,0,dt)
			assert(rig.validate_pose())
		assert(touch.hugging and touch.embrace>.94 and life.blink>.7)
		assert(rig.point("LHand").z>.23 and rig.point("RHand").z>.23)
		touch.update(rig,dt,lost,open,viewer)
		assert(not touch.hugging)
	check_contacts(rig)
	var hands=preload("res://PlayerHands.gd").new()
	root.add_child(hands)
	var tracker:=XRHandTracker.new()
	tracker.has_tracking_data=true
	for i in range(26):
		tracker.set_hand_joint_flags(i,XRHandTracker.HAND_JOINT_FLAG_POSITION_VALID)
		tracker.set_hand_joint_transform(i,Transform3D(Basis.IDENTITY,Vector3(.005*i,1,0)))
	assert(hands.optical(0,tracker) and hands.closed[0])
	tracker.has_tracking_data=false
	assert(not hands.optical(0,tracker))
	hands.sample(false)
	assert(hands.visuals.visible_instance_count==0)
	hands.free()
	rig.free()
	print("TOUCH_OK")
	quit()

func check_contacts(rig):
	var life=rig.motion.life
	var touch=life.touch
	touch.reset()
	life.home_pose=0
	life.mood=.6
	life.tired=false
	life.asleep=false
	life.beat=-1.
	rig.apply_pose(0,0.,0,.02)
	var lost:=[Vector3.INF,Vector3.INF]
	var peak:=0.
	for region in ["hair","knee","hand"]:
		var face:Transform3D=rig.skeleton.get_bone_global_pose(rig.bones.Head)
		var point:Vector3=face*Vector3(0,.17,0) if region=="hair" else rig.point("LShin" if region=="knee" else "RHand")
		var palms:=[point,Vector3.INF]
		assert(touch.zone(rig,point)==region)
		for i in 3: assert(touch.playful(rig,palms,.05,true)=="")
		assert(touch.playful(rig,palms,.05,true)==region)
		for i in 120:
			assert(touch.playful(rig,palms,.05,true)=="")
			life.respond(.05,false)
			peak=maxf(peak,life.gesture.y)
		for i in 6: touch.playful(rig,lost,.05,true)
	assert(peak>.95 and touch.playful_count==3)
	var hair:Vector3=rig.point("Ponytail")
	touch.playful(rig,[hair,Vector3.INF],.02,false)
	touch.playful(rig,[hair+Vector3.RIGHT*.01,Vector3.INF],.02,false)
	assert(touch.brush.x>.1)
	touch.playful(rig,lost,.02,false)
	assert(touch.brushing==-1)
	life.tired=true
	for i in 6: assert(touch.playful(rig,[rig.point("RShin"),Vector3.INF],.05,true)=="")
	life.tired=false
	for long_skirt in [false,true]:
		touch.long_skirt=long_skirt
		var center:Vector3=rig.point("LThigh").lerp(rig.point("LShin"),.62 if long_skirt else .29)
		var point:=center+Vector3(0,0,.15)
		assert(touch.zone(rig,center)!="hem" and touch.zone(rig,point)=="hem")
		for i in 6: touch.playful(rig,lost,.05,true)
		for i in 160:
			assert(touch.playful(rig,[point,point],.05,true)==("hem" if i==3 else ""))
		for i in 6: touch.playful(rig,lost,.05,true)
		life.asleep=true
		for i in 6: assert(touch.playful(rig,[point,point],.05,true)=="")
		life.asleep=false
	print("CONTACTS_OK")
