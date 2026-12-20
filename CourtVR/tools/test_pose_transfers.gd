extends SceneTree

# Exercise actual blends, including waypoints, not just the routing table.
func _initialize():
	call_deferred("run")

func run():
	var rig=preload("res://TrainerRig.gd").new()
	root.add_child(rig)
	if not rig.setup():
		quit(1)
		return
	rig.motion.life.home_pose=0
	var study=rig.motion.life.study
	var previous:={}
	var peak:=0.
	for id in 210:
		study.select(rig,id)
		var frames:=0
		while not study.settled() or frames==0:
			study.tick(rig,1./24.)
			frames+=1
			if frames>900:
				push_error("Stalled entering pose %d"%(id+1))
				quit(1)
				return
			for side in ["L","R"]:
				for bone in ["Forearm","Hand","Shin","Foot"]:
					var key:String=side+bone
					var p:Vector3=rig.point(key)
					var step:=p.distance_to(previous.get(key,p))
					if not p.is_finite() or step>.25:
						push_error("Discontinuity entering pose %d, %s, %f m"%[id+1,key,step])
						quit(1)
						return
					previous[key]=p
					peak=maxf(step,peak)
	print("TRANSFERS_OK max local step at 24 Hz ",peak)
	quit()
