extends SceneTree
const Session=preload("res://WorkoutSession.gd")
func _initialize():
	for id in [0,1]:
		var s:=Session.new()
		s.choose(id)
		s.paused=false
		for i in 144:
			s.observe(1.6+.003*sin(i),1./72.,true,true,true)
			s.tick(1./72.)
		assert(s.repeats==0)
		for j in 12:
			for i in 300:
				var y:=1.6+(-.26 if id==0 else .065)*(.5-.5*cos(TAU*i/300.))
				s.observe(y,1./72.,true,true,true)
				s.tick(1./72.)
		assert(s.real_reps==12 and s.sets==1 and s.rest>float(s.item().rest))
		assert(s.target()==10)
		s.choose(id)
		s.paused=false
		s.observe(INF,.01,false,false,false)
		s.tick(s.period()+.1)
		assert(s.repeats==1 and s.real_reps==0)
		s.choose(id)
		s.paused=false
		for flags in 8:
			var count:=bool(flags&1)
			var adapt:=bool(flags&2)
			var pace:=bool(flags&4)
			s.sensor.cadence=4.5
			s.observe(1.6,.01,count,adapt,pace)
			assert(s.measured==count and s.ease==adapt and (s.advice!="")==pace)
			assert(s.sensor.baseline==0. if flags==0 else s.sensor.baseline>0.)
		s.finish_side()
		assert(s.reduction==2)
		s.tick(4.)
		s.configure_tracking(true,false,true)
		assert(s.target()==int(s.item().lo) and is_equal_approx(s.rest,float(s.item().rest)-4.))
		assert(not s.ease and s.advice!="")
		s.configure_tracking(true,false,false)
		assert(s.advice=="" and s.measured)
	var path:="user://sensor_%d.cfg"%Time.get_ticks_usec()
	var history=preload("res://WeekHistory.gd").new(path)
	for i in 3:
		assert(not history.option(i))
		history.flip(i)
	history.flip(1)
	var loaded=preload("res://WeekHistory.gd").new(path)
	assert(loaded.option(0) and not loaded.option(1) and loaded.option(2))
	var empty:=FileAccess.open(path,FileAccess.WRITE)
	empty.close()
	var recovered=preload("res://WeekHistory.gd").new(path)
	assert(recovered.option(0) and recovered.option(1) and recovered.option(2))
	for suffix in ["",".bak"]: DirAccess.remove_absolute(ProjectSettings.globalize_path(path+suffix))
	for device in XRServer.get_trackers(XRServer.TRACKER_HEAD).values():
		if device is XRPositionalTracker: print(device.name)
	var tracker:=XRServer.get_tracker(&"/user/head") as XRPositionalTracker
	var hp:=tracker.get_pose(&"default") if tracker else null
	if hp and hp.has_tracking_data: print(hp.tracking_confidence!=XRPose.XR_TRACKING_CONFIDENCE_NONE)
	print("SENSOR_OK")
	quit()
