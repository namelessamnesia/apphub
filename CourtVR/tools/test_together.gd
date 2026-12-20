extends SceneTree
const Memory=preload("res://BlancheMemory.gd")
const Pair=preload("res://BlancheTogether.gd")
const Dialogue=preload("res://BlancheDialogue.gd")
const Life=preload("res://BlancheLife.gd")
const Voice=preload("res://BlancheVoice.gd")
const Home=preload("res://BlancheHome.gd")
class History:
	func voice_on(): return false

func _initialize():
	call_deferred("run")

func run():
	var m=Memory.new()
	m.enabled=false
	m.visits=1
	var pair=Pair.new()
	assert(pair.greeting(m,7,100)=="us_morning")
	assert(pair.greeting(m,13,100)=="us_day")
	assert(pair.greeting(m,19,100)=="us_evening")
	assert(pair.greeting(m,1,100)=="us_night")
	m.record("hug")
	m.visits=2
	pair.previous_time=500
	assert(pair.greeting(m,13,510)=="us_soon")
	assert(pair.greeting(m,13,400000)=="us_long")
	assert(pair.greeting(m,13,4000)=="us_hug")
	assert(pair.next_story(m)==5)
	m.visits=3
	assert(pair.greeting(m,13,4000)=="us_day")
	m.mood=-.5
	assert(pair.greeting(m,13,4000)=="us_quiet")
	m.mood=.35
	var h=Home.new()
	var voice=Voice.new()
	root.add_child(voice)
	var life=Life.new()
	var c={"voice":voice,"history":History.new()}
	h.memory=m
	h.actor={"motion":{"life":life}}
	h.mode=0
	life.home_pose=0
	var total:=0
	for key in Dialogue.LINES:
		if not key.begins_with("us_"): continue
		var seen:=[]
		for i in Dialogue.LINES[key].size():
			var text=voice.line(key,life,false)
			assert(text!="" and text not in seen and life.face_cues.current>=0)
			seen.append(text)
			total+=1
	assert(total==124)
	for id in Pair.STORIES.size():
		for code in [0,3]:
			var branch:="a" if code==0 else "b"
			h.input(c,0)
			assert(h.browsing)
			h.input(c,7)
			assert(h.together.panel=="topics")
			h.together.cursor=id
			h.input(c,0)
			assert(h.last_event=="us_%d_q"%id)
			assert(Pair.STORIES[id][1] in h.together.caption(m,h.status))
			h.input(c,code)
			assert(h.last_event=="us_%d_%s"%[id,branch])
			assert(h.together.panel=="reply")
			assert(h.together.due(m)=="")
			h.input(c,3)
			assert(h.together.panel=="")
			m.visits+=1
			var next=Pair.new()
			var expected:="us_%d_r%s"%[id,branch]
			assert(next.due(m)==expected,str(id))
			next.consume(m,expected)
			assert(Pair.new().due(m)=="")
	assert(pair.history(m).size()==16)
	assert(m.seen.together_choice==32)
	var linked=Memory.new()
	linked.enabled=false
	pair.remember(linked,1,"a")
	assert(pair.next_story(linked)==6)
	pair.remember(m,2,"a")
	pair.remember(m,2,"b")
	pair.remember(m,8,"a")
	pair.date=2
	pair.choose_date(m)
	pair.choose_date(m)
	# Exercise the actual ConfigFile representation without touching a player's saves.
	var cfg:=ConfigFile.new()
	for field in m.fields(): cfg.set_value("life",field,m.get(field))
	var back:=ConfigFile.new()
	assert(back.parse(cfg.encode_to_text())==OK)
	var restored=Memory.new()
	restored.enabled=false
	for field in restored.fields(): restored.set(field,back.get_value("life",field))
	restored.visits+=1
	var later=Pair.new()
	assert(later.favorite(restored)==2)
	assert(later.due(restored)=="us_2_rb")
	later.consume(restored,"us_2_rb")
	assert(later.due(restored)=="")
	assert(Pair.new().due(restored)=="us_8_ra")
	later.open(restored)
	later.cycle(restored)
	assert("Часто выбираешь" in later.caption(restored,""))
	later.cycle(restored)
	assert("После ссоры" in later.caption(restored,""))
	h.browsing=true
	h.input(c,7)
	h.input(c,0)
	h.input(c,7)
	assert(h.together.panel=="")
	for index in [0,1,4]:
		h.invite_time=0.
		h.browsing=true
		h.input(c,7)
		h.input(c,7)
		h.together.date=index
		h.input(c,0)
		assert(h.invite_time>0. if index==0 else h.together.quiet>0.)
		h.input(c,3)
		assert(h.together.quiet==0. and h.invite_time<=0.)
	for n in [h.phone.display,h.phone.panel,h.phone.device,h.phone,h.caption,h.room,h.props,h.shade,h.room_breath,h.music,h,voice]: n.free()
	print("TOGETHER_OK ",total," lines, 32 branches")
	quit()
