extends RefCounted
const SAVE="user://blanche_home.cfg"
const EVENTS="user://blanche_events.jsonl"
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

func restore():
	if not enabled or file.load(SAVE)!=OK: return
	for field in fields():
		var value=file.get_value("life",field,get(field))
		if typeof(value)==typeof(get(field)): set(field,value)
	mood=lerpf(mood,.27,clampf(float(Time.get_unix_time_from_system()-last_time)/43200.,0.,1.))
	house=clampi(house,0,1)
	place=clampi(place,0,4)

func fields()->Array:
	return ["topic","day","house","place","mood","affection","visits","jumps","page","recent","drink","last_proposal","seen","last_time","decks","last"]

func record(kind:String,detail:String=""):
	last_time=int(Time.get_unix_time_from_system())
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
	if file.save(SAVE)!=OK: push_warning("Cannot save Blanche state")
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
		if key=="invite_hug" and mood<-.25: weight+=1.
		if key=="invite_read" and page>0: weight+=.21
		if key=="invite_soda" and mode==2: weight+=.45
		if key=="invite_rest" and Time.get_time_dict_from_system().hour>=21: weight+=.32
		if weight>score:
			best=key
			score=weight
	last_proposal=best
	return best

