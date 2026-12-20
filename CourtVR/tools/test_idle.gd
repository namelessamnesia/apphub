extends SceneTree
const Idle=preload("res://BlancheIdle.gd")
const VIEW=Vector3(.34,1.57,.84)

func _initialize():
	call_deferred("run")

func wave(idle,closed:bool):
	for x in [.23,.4,.22]:
		idle.observe(VIEW,true,[Vector3(x,1.58,.55),Vector3.INF],[closed,false],.05)

func run():
	var rig=preload("res://TrainerRig.gd").new()
	root.add_child(rig)
	assert(rig.setup())
	var life=rig.motion.life
	var posture=life.posture
	var idle=posture.idle
	var peak:=0.
	for hz in [36,72,90]:
		var dt:float=1./hz
		for mode in [0,1,2]:
			life.home_pose=mode
			posture.pose(rig,life,dt)
			for action in [Idle.HAIR,Idle.COLLAR,Idle.HIP,Idle.WAVE]:
				if action==Idle.HIP and mode!=0: continue
				for s in [-1.,1.]:
					var key:="LHand" if s>0 else "RHand"
					var last:Vector3=rig.point(key)
					idle.begin(action,s)
					for frame in 4*hz:
						posture.pose(rig,life,dt)
						var hand:Vector3=rig.point(key)
						peak=maxf(peak,last.distance_to(hand)/dt)
						last=hand
						assert(hand.is_finite() and hand.distance_to(rig.point("Head"))>.092)
						if idle.amount>.99:
							assert(hand.distance_to(idle.goal(rig))<.025,str([mode,action,hand,idle.goal(rig)]))
						if mode==0:
							for foot in ["LFoot","RFoot"]:
								assert(rig.point(foot).distance_to(rig.rest_point(foot))<.002)
					assert(idle.kind==Idle.NONE)
	assert(peak<4.,str(peak))
	life.home_pose=0
	posture.advance(life,.01)
	idle.cooldown=0.
	# Walking with a raised hand, a single stroke and a lost sample are not waves.
	for x in [.0,.18,.0]:
		idle.observe(VIEW+Vector3.RIGHT*x,true,[Vector3(.25+x,1.58,.55),Vector3.INF],[false,false],.05)
		assert(idle.wave_side==0.)
	idle.observe(VIEW,true,[Vector3(.46,1.58,.55),Vector3.INF],[false,false],.05)
	assert(idle.wave_side==0.)
	idle.observe(VIEW,true,[Vector3.INF,Vector3.INF],[false,false],.05)
	idle.observe(VIEW,true,[Vector3(.23,1.58,.55),Vector3.INF],[false,false],.05)
	assert(idle.wave_side==0.)
	wave(idle,true)
	assert(idle.wave_side==0.)
	wave(idle,false)
	posture.advance(life,.05)
	assert(idle.kind==Idle.WAVE and idle.facing>0.)
	for step in 16: posture.advance(life,.05)
	assert(idle.amount>.99)
	life.occupied=true
	for step in 10: posture.advance(life,.05)
	assert(idle.kind==Idle.NONE)
	wave(idle,false)
	assert(idle.wave_side==0.)
	life.occupied=false
	idle.delay=0.
	posture.advance(life,.05)
	assert(idle.kind in [Idle.HAIR,Idle.COLLAR,Idle.HIP,Idle.NECK,Idle.CHIN,Idle.KISS,Idle.TEMPLE,Idle.HAIR_UP])
	life.speaking=true
	for step in 10: posture.advance(life,.05)
	assert(idle.kind==Idle.NONE)
	life.speaking=false
	for state in ["reading","asleep","occupied"]:
		life.set(state,true)
		idle.delay=0.
		posture.advance(life,.05)
		assert(idle.kind==Idle.NONE)
		life.set(state,false)
	print("IDLE_OK peak ",peak)
	quit()
