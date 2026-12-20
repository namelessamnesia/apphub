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
		while not session.finished:
			assert(not history.record(session))
			session.toggle()
			session.tick(10000.)
		assert(history.record(session))
		history = History.new(path)
		for saved in range(day+1):
			assert(history.last_date(saved) == Time.get_date_string_from_system())
		session.toggle()
		assert(not history.record(session))
	DirAccess.remove_absolute(ProjectSettings.globalize_path(path))
	print("WEEK_HISTORY_OK")
	quit()
