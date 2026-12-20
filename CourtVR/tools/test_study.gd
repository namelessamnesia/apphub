extends SceneTree

func _initialize():
	call_deferred("run")

func run():
	var rig=preload("res://TrainerRig.gd").new()
	root.add_child(rig)
	assert(rig.setup())
	var life=rig.motion.life
	life.home_pose=0
	var study=life.study
	for i in 120:
		study.select(rig,i)
		for step in 450:
			if study.settled(): break
			study.tick(rig,.05)
		assert(study.settled(),str(i))
		var lowest:=2.
		for frame in (130 if i>=70 else 94 if i>=60 else 45):
			assert(study.tick(rig,.05)!="")
			if i>=110:
				assert(study.exercise_id()==-1 and not study.on_floor())
				assert(rig.motion.breath_phase<0.)
				for toe in rig.toe_targets:
					assert(rig.point(toe).distance_to(rig.toe_targets[toe])<.002)
			for key in rig.bones:
				var p:Vector3=rig.point(key)
				assert(p.is_finite())
				if i in range(60,70) and key in ["LToe","RToe"] and not (i==65 and key=="RToe"):
					assert(absf(p.y-rig.rest_point(key).y)<.002)
				if not ("Pony" in key): lowest=minf(lowest,p.y)
		assert(lowest>-.01, str(i)+" below ground "+str(lowest))
	study.close(rig)
	for step in 450:
		if study.index<0: break
		study.tick(rig,.05)
	assert(study.index<0)
	life.tired=true
	life.sleep_clock=life.next_yawn+1.5
	life.drowsiness(.01,false)
	assert(life.yawn>.9 and life.stretch>.9)
	life.speaking=true
	life.drowsiness(.5,false)
	assert(life.yawn==0. and life.stretch==0.)
	test_gaze()
	test_lessons(life)
	print("STUDY_OK")
	quit()

func test_lessons(life):
	var lesson=preload("res://BlancheLesson.gd").new()
	var voice=preload("res://BlancheVoice.gd").new()
	var count:=0
	life.speaking=false
	life.home_pose=-1
	for item in preload("res://WorkoutCatalog.gd").ITEMS:
		lesson.reset()
		for i in item.steps.size():
			lesson.advance(.01,item,voice,life,false)
			assert(lesson.step==i and lesson.caption!="" and life.face_cues.current>=0)
			assert(lesson.phase>=0. and lesson.phase<=1.)
			if "--bank" in OS.get_cmdline_user_args():
				assert(ResourceLoader.exists("res://voice/home/tech_%d_%d.wav"%[item.demo,i]))
			lesson.advance(lesson.length,item,voice,life,false)
			count+=1
		lesson.advance(.01,item,voice,life,false)
		assert(lesson.finished and lesson.phase==0.)
	assert(count==296)
	voice.free()
	print("LESSONS_OK ",count)

func test_gaze():
	for hz in [36,72,90,120]:
		var gaze=preload("res://BlancheGaze.gd").new()
		var dt:=1./float(hz)
		var target:=Vector2(.27,.07)
		var first:Vector2=gaze.sample(target,1.,dt,false,false,false,false)
		assert(first.x>0. and first.x<target.x and gaze.head_delay>0.)
		for frame in hz:
			gaze.sample(target,1.,dt,false,false,false,false)
		assert(gaze.focus.distance_to(target)<.001 and gaze.head_delay==0.)
		var far:float=gaze.convergence
		for frame in hz:
			gaze.sample(Vector2.ZERO,.45,dt,true,false,false,false)
		assert(gaze.convergence>far and gaze.convergence<=.044)
		for frame in hz:
			gaze.sample(target,3.,dt,false,false,false,true)
		assert(gaze.focus.length()<.001)
	print("GAZE_OK")
