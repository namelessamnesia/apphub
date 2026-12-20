extends RefCounted
const Store=preload("res://SafeConfig.gd")
const SAVE="user://blanche_home.cfg"
const EVENTS="user://blanche_events.jsonl"
const ADVICE={
	6:["Рисунок", "Показать как есть", "Нарисовать заново"],
	8:["Забег", "Позвать Ирис", "Бежать одной"],
	36:["Семинар", "Дать тишину", "Задать вопрос"],
	38:["Тренировка", "Встать в круг", "Поменять ряды"],
	74:["Киновечер", "Снять папу", "Позвать Нору"],
	76:["Кинопоказ", "Смотреть без звука", "Обсудить с Норой"],
	95:["Кардиган", "Отдать в ремонт", "Заштопать самой"],
	96:["Билеты", "Оставить в кармане", "Вклеить в альбом"],
}
var topic:=0
var day:=""
var visits:=0
var mood:=.35
var house:=0
var place:=0
var affection:=0
var jumps:=0
var page:=0
var drink:="Pepsi"
var recent:=[]
var last_proposal:=""
var seen:={}
var file:=ConfigFile.new()
var enabled:=true
var last_time:=0
var decks:={}
var last:={}
# One outstanding decision per post. A new answer supersedes the old one.
var shared:={}
var moments:={}
var followups:={}
var recalled_visit:=-1
var friends:=preload("res://BlancheFriends.gd").new()

func remember_choice(id:int,suffix:String):
	followups.erase(id)
	followups[id]=[visits,suffix]
	record("phone_choice",str(id)+suffix)

func due_line()->String:
	if recalled_visit==visits: return ""
	for id in followups:
		var entry=followups[id]
		if typeof(id)!=TYPE_INT or not entry is Array or entry.size()!=2: continue
		if typeof(entry[0])!=TYPE_INT or entry[0]>=visits or entry[1] not in ["b","c"]: continue
		var key:="memo_%d_%s_return"%[id,entry[1]]
		if preload("res://BlancheDialogue.gd").LINES.has(key): return key
	return ""

func consume_line(key:String):
	# The caller saves both changes with the spoken event.
	followups.erase(int(key.get_slice("_",1)))
	recalled_visit=visits

func restore():
	if not enabled or not Store.restore(file,SAVE): return
	for field in fields():
		var value=file.get_value("life",field,get(field))
		if typeof(value)==typeof(get(field)): set(field,value)
	var saved_friends=file.get_value("life","friends",{})
	if saved_friends is Dictionary: friends.progress=saved_friends
	friends.last_friend=int(file.get_value("life","last_friend",-1))
	mood=lerpf(mood,.27,clampf(float(Time.get_unix_time_from_system()-last_time)/43200.,0.,1.))
	house=clampi(house,0,1)
	place=clampi(place,0,4)

func fields()->Array:
	return ["topic","day","house","place","mood","affection","visits","jumps","page","recent","drink","last_proposal","seen","last_time","decks","last","followups","recalled_visit","shared","moments","advice","advice_visit"]

func record(kind:String,detail:String=""):
	last_time=int(Time.get_unix_time_from_system())
	preload("res://BlancheTogether.gd").note(self,kind)
	seen[kind]=int(seen.get(kind,0))+1
	if kind in ["hug","both","hold","comfort","cheek","linger"]:
		affection+=1
		mood+=.21
	if kind=="jump": jumps+=1
	if kind in ["laugh","listen","sip","read","wake"]: mood+=.12
	if kind=="hard": mood=-.68
	mood=clampf(mood,-1.,1.)
	recent.append(kind)
	if recent.size()>16: recent.pop_front()
	if not enabled: return
	for field in fields(): file.set_value("life",field,get(field))
	file.set_value("life","friends",friends.progress)
	file.set_value("life","last_friend",friends.last_friend)
	if Store.write(file,SAVE)!=OK: push_warning("Cannot save Blanche state")
	var log:=FileAccess.open(EVENTS,FileAccess.READ_WRITE if FileAccess.file_exists(EVENTS) else FileAccess.WRITE)
	if log:
		log.seek_end()
		log.store_line(JSON.stringify({"time":last_time,"event":kind,"value":detail,"home":house,"place":place,"mood":mood}))

func suggest(mode:int)->String:
	# Prefer comfort after a hard conversation, a change of activity after repetition.
	var options:=["invite_hug","invite_rest","invite_read","invite_soda","invite_sofa"]
	if mode>0: options.erase("invite_sofa")
	if mode>=3: options=["invite_hug","invite_read","invite_sofa"]
	if mode==0: options.erase("invite_read")
	var best:=""
	var score:=-10.
	for key in options:
		var weight:=randf()
		if key==last_proposal: weight-=2.
		if key=="invite_hug" and mood>.1 and seen.get("hug",0)>=2: weight+=.26
		if key=="invite_soda" and seen.get("take",0)>=2: weight+=.19
		if key=="invite_hug" and mood<-.25: weight+=1.
		if key=="invite_read" and page>0: weight+=.21
		if key=="invite_soda" and mode==2: weight+=.45
		if key=="invite_rest" and Time.get_time_dict_from_system().hour>=21: weight+=.32
		if weight>score:
			best=key
			score=weight
	last_proposal=best
	return best


func habit(date:Dictionary)->String:
	if mood<-.25: return "habit_low"
	if date.hour>=22 or date.hour<6: return "habit_late"
	if date.hour<10: return "habit_morning"
	if date.weekday==3: return "habit_midweek"
	if date.weekday==5 and date.hour>=16: return "habit_friday"
	if affection>=3 and mood>.58: return "habit_close"
	return "habit_weekend" if date.weekday in [0,6] else "habit_work"

# Remember the actual public item, never a private message or its text.
func defer_news(key:String):
	if not key.begins_with("news_") or not preload("res://BlancheDialogue.gd").LINES.has(key): return
	var queue:Array=moments.get("news_queue",[])
	queue.erase(key)
	queue.append(key)
	moments["news_queue"]=queue
	moments["news_visit"]=visits

func deferred_news()->String:
	var items=moments.get("news_queue",[])
	if not items is Array or int(moments.get("news_visit",-1))>=visits: return ""
	for key in items:
		if key is String and key.begins_with("news_") and preload("res://BlancheDialogue.gd").LINES.has(key): return key
	return ""

func heard_news(key:String):
	var items=moments.get("news_queue",[])
	if items is Array: items.erase(key)

# One durable decision per story. Keep the answer after the follow-up was heard.
var advice:={}
var advice_visit:=-1

func advice_question(event:String)->String:
	if not event.begins_with("memo_") or not event.ends_with("_b"): return ""
	var id:=int(event.get_slice("_",1))
	if not ADVICE.has(id): return ""
	return "advice_%d_ask"%id

func advise(id:int,branch:String):
	if not ADVICE.has(id) or branch not in ["a","b"]: return
	advice[str(id)]={"branch":branch,"visit":visits,"pending":true,"order":int(seen.get("advice_choice",0))+1}
	record("advice_choice",str(id)+branch)

func due_advice()->String:
	if advice_visit==visits: return ""
	var oldest:=2147483647
	var result:=""
	for id in ADVICE:
		var entry=advice.get(str(id))
		if not entry is Dictionary or entry.get("pending")!=true: continue
		if typeof(entry.get("visit"))!=TYPE_INT or entry.visit>=visits: continue
		if typeof(entry.get("order"))!=TYPE_INT or entry.order>=oldest or entry.get("branch") not in ["a","b"]: continue
		oldest=entry.order
		result="advice_%d_r%s"%[id,entry.branch]
	return result

func finish_advice(event:String):
	if event=="" or event!=due_advice(): return
	advice[event.get_slice("_",1)].pending=false
	advice_visit=visits
	record("advice_heard",event)
