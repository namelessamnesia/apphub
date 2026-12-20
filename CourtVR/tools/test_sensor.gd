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
	for device in XRServer.get_trackers(XRServer.TRACKER_HEAD).values():
		if device is XRPositionalTracker: print(device.name)
	var tracker:=XRServer.get_tracker(&"/user/head") as XRPositionalTracker
	var hp:=tracker.get_pose(&"default") if tracker else null
	if hp and hp.has_tracking_data: print(hp.tracking_confidence!=XRPose.XR_TRACKING_CONFIDENCE_NONE)
	print("SENSOR_OK")
	quit()
