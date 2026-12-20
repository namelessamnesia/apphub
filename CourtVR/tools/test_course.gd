extends SceneTree
const S=preload("res://WorkoutSession.gd")
const History=preload("res://WeekHistory.gd")
func _initialize():
	var file="user://course_%d.cfg"%Time.get_ticks_usec()
	var h=History.new(file)
	var session=S.new()
	var done:=0
	var rest:=0
	var exercises:=0
	for i in range(84):
		var id:=S.course_id(i)
		if i%7 not in [0,2,4]:
			assert(id==-1)
			rest+=1
			continue
		assert(S.calendar_day(id)==i and id==15+done)
		assert(h.next_course_day()==i)
		assert(h.last_date(id)=="")
		var length:int=S.plan_for(id)[1].size()
		for p in range(length):
			h=History.new(file)
			h.start_day(session,id)
			assert(session.position==p and session.day==id)
			assert(session.item().demo>=0)
			var before=session.exercise
			session.toggle()
			session.tick(10000.)
			h.log_exercise(session,before,"Бланш")
			exercises+=1
			assert(not h.save_failed)
		done+=1
		assert(h.course_completed()==done and h.checkpoint(id)==0)
		assert(h.last_date(0)=="")
	assert(h.next_course_day()==83 and done==36 and rest==48)
	assert(h.results().size()==exercises and h.total("plans")==36)
	DirAccess.remove_absolute(ProjectSettings.globalize_path(file))
	print("COURSE_OK ",done," workouts, ",rest," rest days, ",exercises," exercises")
	quit()
