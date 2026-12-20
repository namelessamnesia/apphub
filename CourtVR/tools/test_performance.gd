extends SceneTree

func _initialize():
	recovery_check()
	var perf=preload("res://QuestPerformance.gd").new()
	perf.balanced=true
	assert(not perf.adapt(55.,5))
	assert(not perf.adapt(72.,0))
	assert(not perf.adapt(69.,0))
	assert(perf.adapt(71.,3) and perf.boosted)
	for i in 11: assert(not perf.adapt(72.,0))
	assert(perf.adapt(72.,0) and not perf.boosted)
	perf.balanced=false
	for i in 5: assert(not perf.adapt(45.,12))
	perf.record_window(0,1.,72,0)
	perf.record_window(1,1.,60,3)
	assert("72.0" in perf.summary(0) and "60.0" in perf.summary(1))
	perf.balanced=true
	assert(perf.summary(0)=="")
	perf.panel=Label3D.new()
	perf.measure(0,1,true)
	perf.measure(0,2999999,true)
	assert(perf.started==0 and perf.summary(0)=="")
	perf.measure(0,3000001,true)
	for i in range(1,73): perf.measure(0,3000001+roundi(i*1000000./72.),true)
	assert(perf.stats["0Balanced"].frames==72 and perf.stats["0Balanced"].slow==0)
	perf.measure(0,4500000,true)
	perf.measure(0,4600000,false)
	perf.measure(0,90000000,true)
	assert(perf.started==0 and perf.stats["0Balanced"].seconds==1.)
	perf.measure(0,93000000,true)
	perf.measure(0,94000000,true)
	assert(perf.stats["0Balanced"].slow==1 and perf.stats["0Balanced"].min_fps==1.)
	perf.measure(1,94100000,true)
	assert(perf.started==0 and perf.summary(1)=="")
	perf.panel.free()
	var guides=preload("res://GuideDynamics.gd").new()
	guides.reduced=true
	for i in 144:
		guides.tick(1./72.,i==0,Vector3.RIGHT*4.,Vector3.FORWARD*6.,1.,false)
		assert(guides.accumulated<.024)
		for x in guides.offset: assert(x.is_finite() and x.length()<=.02901)
	assert(guides.offset[-1].length()>.002)
	guides.reduced=false
	guides.tick(1./72.,false,Vector3.ZERO,Vector3.ZERO,0.,true)
	assert(guides.accumulated==0.)
	for x in guides.offset: assert(x.length()<.00401)
	print("PERFORMANCE_OK")
	quit()

func recovery_check():
	for hz in [36,72,90]:
		var motion=preload("res://BlancheRecovery.gd").new()
		var force:=Vector3(.84,.05,.3)
		var dt:float=1./hz
		for i in 45*hz:
			motion.tick(dt,fposmod(i*dt/3.,1.),force,Vector3.ZERO,.72,false)
		assert(motion.left.x>.62 and motion.right==Vector3.ZERO)
		assert(motion.wind>.73 and motion.warmth>.54)
		assert(motion.contract(force,motion.left,10.).x>force.x)
		var before:float=motion.cycle
		var loaded:float=motion.period
		motion.tick(dt,-1.,Vector3.ZERO,Vector3.ZERO,0.,false)
		assert(fposmod(motion.cycle-before,1.)<.015)
		for i in 30*hz: motion.tick(dt,-1.,Vector3.ZERO,Vector3.ZERO,0.,false)
		assert(motion.wind<.06 and motion.period>loaded+.9)
		assert(motion.left.x<.2 and motion.warmth>motion.wind)
		for i in 20*hz: motion.tick(dt,.5,force,force,.8,true)
		assert(motion.wind<.01 and motion.cycle==.5)
	print("RECOVERY_OK")
