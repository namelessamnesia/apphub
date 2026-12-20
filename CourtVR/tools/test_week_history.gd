extends SceneTree

const Session = preload("res://WorkoutSession.gd")
const History = preload("res://WeekHistory.gd")

func _initialize():
	var path := "user://test_week_%d.cfg" % Time.get_ticks_usec()
	var session := Session.new()
	var history := History.new(path)
	session.choose(0)
	session.toggle()
	session.tick(10000.)
	assert(not history.record(session))
	for day in range(7):
		session.begin_day(day)
		assert(history.last_date(day).is_empty())
		session.next()
		while not session.finished:
			session.toggle()
			session.tick(10000.)
		assert(not history.record(session))
		session.begin_day(day)
		session.toggle()
		session.tick(10000.)
		assert(history.record(session))
		session.next()
		session.toggle()
		session.tick(10000.)
		assert(not history.record(session))
		history = History.new(path)
		assert(history.checkpoint(day) == 1)
		history.start_day(session, day, true)
		assert(session.position == 0 and History.new(path).checkpoint(day) == 0)
		for i in range(session.plan.size()):
			history = History.new(path)
			history.start_day(session, day)
			assert(session.position == i and session.total_finished == i)
			assert(session.paused and session.exercise == session.plan[i])
			session.toggle()
			session.tick(10000.)
			assert(history.record(session))
		assert(session.finished and history.checkpoint(day) == 0)
		history = History.new(path)
		for saved in range(day+1):
			assert(history.last_date(saved) == Time.get_date_string_from_system())
		session.toggle()
		assert(not history.record(session))
	DirAccess.remove_absolute(ProjectSettings.globalize_path(path))
	history._dates.set_value("journal","rows",[
		["2026-12-31 15:34","","","",1,1,2,60,false,2],
		["2026-12-26 10:20","","","",1,1,0,60],
		["2026-12-25 10:20","","","",1,1,10,120,false,10],
		["2027-01-02 11:20","","","",1,1,3,120,false,3]])
	assert(history.week_summary("2027-01-01")=="7 дней · дней занятий 2 · 2 мин · по шлему 2 повт.")
	print("WEEK_HISTORY_OK")
	quit()
