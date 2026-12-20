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

func record(session: Session) -> bool:
	if session.day < 0 or not session.finished or session.total_finished != session.plan.size():
		return false
	var previous := last_date(session.day)
	_dates.set_value("days", str(session.day), Time.get_date_string_from_system())
	save_failed = _dates.save(_file) != OK
	if save_failed:
		_dates.set_value("days", str(session.day), previous)
	return not save_failed
