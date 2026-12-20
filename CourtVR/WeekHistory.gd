extends RefCounted
const Store=preload("res://SafeConfig.gd")

const Session = preload("res://WorkoutSession.gd")
var _file: String
var _dates := ConfigFile.new()
var save_failed := false

func _init(path: String = "user://week_history.cfg"):
	_file = path
	Store.restore(_dates,path)

func last_date(day: int) -> String:
	var value = _dates.get_value("days", str(day), "")
	if value is String and value.length() == 10 and value.match("????-??-??") and value.replace("-", "").is_valid_int():
		return value
	return ""

func checkpoint(day: int) -> int:
	var value = _dates.get_value("progress", str(day), 0)
	if value is int and value > 0 and value < Session.plan_for(day)[1].size():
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

func results() -> Array:
	var rows = _dates.get_value("journal","rows",[])
	return rows if rows is Array else []

func sound_on() -> bool:
	return _dates.get_value("settings","sound",true) == true

func movement_on() -> bool:
	return _dates.get_value("settings","movement",true)==true

func toggle_movement():
	_dates.set_value("settings","movement",not movement_on())
	save_failed = Store.write(_dates,_file) != OK

func toggle_sound():
	_dates.set_value("settings","sound",not sound_on())
	save_failed = Store.write(_dates,_file) != OK

func log_exercise(session: Session, exercise: int, coach: String):
	var item: Dictionary = Session.CATALOG[exercise]
	var rows := results()
	var sets := mini(2,int(item.sets)) if session.program else int(item.sets)
	var sides := 2 if item.side else 1
	var reps := int(item.lo)*sets*sides-session.last_saved if item.metric=="REPS" else 0
	var title: String = Session.plan_name(session.day) if session.day>=0 else ("Стоя" if session.standing else "Всё тело") if session.program else "Свободная"
	rows.push_front([Time.get_datetime_string_from_system(false,true).left(16),coach,title,item.name,sets,sides,reps,roundi(session.last_work_seconds),session.finished and session.total_finished==session.plan.size() and session.program,session.last_real])
	if rows.size()>500: rows.resize(500)
	_dates.set_value("journal","tracked",total("tracked")+session.last_real)
	_dates.set_value("journal","rows",rows)
	_dates.set_value("journal","seconds",total("seconds")+roundi(session.last_work_seconds))
	_dates.set_value("journal","reps",total("reps")+reps)
	_dates.set_value("journal","plans",total("plans")+int(rows[0][8]))
	if session.day<0 or session.total_finished!=(session.plan.size() if session.finished else session.position):
		save_failed = Store.write(_dates,_file) != OK
	else:
		record(session)

func total(key: String) -> int:
	return int(_dates.get_value("journal",key,0))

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
	save_failed = Store.write(_dates,_file) != OK
	if save_failed:
		_dates.set_value("days", key, date)
		_dates.set_value("progress", key, previous)
	return not save_failed

func last_day()->int:
	return clampi(int(_dates.get_value("menu","day",0)),0,6)

func remember_day(day:int):
	_dates.set_value("menu","day",clampi(day,0,6))
	save_failed=Store.write(_dates,_file)!=OK

func course_completed()->int:
	var count:=0
	for id in range(Session.COURSE_START,Session.COURSE_START+Session.COURSE_COUNT):
		if not last_date(id).is_empty(): count+=1
	return count

func next_course_day()->int:
	var first:=-1
	for id in range(Session.COURSE_START,Session.COURSE_START+Session.COURSE_COUNT):
		if checkpoint(id)>0: return Session.calendar_day(id)
		if first<0 and last_date(id).is_empty(): first=Session.calendar_day(id)
	return first if first>=0 else Session.CALENDAR-1

func voice_on()->bool:
	return _dates.get_value("settings","voice",true)==true

func toggle_voice():
	_dates.set_value("settings","voice",not voice_on())
	save_failed=Store.write(_dates,_file)!=OK

func hands_on()->bool:
	return _dates.get_value("settings","hands",false)==true

func toggle_hands():
	_dates.set_value("settings","hands",not hands_on())
	save_failed=Store.write(_dates,_file)!=OK

const OPTIONS=["count","adapt","pace","music"]
func option(i:int)->bool:
	return _dates.get_value("settings",OPTIONS[i],false)==true

func flip(i:int):
	_dates.set_value("settings",OPTIONS[i],not option(i))
	save_failed=Store.write(_dates,_file)!=OK

# Use local civil dates, including today. Old rows predate sensor counts.
func week_summary(today:String)->String:
	var start:=Time.get_unix_time_from_datetime_string(today)
	var seconds:=0
	var counted:=0
	var days:={}
	for row in results():
		if not row is Array or row.size()<8 or not row[0] is String: continue
		var date:String=row[0].left(10)
		if not date.match("????-??-??") or not date.replace("-","").is_valid_int(): continue
		var gap:=start-Time.get_unix_time_from_datetime_string(date)
		if gap<0 or gap>=7*86400: continue
		days[date]=true
		seconds+=int(row[7])
		if row.size()>9: counted+=int(row[9])
	return "7 дней · дней занятий %d · %d мин · по шлему %d повт."%[days.size(),seconds/60,counted]
