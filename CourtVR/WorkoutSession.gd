extends RefCounted

const CATALOG = preload("res://WorkoutCatalog.gd").ITEMS
# A short introductory session; catalog values are retained in individual mode.
const INTRO = [2,3,4,0,5,6,9,8,1,10]
const STANDING = [2,3,4,0,1,10,14]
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

func item() -> Dictionary:
	return CATALOG[exercise]

func target() -> int:
	return int(item().lo)

func target_sets() -> int:
	return mini(2,int(item().sets)) if program else int(item().sets)

func period() -> float:
	var id: int = item().demo
	var base := 3.0
	if id in [2,3,4,11]: base=2.4
	if id in [5,6,7,9,12,15]: base=4.0
	if id==13: base=6.0
	return base*(2.0 if slow else 1.0)

func reset_exercise():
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

func begin_intro(only_standing: bool = false):
	program=true
	standing=only_standing
	plan=STANDING.duplicate() if standing else INTRO.duplicate()
	position=0
	exercise=plan[0]
	total_finished=0
	elapsed=0
	reset_exercise()

func choose(index: int):
	program=false
	plan=[index]
	position=0
	exercise=index
	total_finished=0
	elapsed=0
	reset_exercise()

func toggle():
	if finished:
		if program: begin_intro(standing)
		else: reset_exercise()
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
	sets+=1
	if sets>=target_sets():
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
	rest=float(item().rest)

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
			left-=consumed
			elapsed-=left
			continue
		if item().metric=="HOLD":
			var consumed := minf(remaining,left)
			remaining-=consumed
			left-=consumed
			elapsed-=left
			phase=fposmod(phase+consumed/period(),1.0)
			if remaining<=0.00001: finish_side()
		else:
			var consumed := minf((1.0-phase)*period(),left)
			phase+=consumed/period()
			left-=consumed
			elapsed-=left
			if phase>=1.0-0.00001:
				phase=0
				repeats+=1
				if repeats>=target(): finish_side()
