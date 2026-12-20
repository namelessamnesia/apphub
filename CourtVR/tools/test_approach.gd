extends SceneTree
const Approach=preload("res://BlancheApproach.gd")
const Touch=preload("res://BlancheTouch.gd")
const VIEW=Vector3(0.,1.59,.76)
func _initialize():
	call_deferred("run")

func run():
	var rig=preload("res://TrainerRig.gd").new()
	root.add_child(rig)
	assert(rig.setup())
	var life=rig.motion.life
	life.home_pose=0
	var posture=life.posture
	var drift:=0.
	for hz in [36,72,90]:
		var dt:float=1./hz
		var a=Approach.new()
		posture.approach=a
		for i in hz: a.step(VIEW,dt,false,false,true)
		assert(a.distance==0.)
		a.invite()
		for frame in 3*hz:
			var accepted:bool=frame<1.5*hz
			var cancel:bool=a.step(VIEW-Vector3.BACK*a.distance,dt,accepted,false,true)
			assert(not cancel)
			rig.position.z=a.distance
			posture.pose(rig,life,dt)
			for key in ["LFoot","RFoot"]:
				var p:Vector3=rig.transform*rig.point(key)
				var s:=1. if key=="LFoot" else -1.
				var expected:Vector3=rig.rest_point(key)+a.foot(s)+rig.position
				drift=maxf(drift,p.distance_to(expected))
				assert(rig.point(key.left(1)+"Toe").y>.0)
			if frame==floori(hz*1.3): assert(is_equal_approx(a.distance,.25))
		assert(a.distance==0.)
		a.invite()
		for frame in hz: a.step(VIEW-Vector3.BACK*a.distance,dt,true,false,true)
		assert(a.step(VIEW+Vector3.BACK*.24,dt,true,false,true))
		var before:float=a.distance
		a.step(VIEW,dt,false,true,true)
		assert(a.distance==before)
		for frame in hz*2: a.step(VIEW,dt,false,false,true)
		assert(a.distance==0.)
		a.invite()
		assert(a.step(VIEW,dt,true,false,false))
		assert(a.distance==0.)
		a.invite()
		for frame in hz*2: a.step(VIEW-Vector3.BACK*a.distance,dt,true,false,true)
		var hug=Touch.new()
		var palms:=[rig.point("LUpperArm"),rig.point("RUpperArm")]
		for frame in hz: hug.update(rig,dt,palms,[false,false],VIEW-Vector3.BACK*a.distance)
		assert(hug.hugging)
		for frame in hz: a.step(VIEW-Vector3.BACK*a.distance,dt,false,hug.hugging,true)
		assert(is_equal_approx(a.distance,.25))
		hug.update(rig,dt,[Vector3.INF,Vector3.INF],[false,false],VIEW)
		assert(not hug.hugging)
		for frame in hz*2: a.step(VIEW,dt,false,hug.hugging,true)
		assert(a.distance==0.)
		for j in 2:
			var p:=Vector3(.2 if j==0 else -.2,1.14,.33)
			var points:=[p,Vector3.INF]
			for frame in hz: a.offer(rig,VIEW,points,[false,false],true,-.5,dt)
			assert(a.weight==0.)
			for frame in 2*hz:
				a.offer(rig,VIEW,points,[false,false],true,.35,dt)
				posture.pose(rig,life,dt)
			assert(a.weight==1. and a.hand==j)
			var touch=Touch.new()
			touch.update(rig,dt,points,[false,false],VIEW)
			assert(not touch.active)
			touch.update(rig,dt,points,[true,false],VIEW)
			assert(touch.owner[j]==0)
			for frame in hz: a.offer(rig,VIEW,[Vector3.INF,Vector3.INF],[false,false],true,.35,dt)
			assert(a.weight==0.)
	assert(drift<.002,str(drift))
	print("APPROACH_OK drift ",drift)
	quit()
