extends SceneTree

func _initialize():
	call_deferred("run")

func run():
	var rig=preload("res://TrainerRig.gd").new()
	root.add_child(rig)
	assert(rig.setup(false,true))
	var audio=preload("res://MotionAudio.gd").new()
	root.add_child(audio)
	for demo in [94,2,0,8,5]:
		for hz in [36,72,90]:
			audio.silence()
			audio.events=[0,0,0,0]
			var duration := 2.4 if demo==2 else 3.
			var frames := roundi(hz*duration)
			var dt: float=1./hz
			var lo:=1.
			var hi:=0.
			for j in range(frames+1):
				rig.apply_pose(demo,float(j)/frames,0,dt)
				assert(rig.validate_pose())
				audio.follow(rig,demo,2,6,dt)
				lo=minf(lo,audio.last_gap)
				hi=maxf(hi,audio.last_gap)
			if demo==94: assert(audio.events==[2,1,2,2])
			if demo==2: assert(audio.events[0]==2)
			if demo==8: assert(audio.events==[0,0,0,0])
			print(demo," ",hz," ",audio.events," ",lo," ",hi)
			audio.silence()
			for voice in audio.voices: assert(not voice.playing)
	await create_timer(.35).timeout
	quit()
