extends RefCounted

const CATALOG = preload("res://WorkoutCatalog.gd").ITEMS
# A short introductory session; catalog values are retained in individual mode.
const INTRO = [2,3,4,0,5,6,9,8,1,10]
const STANDING = [2,3,4,0,1,10,14]
const DAYS = [
	["Ноги и баланс", [2,4,0,1,82,10]],
	["Плечи и спина", [3,11,16,12,6,18,14]],
	["Подвижность", [2,4,17,25,13]],
	["Ноги и таз", [2,4,5,83,9,81,13]],
	["Корпус", [3,17,15,8,28,23,13]],
	["Всё тело", [2,3,0,7,25,62,14]],
	["Восстановление", [2,11,10,14,17,87,13]],
	["Утренняя разминка", [2,3,4,11,10,14]],
	["Короткая стоя", [2,0,1,14]],
	["Баланс стоя", [2,4,82,83,1,10]],
	["Сила ног", [2,4,0,5,1,9,13]],
	["Спина и осанка", [3,11,17,25,18,62,13]],
	["Упор и руки", [3,11,16,12,6,8,87,14]],
	["Стабильность корпуса", [2,4,17,15,25,9,23,13]],
	["Йога сидя", [89,90,91,92,93]]
]
# Stable keys 0..14 are the original free plans. Course history uses 15..50.
const COURSE_START=15
const WEEKS=12
const COURSE_COUNT=WEEKS*3
const CALENDAR=WEEKS*7
const THEMES=["Грудь и плечи","Спина и лопатки","Ноги и баланс"]
# Bodyweight demonstrator variants. Every fourth week has a shorter sequence.
const ROTATION=[
	[[3,11,16,6,15,86],[3,18,61,25,85],[2,4,0,1,82,88]],
	[[3,11,12,6,8,87],[2,18,61,62,15,84],[2,4,0,5,9,88]],
	[[3,11,16,6,8,25,86],[3,17,18,61,25,62,85],[2,4,5,0,9,1,88]],
	[[3,11,12,14],[3,18,25,84],[2,4,1,10]]
]

static func course_id(calendar_index:int)->int:
	var slot:=[0,2,4].find(calendar_index%7)
	return -1 if slot<0 else COURSE_START+3*int(calendar_index/7)+slot

static func calendar_day(id:int)->int:
	var slot:=id-COURSE_START
	return int(slot/3)*7+2*(slot%3)

static func plan_for(id:int)->Array:
	if id<COURSE_START: return DAYS[id]
	var slot:=id-COURSE_START
	var week:=int(slot/3)
	var focus:=slot%3
	return [THEMES[focus],ROTATION[week%4][focus]]

static func plan_name(id:int)->String:
	if id<COURSE_START: return DAYS[id][0]
	return "День %d · %s"%[calendar_day(id)+1,plan_for(id)[0]]

static func next_training(index:int)->int:
	for i in range(index+1,CALENDAR):
		if course_id(i)>=0: return i
	return -1

const FLOOR_IDS = [6,7,8,9,12,13,15,16,17,18,23,24,25,28,42,62,81,87,19,20,21,22,26,27,32,38,39,40,41,43,44,45,46,47,57,59,61,84,86,88]
static func seated(id: int) -> bool:
	return id>=89 and id<=93

const YOGA_PLAN = 14
var work_seconds := 0.0
var last_work_seconds := 0.0

func breathing_phase() -> float:
	var id: int = item().demo
	if id in [1,9,15,18,25,28,81]: return fposmod(phase+.5,1.)
	if item().metric=="REPS" or id in [13,89,92]: return phase
	return fposmod(work_seconds/4.8,1.)

func breathing_period() -> float:
	return period() if item().metric=="REPS" or item().demo in [13,89,92] else 4.8

var day := -1
var standing := false
var plan: Array = INTRO.duplicate()
var position := 0
var exercise: int = INTRO[0]
var paused := true
var completed := false
var finished := false
var phase := 0.0
var repeats := 0
var sets := 0
var active_side := 0
var remaining := 0.0
var countdown := 0.0
var rest := 0.0
var slow := false
var program := true
var total_finished := 0
var elapsed := 0.0

var sensor:=preload("res://RepSensor.gd").new()
var measured:=false
var accepted:=false
var ease:=false
var advice:=""
var real_reps:=0
var last_real:=0
var extra_rest:=0.
var reduction:=0
var saved_reps:=0
var last_saved:=0

func configure_tracking(count:bool,adapt:bool,pace:bool):
	if not adapt:
		ease=false
		if not finished and reduction>0:
			reduction=0
			remaining=target()
		if extra_rest>0.:
			rest=maxf(0.,rest-extra_rest)
			extra_rest=0.
	if not pace: advice=""
	if not count:
		measured=false
		accepted=false
	if not (count or adapt or pace): sensor.clear()

func observe(y:float,dt:float,count:bool,adapt:bool,pace:bool):
	configure_tracking(count,adapt,pace)
	var supported:bool=item().id in ["bodyweight_squat","calf_raise"]
	measured=supported and count
	accepted=false
	ease=false
	advice=""
	if not supported or not (count or adapt or pace) or paused or countdown>0. or rest>0. or finished:
		sensor.clear()
		return
	accepted=sensor.sample(y,dt,item().id=="bodyweight_squat")
	if count and accepted: real_reps+=1
	ease=adapt and sensor.cadence>period()*1.25
	if pace and sensor.cadence>0.:
		if sensor.cadence<period()*.72: advice="Не спеши, двигайся плавно"
		elif sensor.cadence>period()*1.25: advice="Держи удобный темп"
		else: advice="Ровный ритм"

func item() -> Dictionary:
	return CATALOG[exercise]

func target() -> int:
	return maxi(1,int(item().lo)-reduction)

func target_sets() -> int:
	return mini(2,int(item().sets)) if program else int(item().sets)

func period() -> float:
	var id: int = item().demo
	var base := 3.0
	if id in [2,3,4,11]: base=2.4
	if id in [5,6,7,9,12,15]: base=4.0
	if id in [16,18,81]: base=4.0
	if id in [25,28,42,83]: base=5.0
	if id in [13,17,89,92]: base=6.0
	if id in [19,21,22,26,27,31,32,43,44,45,46,47,51,52,54,55,56,60,68,69,70,71,72,79,80]: base=4.5
	if id in [35,61,67,73]: base=6.0
	if id in [90,91,93]: base=8.0
	return base*(2.0 if slow else 1.0)

func reset_exercise():
	sensor.clear()
	real_reps=0
	extra_rest=0.
	reduction=0
	saved_reps=0
	measured=false
	accepted=false
	ease=false
	advice=""
	work_seconds=0.
	paused=true
	completed=false
	finished=false
	phase=0
	repeats=0
	sets=0
	active_side=0
	remaining=target()
	countdown=0
	rest=0

func begin_day(index: int):
	day=index
	program=true
	standing=index in [0,7,8,9]
	plan=plan_for(index)[1].duplicate()
	position=0
	exercise=plan[0]
	total_finished=0
	elapsed=0
	reset_exercise()

func begin_intro(only_standing: bool = false):
	day=-1
	program=true
	standing=only_standing
	plan=STANDING.duplicate() if standing else INTRO.duplicate()
	position=0
	exercise=plan[0]
	total_finished=0
	elapsed=0
	reset_exercise()

func choose(index: int):
	day=-1
	program=false
	plan=[index]
	position=0
	exercise=index
	total_finished=0
	elapsed=0
	reset_exercise()

func toggle():
	if finished:
		if day>=0: begin_day(day)
		elif program: begin_intro(standing)
		else: choose(exercise)
	if completed:
		reset_exercise()
	if paused and countdown<=0 and rest<=0 and repeats==0 and sets==0 and remaining==target() and phase==0:
		countdown=4
	paused=not paused

func next():
	if program:
		if position+1>=plan.size():
			finished=true
			paused=true
			return
		position+=1
		exercise=plan[position]
		reset_exercise()
	else:
		choose((exercise+1)%CATALOG.size())

func finish_side():
	phase=0
	repeats=0
	remaining=target()
	if item().side and active_side==0:
		active_side=1
		rest=8.0
		return
	active_side=0
	saved_reps+=reduction
	sets+=1
	if sets>=target_sets():
		last_saved=saved_reps
		last_real=real_reps
		last_work_seconds=work_seconds
		completed=true
		total_finished+=1
		if program and position+1<plan.size():
			next()
		else:
			finished=true
			paused=true
			repeats=target() if item().metric=="REPS" else 0
			remaining=0
		return
	reduction=mini(2,int(item().lo)/5) if ease else 0
	remaining=target()
	extra_rest=15. if ease else 0.
	rest=float(item().rest)+extra_rest

func tick(dt: float):
	if paused or finished: return
	var left := maxf(0.0,dt)
	while left>0.00001 and not paused and not finished:
		elapsed+=left
		if countdown>0:
			var consumed := minf(countdown,left)
			countdown-=consumed
			left-=consumed
			elapsed-=left
			continue
		if rest>0:
			var consumed := minf(rest,left)
			rest-=consumed
			extra_rest=minf(extra_rest,rest)
			left-=consumed
			elapsed-=left
			continue
		if measured:
			work_seconds+=left
			phase=fposmod(phase+left/period(),1.)
			if accepted:
				accepted=false
				repeats+=1
				if repeats>=target(): finish_side()
			return
		if item().metric=="HOLD":
			var consumed := minf(remaining,left)
			work_seconds+=consumed
			remaining-=consumed
			left-=consumed
			elapsed-=left
			phase=fposmod(phase+consumed/period(),1.0)
			if remaining<=0.00001: finish_side()
		else:
			var consumed := minf((1.0-phase)*period(),left)
			work_seconds+=consumed
			phase+=consumed/period()
			left-=consumed
			elapsed-=left
			if phase>=1.0-0.00001:
				phase=0
				repeats+=1
				if repeats>=target(): finish_side()
