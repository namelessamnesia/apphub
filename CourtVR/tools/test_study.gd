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
	for i in 60:
		study.select(rig,i)
		var lowest:=2.
		for frame in 45:
			assert(study.tick(rig,.05)!="")
			for key in rig.bones:
				var p:Vector3=rig.point(key)
				assert(p.is_finite())
				if not ("Pony" in key): lowest=minf(lowest,p.y)
		assert(lowest>-.01, str(i)+" below ground "+str(lowest))
	study.close(rig)
	life.tired=true
	life.sleep_clock=life.next_yawn+1.5
	life.drowsiness(.01,false)
	assert(life.yawn>.9 and life.stretch>.9)
	life.speaking=true
	life.drowsiness(.5,false)
	assert(life.yawn==0. and life.stretch==0.)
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
		if item.demo in range(89,94): continue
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
	assert(count==281)
	voice.free()
	print("LESSONS_OK ",count)
