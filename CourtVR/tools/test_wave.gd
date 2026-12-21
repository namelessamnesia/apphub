extends SceneTree
func _initialize():
	call_deferred("run")

func run():
	seed(27)
	var r=preload("res://TrainerRig.gd").new()
	root.add_child(r)
	assert(r.setup())
	var life=r.motion.life
	life.home_pose=0
	var posture=life.posture
	var idle=posture.idle
	assert(posture.wave.chains.size()==2)
	var dt:=1./72.
	for side in ["L","R"]:
		var s:=1. if side=="L" else -1.
		for cancel in [false,true]:
			life.touch.active=false
			life.mood=.6
			idle.cooldown=0.
			r.apply_pose(0,0.,0,dt)
			for x in [.2,.39,.18]:
				idle.observe(Vector3(0,1.6,1.5),true,[Vector3(s*x,1.6,1.1),Vector3.INF],[false,false],dt)
			assert(idle.wave_side==s)
			var peak:=0.
			var height:=0.
			var last:Vector3=r.point(side+"Hand")
			for k in 190:
				if cancel and k==80: life.touch.active=true
				r.apply_pose(0,0.,0,dt)
				if k==0: assert(idle.kind==idle.WAVE)
				if k>=54 and k<80:
					var elbow:Vector3=r.point(side+"Forearm")
					var fore:Vector3=(r.point(side+"Hand")-elbow).normalized()
					var palm:Basis=r.skeleton.get_bone_global_pose(r.bones[side+"Hand"]).basis
					assert(fore.angle_to(palm*Vector3(.19*s,-.98,0))<.30)
					assert(fore.y>.8 and absf(fore.x)<.48)
					assert((palm*Vector3(-s,0,0)).z>.78)
					assert(absf(r.point(side+"Hand").x)<.46)
				var hand:Vector3=r.point(side+"Hand")
				peak=maxf(peak,last.distance_to(hand))
				last=hand
				height=maxf(height,hand.y)
				for foot in ["LFoot","RFoot"]:
					assert(r.point(foot).distance_to(r.rest_point(foot))<.001)
				assert(r.validate_pose())
			print(side," cancel=",cancel," step=",peak," height=",height)
			assert(idle.kind==idle.NONE and height>1.40 and peak<.055)
	life.touch.active=false
	for mode in [-1,1,3]:
		life.home_pose=0
		r.apply_pose(0,0.,0,dt)
		idle.begin(idle.WAVE,-1.)
		for k in 70: r.apply_pose(0,0.,0,dt)
		assert(idle.amount>.99)
		var before:Vector3=r.point("RHand")
		life.home_pose=mode
		r.apply_pose(0,0.,0,dt)
		assert(idle.kind==idle.NONE)
		if mode==-1:
			assert(before.distance_to(r.point("RHand"))<.05)
			for k in 36: r.apply_pose(0,0.,0,dt)
			assert(r.blend_from.is_empty())
		life.home_pose=0
		r.apply_pose(0,0.,0,dt)
		assert(idle.kind==idle.NONE and r.validate_pose())
	for enabled in [false,true]:
		posture.wave.enabled=enabled
		if enabled: posture.wave.chains.clear()
		idle.begin(idle.WAVE,1.)
		var high:=0.
		for k in 190:
			r.apply_pose(0,0.,0,dt)
			high=maxf(high,r.point("LHand").y)
		assert(high>1.4 and idle.kind==idle.NONE)
	print("WAVE_OK")
	quit()
