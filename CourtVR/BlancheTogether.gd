extends RefCounted
const STORIES=[
	["Ночной поезд", "Взять нижние полки", "Не спать до моря"],
	["Трек на двоих", "Стук кулис", "Голос Бланш"],
	["Студия без зеркал", "Танцевать вдвоём", "Включить свет"],
	["Двор в Тетуане", "Спросить Рахель", "Рассмотреть снимок"],
	["Поцелуй в Лионе", "Под аркой", "На лестнице"],
	["Тихий вечер", "Обняться", "Посидеть рядом"],
	["Плёнка Рафаэля", "Оставить скрип", "Сделать две версии"],
	["Завтрак вдвоём", "Кофе в постель", "Вместе на кухне"],
	["После ссоры", "Дай мне минуту", "Я хочу понять"],
	["Лампа Давида", "Медовый свет", "Синий абажур"],
	["Песенка Соланж", "Напой тихонько", "Расскажи смысл"],
	["Первая записка", "В карман пальто", "Между страниц"],
	["Нора и дождь", "Шум дождя", "Наши шаги"],
	["Неловкая пауза", "Дослушать", "Взять за руку"],
	["Выходной Ирис", "Съесть на мосту", "Унести домой"],
	["Последний танец", "Медленно", "Как на кухне"]
]

const MOMENTS={"hug":"us_hug","hold":"us_hand","both":"us_hand","take":"us_tea","book_end":"us_book","dance_done":"us_dance"}
const DATES=["Обнять","Тихая минута","Танец Бланш","Почитать на диване","Воздушный поцелуй"]
var panel:=""
var cursor:=0
var date:=0
var page:=0
var quiet:=0.
var kiss_wait:=0.
var previous_time:=0
var suggested:=false
var recalled:=false

# Only a completed player choice creates a follow-up. Keep the latest per story.
static func remember(m,id:int,branch:String):
	var key:=str(id)
	var entry:={"branch":branch,"visit":m.visits,"pending":true,"order":int(m.seen.get("together_choice",0))+1}
	m.shared.erase(key)
	m.shared[key]=entry
	m.record("together_choice",key+branch)

static func history(m)->Array:
	var ids:=[]
	for key in m.shared:
		if not key is String or not key.is_valid_int() or int(key) not in range(STORIES.size()): continue
		var item=m.shared[key]
		if item is Dictionary and item.get("branch","") in ["a","b"] and typeof(item.get("visit"))==TYPE_INT:
			ids.append(int(key))
	# ConfigFile sorts dictionary keys on disk. Use a persisted sequence for the album.
	ids.sort_custom(func(a,b): return int(m.shared[str(a)].get("order",0))>int(m.shared[str(b)].get("order",0)))
	return ids

func due(m)->String:
	if recalled: return ""
	var ids:=history(m)
	ids.reverse()
	for id in ids:
		var item:Dictionary=m.shared[str(id)]
		if item.visit<m.visits and item.get("pending",false):
			return "us_%d_r%s"%[id,item.branch]
	return ""

func consume(m,key:String):
	if key=="" or key!=due(m): return
	m.shared[key.get_slice("_",1)].pending=false
	recalled=true

static func note(m,event:String):
	if MOMENTS.has(event):
		var key:String=MOMENTS[event]
		m.moments.erase(key)
		m.moments[key]=m.visits
		m.moments["latest"]=key
		m.moments["local_day"]=Time.get_date_string_from_system()
	elif event=="story_listened":
		m.moments["listens"]=int(m.moments.get("listens",0))+1
		if m.moments.listens>=3: m.moments["us_listen"]=m.visits

func greeting(m,hour:int,now:int)->String:
	var period:="us_night" if hour<6 or hour>=23 else "us_morning" if hour<12 else "us_day" if hour<18 else "us_evening"
	if m.visits<2: return period
	var gap:=maxi(0,now-previous_time)
	if m.mood<-.25: return "us_quiet"
	if previous_time>0 and gap<300: return "us_soon"
	if previous_time>0 and gap>=3*86400: return "us_long"
	var stamp:String=m.moments.get("local_day","")
	var latest:String=m.moments.get("latest","")
	if stamp.length()==10 and latest in MOMENTS.values():
		var today:=Time.get_unix_time_from_datetime_string(Time.get_date_string_from_system())
		var then:=Time.get_unix_time_from_datetime_string(stamp)
		var recall:="yesterday_"+latest.trim_prefix("us_")
		if today-then==86400 and recall not in m.recent: return recall
	if m.moments.get("game_visit",-1)==m.visits-1:
		return "guest_again" if m.moments.get("game_win",false) else "guest_rematch"
	if m.moments.get("silk_visit",-1)==m.visits-1 and m.mood>.22 and not m.moments.get("private_pause",false):
		return "private_recall"
	var keys:Array=m.moments.keys()
	keys.reverse()
	keys.push_front(m.moments.get("latest",""))
	for key in keys:
		if key not in MOMENTS.values() and key!="us_listen": continue
		if m.moments[key]==m.visits-1 and key not in m.recent: return key
	if m.visits>=4 and history(m).size()>=3 and "us_familiar" not in m.recent: return "us_familiar"
	if m.affection>=3 and m.mood>.45 and "us_tender" not in m.recent: return "us_tender"
	return period

func next_story(m)->int:
	var ids:=history(m)
	# Pick up a thread before introducing a new one. Skip topics already answered.
	var links:={0:[12,4],1:[6,12],2:[15],3:[10,6],4:[13,11],5:[8,13],6:[1,3],
		7:[14,9],8:[5,13],9:[11],10:[3],11:[7],12:[1],13:[4],14:[7],15:[2]}
	if not ids.is_empty():
		for related in links[ids[0]]:
			if related not in ids: return related
	for event in ["us_dance","us_book","us_hand","us_hug","us_tea"]:
		var id:int={"us_dance":15,"us_book":11,"us_hand":13,"us_hug":5,"us_tea":7}[event]
		if m.moments.has(event) and id not in ids: return id
	for id in STORIES.size():
		if id not in ids: return id
	return ids.back()

func favorite(m)->int:
	var counts:Dictionary=m.moments.get("dates",{})
	var result:=0
	for i in DATES.size():
		if counts.get(str(i),0)>counts.get(str(result),0): result=i
	return result

func choose_date(m):
	var counts:Dictionary=m.moments.get("dates",{})
	counts[str(date)]=int(counts.get(str(date),0))+1
	m.moments["dates"]=counts
	m.record("date_selected",DATES[date])

func open(m):
	date=favorite(m)
	cursor=next_story(m)
	page=0
	panel="topics"

func cycle(_m):
	panel={"topics":"dates","dates":"album","album":"topics"}.get(panel,"topics")
	page=0

func scroll(m,direction:int):
	match panel:
		"topics": cursor=posmod(cursor+direction,STORIES.size())
		"dates": date=posmod(date+direction,DATES.size())
		"album": page=posmod(page+direction,maxi(1,history(m).size()))

func caption(m,text:String)->String:
	var row:Array=STORIES[cursor]
	var hint:="Курки  Листать    R3 / D  Раздел    Y  Закрыть"
	match panel:
		"topics": return "Вдвоём   %d / %d   ‹ %s ›%s\nA  Спросить    "%[cursor+1,STORIES.size(),row[0],"  ✓" if cursor in history(m) else ""]+hint
		"dates":
			var often:bool=favorite(m)==date and m.moments.get("dates",{}).get(str(date),0)>=2
			return "Время вместе   ‹ %s ›%s\nA  Начать    "%[DATES[date],"   ·   Часто выбираешь" if often else ""]+hint
		"album":
			var ids:=history(m)
			if ids.is_empty(): return "Наши воспоминания · Сначала выбери тему и ответь Бланш.\n"+hint
			var id:int=ids[page]
			var entry:Dictionary=m.shared[str(id)]
			var title:Array=STORIES[id]
			return "Встреча %d  ·  %s\nТвой ответ — %s\n"%[entry.visit,title[0],title[1 if entry.branch=="a" else 2]]+hint
		"question": return text+"\nA  %s    Y  %s    R3 / D  Пропустить"%[row[1],row[2]]
		"reply": return text+"\nA  Ещё тема    R3 / D  Время вместе    Y  Закрыть"
	return ""
