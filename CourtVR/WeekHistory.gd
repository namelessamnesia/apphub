extends RefCounted

const Session = preload("res://WorkoutSession.gd")
var _file: String
var _dates := ConfigFile.new()
var save_failed := false

func _init(path: String = "user://week_history.cfg"):
	_file = path
	if FileAccess.file_exists(path) and _dates.load(path) != OK:
		_dates.clear()

func last_date(day: int) -> String:
	var value = _dates.get_value("days", str(day), "")
	if value is String and value.length() == 10 and value.match("????-??-??") and value.replace("-", "").is_valid_int():
		return value
	return ""

func checkpoint(day: int) -> int:
	var value = _dates.get_value("progress", str(day), 0)
	if value is int and value > 0 and value < Session.DAYS[day][1].size():
		return value
	return 0

func start_day(session: Session, day: int, restart: bool = false):
	session.begin_day(day)
	var position := checkpoint(day)
	if position == 0: return
	if restart:
		_store(day, 0, false)
		return
	session.position = position
	session.total_finished = position
	session.exercise = session.plan[position]
	session.reset_exercise()

func record(session: Session) -> bool:
	if session.day < 0 or session.total_finished == 0:
		return false
	if session.finished:
		if session.total_finished != session.plan.size(): return false
		return _store(session.day, 0, true)
	# Only credit an unbroken sequence. After a skip, keep the first missed exercise.
	if session.position != session.total_finished: return false
	return _store(session.day, session.position, false)

func _store(day: int, position: int, complete: bool) -> bool:
	var key := str(day)
	var previous := checkpoint(day)
	var date := last_date(day)
	_dates.set_value("progress", key, position)
	if complete:
		_dates.set_value("days", key, Time.get_date_string_from_system())
	save_failed = _dates.save(_file) != OK
	if save_failed:
		_dates.set_value("days", key, date)
		_dates.set_value("progress", key, previous)
	return not save_failed
