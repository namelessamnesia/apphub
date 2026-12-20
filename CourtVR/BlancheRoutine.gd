extends RefCounted

const PLACES={"breakfast":2,"tea":2,"clean":2,"sofa":1,"book":1,"drink":2,"rest":3,"stand":0}
const LABELS={"breakfast":"Приготовить завтрак","tea":"Заварить чай","clean":"Протереть стол","sofa":"Отдохнуть на диване","book":"Почитать на диване","drink":"Выпить у стола","rest":"Полежать","stand":"Встать"}
var delay:=randf_range(38.,55.)
var action:=""
var remaining:=0.
var after_walk:=""
var last:=""
var book_pause:=0.

func cancel():
	action=""
	after_walk=""
	remaining=0.
	delay=randf_range(55.,85.)

func choose(mode:int,late:bool,mood:float,page:int,hour:int=-1)->String:
	if mode==4: return ""
	if book_pause<=0. and page>0 and page<5 and last!="book" and mode!=3: return "book"
	if (late or mood<-.34) and mode!=3 and last!="rest": return "rest"
	if hour<0: hour=Time.get_time_dict_from_system().hour
	if mode<3 and hour in range(6,11) and last=="" and mood>0.: return "breakfast"
	if mode==2 and last in ["breakfast","tea","drink"]: return "clean"
	if mode<3 and hour in range(18,22) and last=="": return "tea"
	var options:Array
	match mode:
		0: options=["sofa","drink","book"]
		1: options=["book","drink","stand"]
		2: options=["book","sofa","stand"]
		_: options=["sofa","stand"]
	if book_pause>0.: options.erase("book")
	options.erase(last)
	return options.pick_random()

func ready(dt:float,free:bool,visible:bool)->bool:
	book_pause=maxf(0.,book_pause-dt)
	if action=="" and after_walk=="": delay=maxf(0.,delay-dt)
	if not free or not visible:
		if action!="" or after_walk!="": cancel()
		return false
	if after_walk!="" or action!="":
		remaining-=dt
		return remaining<=0.
	return delay<=0.

func preview(key:String):
	action=key
	remaining=5.

func commit(mode:int)->int:
	var target:int=PLACES[action]
	last=action
	cancel()
	if last in ["drink","book","tea","clean","breakfast"]:
		after_walk=last
		remaining=1.2 if mode!=target else 0.
	return target

func hint()->String:
	return "%s · %d с   A  Сейчас    Y  Остаться"%[LABELS[action],maxi(1,ceili(remaining))]
