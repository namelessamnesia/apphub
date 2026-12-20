extends SceneTree

class TestCourt extends "res://Court.gd":
	func _ready():
		origin=XROrigin3D.new()
		add_child(origin)
		var cam:=Camera3D.new()
		add_child(cam)
		cam.current=true
		voice=BlancheSpeech.new()
		add_child(voice)
		add_child(motion_audio)
		add_child(breath_player)
		world=group(self)
		rig=group(self)
		board_node=group(self)
		label=Label3D.new()
		add_child(label)
		dashboard=preload("res://TrainingMenu.gd").new()
		dashboard.attach(self)
		menu_open=true
		history._dates.set_value("settings","movement",false)
		history._dates.set_value("settings","sound",false)
		history._dates.set_value("settings","voice",false)
	func _process(_delta): pass

func _initialize():
	call_deferred("test")

func test():
	var c:=TestCourt.new()
	root.add_child(c)
	var deck:=preload("res://BlancheDialogue.gd").new()
	var count:=0
	for key in deck.LINES:
		var seen:=[]
		for i in range(deck.LINES[key].size()):
			var value:=deck.draw(key)
			assert(value not in seen)
			seen.append(value)
			count+=1
			if "--bank" in OS.get_cmdline_user_args():
				var clip:AudioStreamWAV=load("res://voice/home/"+key+str(value)+".wav")
				assert(clip.format==AudioStreamWAV.FORMAT_16_BITS and not clip.stereo)
				assert(clip and absf(c.voice.envelope(clip).size()/150.-clip.get_length())<.03)
		if seen.size()>1: assert(deck.draw(key)!=seen.back())
	var Album=preload("res://BlancheAlbum.gd")
	assert(Album.calendar({"month":12,"day":20})=="dec")
	assert(Album.calendar({"month":12,"day":31})=="endyear")
	assert(Album.calendar({"month":1,"day":1})=="newyear")
	assert(Album.calendar({"month":5,"day":14})=="birthday")
	assert(Album.calendar({"month":2,"day":2})=="")
	var memory=preload("res://BlancheMemory.gd").new()
	var drawn:=[]
	for topic in range(Album.TOPICS.size()):
		var n:=0
		for record in Album.INDEX:
			if record[0]==topic: n+=1
		for k in range(n):
			var index:int=Album.pick(memory,topic)
			assert(index not in drawn)
			drawn.append(index)
			for tail in ["a","b"]: assert(deck.LINES.has("memo_%d_%s"%[index,tail]))
	assert(drawn.size()==244)
	var sense:=preload("res://BlanchePresence.gd").new()
	var missing:=[Vector3.INF,Vector3.INF]
	var event:=""
	for k in range(660):
		var sample:=sense.tick(1./72.,Vector3.ZERO,Vector3.BACK,Vector3.FORWARD,missing,false,true,false)
		if sample!="": event=sample
	assert(event=="stare")
	sense.cooldown=0.
	assert(sense.tick(.02,Vector3.ZERO,Vector3.BACK*.22,Vector3.FORWARD,missing,true,true,false)=="")
	assert(sense.tick(.02,Vector3.ZERO,Vector3.BACK*.22,Vector3.FORWARD,missing,false,true,false)=="space")
	c.menu_tab=11
	var old_history=c.history
	var settings_path:="user://training_menu_%d.cfg"%Time.get_ticks_usec()
	c.history=preload("res://WeekHistory.gd").new(settings_path)
	for row in [4,5,6,5,6]:
		c.menu_index=row
		c.select_menu()
		c.dashboard.refresh(c)
		await process_frame
	var reboot=preload("res://WeekHistory.gd").new(settings_path)
	assert(reboot.option(0) and not reboot.option(1) and not reboot.option(2))
	for suffix in ["",".bak"]: DirAccess.remove_absolute(ProjectSettings.globalize_path(settings_path+suffix))
	c.history=old_history
	c.menu_index=3
	c.dashboard.refresh(c)
	await process_frame
	c.menu_tab=12
	c.menu_index=0
	c.dashboard.refresh(c)
	await process_frame
	c.select_menu()
	var h=c.home
	# Scripted phone and stance tests must not start an autonomous activity.
	h.dance_delay=1000.
	h.balls.cooldown=1000.
	h.visitors.guest_delay=1000.
	h.visitors.dark_delay=1000.
	h.routine.delay=1000.
	check_friends(c,h,deck)
	h.open_house(c)
	h.house_item=0
	h.input(c,5)
	assert(h.house_item==23)
	h.input(c,0)
	var closet=h.wardrobe
	for i in 3:
		for j in range(1,closet.OPTIONS[i].size()):
			h.input(c,4)
			h.tick(c,.016)
			assert(closet.selection[i]==j and closet.layers[i].skin.get_bind_count()==h.actor.bones.size())
		h.input(c,7)
	h.input(c,0)
	var chosen=closet.selection.duplicate()
	h.input(c,0)
	h.input(c,4)
	h.input(c,3)
	assert(closet.selection==chosen)
	h.input(c,0)
	for i in 3:
		h.input(c,4)
		h.input(c,7)
	h.input(c,0)
	assert(closet.selection==[0,0,0])
	assert(h.actor.motion.fabric.is_empty())
	var before:Transform3D=h.actor.transform
	h.input(c,0)
	h.input(c,10)
	assert(closet.selection==[1,1,1] and not h.actor.motion.fabric.is_empty())
	h.input(c,6)
	h.tick(c,.1)
	assert(closet.turn>0. and not before.is_equal_approx(h.actor.transform))
	h.input(c,3)
	assert(before.is_equal_approx(h.actor.transform) and h.actor.motion.fabric.is_empty())
	print("WARDROBE_OK")
	h.input(c,5)
	assert(h.house_item==22 and "3D" in h.house_caption())
	h.input(c,0)
	for i in h.collection.ITEMS.size():
		assert(h.collection.model and h.collection.index==i)
		h.tick(c,.016)
		h.input(c,4)
	assert(h.collection.index==0)
	h.input(c,3)
	assert(h.house_menu and not h.collection.model)
	h.input(c,5)
	for reply in [0,4]:
		h.input(c,0)
		assert(h.private_chat and h.last_event in h.PRIVATE_TOPICS)
		h.tick(c,.016)
		var topic:String=h.last_event.get_slice("_",1)
		h.input(c,reply)
		assert(h.last_event==("private_more_"+topic if reply==0 else "private_stop"))
		h.input(c,3)
	h.input(c,5)
	assert(h.house_item==20)
	h.input(c,0)
	assert(h.visitors.phase=="door" and h.visitors.id==8)
	h.input(c,3)
	for guest in [0,1,2,3,4,8]:
		h.visitors.begin(h,c,guest)
		h.input(c,0)
		for frame in 55: h.tick(c,.05)
		assert(h.visitors.phase=="chat")
		var origin:Transform3D=h.actor.transform
		var at:Vector3=h.visitors.model.position
		h.start_alarm(c,5+guest%3)
		for frame in 64: h.tick(c,.05)
		assert(h.alarm.threat.model and h.visitors.model)
		assert(h.actor.position.distance_to(origin.origin)>.8 and h.visitors.model.position.distance_to(at)>.8)
		assert(h.alarm.guest_spoke)
		if guest==8:
			while h.alarm.threat.id>=0: h.tick(c,.05)
		else: h.input(c,3)
		assert(h.actor.transform.is_equal_approx(origin) and h.visitors.phase=="chat")
		h.visitors.stop(h)
		await process_frame
	h.memory.moments["dark_on"]=true
	h.visitors.dark_delay=0.
	assert(h.visitors.due(h.memory,0,.01,false,true) in [5,6,7])
	h.start_alarm(c,5)
	h.tick(c,.1)
	assert(h.alarm.sound_origin.length()>1. and not h.alarm.threat.model and "слышал" in h.caption.text)
	h.input(c,3)
	print("ALARM_OK COLLECTION_OK PRIVATE_OK")
	assert(h.actor.motion.life.study.index<0 and not h.travel)
	check_motion(h)
	h.switch(c,2)
	h.next_action=1000.
	for action in ["breakfast","tea","clean"]:
		h.props.prepare(c,action)
		for frame in 125:
			h.tick(c,.05)
			assert(h.actor.point("RHand").is_finite())
		assert(h.props.stage=="")
	for look in [15,16]:
		h.house_item=look
		h.house_input(c,0)
	print("TABLE_OK")
	check_cues(h,deck)
	check_routes()
	h.switch(c,1)
	h.topic=16
	h.answer(c,0)
	for step in range(90):
		h.tick(c,.05)
		assert(h.actor.validate_pose())
		if step==35: assert(h.phone.gaze.is_finite())
	assert(h.phone.phase=="show" and h.last_event=="memo_%d_a"%h.story_id)
	h.switch(c,0)
	h.say(c,"knee_flirt")
	var original:String=h.status
	h.interrupted=h.last_event
	h.say(c,"space")
	h.input(c,0)
	for frame in 10: h.tick(c,.05)
	assert(h.interrupted=="" and h.status==original and h.last_event=="knee_flirt")
	print("RESUME_OK")
	h.switch(c,0)
	h.phone_delay=0.
	h.fatigue_check=15.
	h.late=false
	h.wait=-1.
	h.tick(c,.04)
	assert(h.phone.phase=="read")
	h.input(c,3)
	assert(h.phone.phase=="lower")
	assert(h.memory.followups.is_empty())
	h.phone.start(135,true)
	h.phone.update(5.,false)
	h.phone.update(12.,false)
	assert(h.phone.phase=="lower" and h.memory.followups.is_empty())
	for code in [0,3]:
		h.switch(c,1)
		h.phone.start(135,true)
		for step in range(80): h.tick(c,.05)
		assert(h.phone.phase=="ask")
		h.input(c,0)
		assert(h.last_event=="memo_135_a")
		h.input(c,code)
		assert(h.pending_line==("memo_135_b" if code==0 else "memo_135_c"))
		assert(h.memory.due_line()=="")
		h.memory.visits+=1
		var expected:String=h.pending_line+"_return"
		assert(h.memory.due_line()==expected)
		h.switch(c,4)
		h.wait=-1.
		h.tick(c,.05)
		assert(h.memory.due_line()==expected)
		h.switch(c,0)
		h.wait=-1.
		h.tick(c,.05)
		assert(h.last_event==expected and h.memory.followups.is_empty())
		assert(h.status==deck.LINES[expected][0])
	memory.enabled=false
	for id in h.phone.CHOICES:
		assert(deck.LINES.has("memo_%d_c"%id))
		for branch in ["b","c"]:
			memory.remember_choice(id,branch)
			assert(memory.due_line()=="")
			memory.visits+=1
			var key:String=memory.due_line()
			assert(key=="memo_%d_%s_return"%[id,branch])
			memory.consume_line(key)
			assert(memory.due_line()=="")
	check_advice(c,h,deck)
	h.phone_delay=60.
	for m in range(5):
		h.switch(c,m)
		c.voice.silence()
		for i in range(100):
			h.tick(c,.045)
			assert(h.actor.validate_pose())
		assert(h.actor.motion.life.asleep==(m==4))
		var sk:Skeleton3D=h.actor.skeleton
		var head:=sk.to_global(h.actor.point("Head"))
		assert(head.y>.55)
		print("HOME_POSE ",m," ",head," ",sk.to_global(h.actor.point("LHand")))
	h.input(c,0)
	finish_walk(c,h)
	assert(h.mode==3)
	c.voice.silence()
	h.input(c,3)
	assert(h.conversation=="hard")
	c.voice.silence()
	h.input(c,0)
	assert(h.conversation=="")
	var touch=h.actor.motion.life.touch
	touch.reset()
	var face:Transform3D=h.actor.skeleton.get_bone_global_pose(h.actor.bones.Head)
	for i in range(12):
		touch.update(h.actor,.014,[face*Vector3(.062,.02+i*.005,.082),Vector3.INF],[false,false],Vector3(0,1.5,.45))
	assert(touch.caress>.8)
	c.close_home()
	await process_frame
	c.menu_index=2
	c.select_menu()
	h=c.home
	assert(h.memory.house==1)
	h.browse(1)
	h.input(c,0)
	for k in range(18): h.tick(c,.05)
	assert(h.last_event.ends_with("_a"))
	h.input(c,3)
	for k in range(16): h.tick(c,.05)
	h.input(c,3)
	for k in range(16): h.tick(c,.05)
	assert(h.last_event=="pause" and h.cool>0.)
	for k in range(190): h.tick(c,.05)
	assert(h.last_event=="repair")
	h.input(c,0)
	for k in range(16): h.tick(c,.05)
	assert(h.last_event.ends_with("_b"))
	h.switch(c,1)
	h.input(c,6)
	assert(h.props.stage=="book" and h.memory.page==1)
	h.tick(c,.02)
	h.input(c,3)
	h.input(c,7)
	h.input(c,0)
	assert(h.props.stage=="offer")
	for i in range(75): h.tick(c,.02)
	var result=h.props.animate(h.actor,.02,[h.props.handoff,Vector3.INF],[true,false],h.actor.skeleton.to_local(c.get_viewport().get_camera_3d().global_position))
	assert(result=="take")
	assert(h.props.animate(h.actor,.02,[Vector3.INF,Vector3.INF],[false,false],Vector3.ZERO)=="released")
	for k in range(60): h.tick(c,.02)
	assert(h.props.stage=="down")
	var at:Vector3=h.actor.skeleton.to_local(h.props.item.global_position)
	assert(h.props.animate(h.actor,.02,[at,Vector3.INF],[true,false],Vector3.ZERO)=="pickup")
	h.props.soda("Coca-Cola",false)
	for i in range(240): h.tick(c,.02)
	assert(h.props.stage=="")
	h.height=0.
	assert(not h.jump(1.6,.02))
	assert(not h.jump(1.63,.02))
	for i in range(10): assert(not h.jump(1.84,.02))
	assert(h.jump(1.61,.02))
	assert(not h.jump(1.84,.02))
	h.input(c,5)
	finish_walk(c,h)
	assert(h.mode==0)
	h.proposal="invite_rest"
	h.input(c,0)
	finish_walk(c,h)
	assert(h.mode==3)
	c.close_home()
	assert(not c.home and c.world.visible and c.menu_open)
	await process_frame
	c.free()
	print("HOME_OK ",count)
	quit()

func check_friends(c,h,deck):
	var m=preload("res://BlancheMemory.gd").new()
	m.enabled=false
	var friends=m.friends
	var date={"year":2026,"month":12,"day":30,"weekday":3,"hour":8}
	assert(friends.choose(date,.35)==0)
	assert(m.habit(date)=="habit_morning")
	date.hour=23
	assert(friends.choose(date,.35)==-1 and m.habit(date)=="habit_late")
	date.hour=15
	assert(m.habit(date)=="habit_midweek")
	for day in [30,31,1,2,3]:
		date.day=day
		if day==1:
			date.year=2027
			date.month=1
		for i in range(3):
			var who:int=friends.choose(date,.3)
			if who<0: break
			var key:="news_%d_%d"%[who,friends.progress.get(who,{}).get("step",0)]
			assert(deck.LINES.has(key)==(friends.row(who)[2]!="private"))
			if friends.row(who)[2]=="voice":
				assert(friends.row(who)[1]==deck.LINES["friend_voice_%d"%who][0])
			friends.finish(m,who,date)
			assert(friends.choose(date,.3)!=who)
		assert(friends.choose(date,.3)==-1)
	for i in range(3): assert(friends.progress[i].step==4)
	date.day=10
	for i in range(3):
		var next_id:int=friends.choose(date,.3)
		assert(next_id>=0 and deck.LINES.has("news_%d_4"%next_id))
		friends.finish(m,next_id,date)
	assert(friends.choose(date,.3)==-1)
	date.day=14
	for i in 3:
		var who:=int(friends.choose(date,.3))
		assert(who>=0 and deck.LINES.has("news_%d_5"%who))
		friends.finish(m,who,date)
	assert(friends.choose(date,.3)==-1)
	h.switch(c,0)
	h.next_action=1000.
	h.phone.open_chat(h.memory.friends,0)
	assert(h.phone.body.text=="Личное сообщение")
	h.input(c,0)
	assert(h.phone.phase=="inbox")
	for i in range(125): h.tick(c,.05)
	assert(h.memory.friends.progress[0].step==1 and h.phone.phase=="")
	h.phone.open_chat(h.memory.friends,1)
	for i in range(100): h.tick(c,.05)
	assert(h.phone.phase=="compose" and h.memory.friends.progress[1].draft)
	h.input(c,3)
	for i in range(20): h.tick(c,.05)
	assert(h.memory.friends.progress[1].get("step",0)==0)
	h.phone.open_chat(h.memory.friends,1)
	assert(h.phone.saved_draft)
	for i in range(175): h.tick(c,.05)
	assert(h.memory.friends.progress[1].step==1 and not h.memory.friends.progress[1].draft)
	assert(h.phone.phase=="news")
	h.input(c,0)
	assert(h.last_event=="news_1_0")
	for i in range(20): h.tick(c,.05)
	h.memory.friends.progress[2]={"step":2}
	h.phone.open_chat(h.memory.friends,2)
	for i in range(140): h.tick(c,.05)
	assert(h.phone.phase=="record" and h.last_event=="friend_voice_2")
	h.input(c,3)
	assert(h.memory.friends.progress[2].draft)
	for i in range(20): h.tick(c,.05)
	h.phone.open_chat(h.memory.friends,2)
	for i in range(330): h.tick(c,.05)
	assert(h.memory.friends.progress[2].step==3)
	assert(h.phone.phase=="news")
	h.input(c,3)
	assert(h.last_event=="friend_ask")
	for i in range(20): h.tick(c,.05)
	h.chat_delay=1000.
	h.habit_delay=1000.
	h.phone_delay=1000.
	assert(h.memory.deferred_news()=="")
	h.memory.visits+=1
	assert(h.memory.deferred_news()=="news_2_2")
	h.memory.defer_news("news_0_0")
	assert(h.memory.moments.news_queue.size()==1)
	h.proposal="news_2_2"
	h.input(c,0)
	assert(h.memory.deferred_news()=="" and h.last_event=="news_2_2")
	h.memory.visits-=1
	print("FRIENDS_OK")

func check_motion(h):
	var rig=h.actor
	var life=rig.motion.life
	var pose=life.posture
	var peak:=0.
	for mode in range(5):
		life.home_pose=mode
		life.asleep=mode==4
		life.occupied=false
		life.tired=false
		life.mood=.5
		rig.apply_pose(0,0.,0,.02)
		var start:Vector3=rig.point("LHand")
		var travel:=0.
		for k in range(5):
			pose.remaining=8.
			pose.target=pose.POSES[k]
			if mode!=4:
				pose.gesture_delay=0.
				life.feel(["story","laugh","habit_low","habit_work","listen"][k])
			for step in range(50):
				var prev:Vector3=rig.point("LHand")
				rig.apply_pose(0,0.,0,.04)
				peak=maxf(peak,prev.distance_to(rig.point("LHand")))
				travel=maxf(travel,start.distance_to(rig.point("LHand")))
				assert(rig.validate_pose())
				if mode==0:
					for foot in ["LFoot","RFoot"]:
						assert(rig.point(foot).distance_to(rig.rest_point(foot))<.001)
		assert(travel>.04 or mode==4)
	assert(peak<.05)
	print("POSTURE_OK peak wrist displacement per 40ms ",peak)

func finish_walk(c,h):
	assert(h.travel!=null)
	var cap:=1200
	while h.travel and cap>0:
		h.tick(c,.05)
		assert(h.actor.validate_pose())
		cap-=1
	assert(cap>0 and h.actor.motion.life.travel==null)
	assert(h.actor.transform.is_equal_approx(h.Travel.rest(h.mode)))

func check_cues(h,deck):
	var life=h.actor.motion.life
	var cues=life.face_cues
	var was_asleep:bool=life.asleep
	life.asleep=false
	var seen:={}
	for i in range(160):
		var event:="memo_%d_%s"%[164+floori(i/2.),"a" if i%2==0 else "b"]
		assert(deck.LINES.has(event))
		life.feel(event)
		assert(cues.current==i)
		for frame in range(18): cues.tick(.02,life)
		var state:=[cues.brow,cues.lids,cues.lips,cues.gaze,cues.detail,cues.nuance,cues.pose]
		for v in state: assert(v.is_finite())
		assert(not seen.has(cues.KEYS[i]))
		seen[cues.KEYS[i]]=true
		h.actor.apply_pose(0,0.,0,.02)
		assert(h.actor.validate_pose())
	for category in range(16):
		var reply:="reply_%d"%category
		assert(deck.LINES.has(reply) and cues.choose(reply,life)>=0)
	var original:float=life.mood
	var tired:bool=life.tired
	life.tired=false
	life.mood=.8
	assert(cues.choose("laugh",life)==19)
	life.mood=-.6
	assert(cues.choose("laugh",life)==16)
	cues.story=115
	cues.doubts=2
	assert(cues.choose("pause",life)==107)
	life.mood=original
	life.tired=tired
	life.duration=0.
	for frame in range(90): cues.tick(.02,life)
	assert(cues.strength<.001)
	assert(cues.nuance.length()<.002 and cues.pose.length()<.002)
	var glance:=[]
	for recent in [[],["comfort"]]:
		var cue=preload("res://BlancheExpressions.gd").new()
		cue.history={"seen":{},"affection":0,"recent":recent}
		life.duration=4.
		cue.begin("memo_222_b",life)
		for frame in range(84): cue.tick(.02,life)
		glance.append(absf(cue.pose.x))
		cue.begin("memo_226_a",life)
		for frame in range(84): cue.tick(.02,life)
		assert(cue.pose.z>.72)
		cue.begin("memo_218_a",life)
		for frame in range(16): cue.tick(.02,life)
		assert(cue.nuance.w<.01)
		for frame in range(110): cue.tick(.02,life)
		assert(cue.nuance.w>.5)
	assert(glance[1]<glance[0]*.65)
	life.duration=0.
	life.asleep=was_asleep
	print("EXPRESSIONS_OK ",seen.size())

func check_advice(c,h,deck):
	var m=preload("res://BlancheMemory.gd").new()
	m.enabled=false
	for id in m.ADVICE:
		assert(m.advice_question("memo_%d_a"%id)=="")
		for suffix in ["ask","a","b","ra","rb"]:
			assert(deck.LINES.has("advice_%d_%s"%[id,suffix]))
		for branch in ["a","b"]:
			m.advise(id,branch)
			assert(m.due_advice()=="")
			m.visits+=1
			var expected:="advice_%d_r%s"%[id,branch]
			assert(m.due_advice()==expected)
			m.finish_advice(expected)
			assert(m.due_advice()=="")
	m.advise(6,"a")
	m.advise(74,"b")
	m.advise(6,"b")
	var cfg:=ConfigFile.new()
	for field in m.fields(): cfg.set_value("life",field,m.get(field))
	var saved:=ConfigFile.new()
	assert(saved.parse(cfg.encode_to_text())==OK)
	for field in m.fields(): m.set(field,saved.get_value("life",field))
	m.visits+=1
	assert(m.due_advice()=="advice_74_rb")
	m.finish_advice("advice_74_rb")
	assert(m.due_advice()=="")
	m.visits+=1
	assert(m.due_advice()=="advice_6_rb")
	h.switch(c,0)
	h.say(c,"memo_38_b")
	h.wait=-1.
	h.tick(c,.04)
	assert(h.proposal=="advice_38_ask" and "Встать в круг" in h.caption.text)
	h.input(c,3)
	assert(h.last_event=="advice_38_b" and h.memory.due_advice()=="")
	h.memory.visits+=1
	h.switch(c,4)
	h.clock=10.
	h.wait=-1.
	h.tick(c,.04)
	assert(h.memory.due_advice()=="advice_38_rb")
	for attempt in 2:
		h.switch(c,0)
		h.memory.mood=.4
		h.actor.motion.life.mood=.4
		h.clock=10.
		h.wait=-1.
		h.tick(c,.04)
		assert(h.last_event=="advice_38_rb",h.last_event)
		assert(h.memory.due_advice()=="advice_38_rb")
	h.wait=-1.
	h.tick(c,.04)
	assert(h.memory.due_advice()=="" and h.memory.advice["38"].branch=="b")
	h.say(c,"memo_38_b")
	h.wait=-1.
	h.tick(c,.04)
	assert("Поменять ряды ✓" in h.caption.text)
	h.pending=-1.
	h.tick(c,.04)
	assert(h.proposal=="" and h.memory.advice["38"].branch=="b" and not h.memory.advice["38"].pending)
	print("ADVICE_OK")

func check_routes():
	var lag:=0.
	var turn:=0.
	var load_gap:=0.
	var Travel=preload("res://BlancheTravel.gd")
	for house in range(2):
		for a in range(5):
			for b in range(5):
				if a==b: continue
				var walk=Travel.new(a,b,house)
				var prev:Vector3=walk.view(a,house==1).affine_inverse()*walk.rest(a).origin
				var last:=-1
				var anchor:=Vector3.ZERO
				var max_d:=0.
				for i in range(ceili(walk.duration*30.)+1):
					walk.elapsed=minf(walk.duration,i/30.)
					walk.sample()
					assert(walk.frame.is_finite())
					lag=maxf(lag,absf(walk.wrist_lag))
					turn=maxf(turn,absf(walk.turn))
					load_gap=maxf(load_gap,walk.palm_load[0]-walk.palm_load[1])
					assert(absf(walk.bank)<=absf(walk.turn) and absf(walk.turn)<=.761)
					if walk.stride==0.: assert(walk.wrist_lag==0. and walk.turn==0.)
					if not walk.direct and walk.elapsed>=walk.rise_time(a) and walk.elapsed<walk.duration-walk.rise_time(b):
						var planted:Vector3=walk.frame*walk.feet[1-walk.last_step%2]
						if last==walk.last_step: assert(anchor.distance_to(planted)<.0001)
						else: anchor=planted
						last=walk.last_step
					max_d=maxf(max_d,prev.distance_to(walk.frame.origin))
					prev=walk.frame.origin
				assert(max_d<.105,"jump %d %d %d %f"%[house,a,b,max_d])
				assert((walk.view(b,house==1)*walk.frame).is_equal_approx(walk.rest(b)))
	# A stationary player on the long studio corridor must not trap Blanche.
	for reverse in [false,true]:
		for z in [-5.05,-3.9,-2.32]:
			for x in [.48,.91,1.22]:
				var player:=Vector3(x,0,z)
				var trip=Travel.new(1 if reverse else 0,0 if reverse else 1,1,player)
				var eye:=player+Vector3.UP*1.6
				for i in range(ceili(trip.duration*72.)*2):
					trip.sample()
					assert(trip.frame.origin.distance_to(player)>Travel.STOP_RADIUS)
					if trip.elapsed>=trip.duration: break
					trip.elapsed=minf(trip.duration,trip.elapsed+trip.speed_for(eye)/72.)
				assert(trip.elapsed==trip.duration,"Blocked detour "+str(player))
	var crossing=Travel.new(0,1,1)
	crossing.last_step=0
	crossing.frame=Transform3D.IDENTITY
	crossing.steps.assign([crossing.frame,crossing.frame.translated(Vector3(.3,0,0))])
	var close:=Vector3(.36,1.6,0)
	assert(crossing.speed_for(close)==0.)
	for hz in [36,72,90]:
		var dt:=1./float(hz)
		assert(crossing.pace_for(close,dt)==0.)
		var speed:=0.
		for i in range(hz/2):
			var next:float=crossing.pace_for(Vector3(-.36,1.6,0),dt)
			assert(next>=speed and next-speed<=dt*2.81)
			speed=next
		assert(speed==1.)
	assert(crossing.speed_for(Vector3(-.36,1.6,0))==1.)
	for at in [crossing.cut,crossing.landing_time]:
		crossing.elapsed=at
		assert(crossing.speed_for(close)==1.)
	assert(lag>.9 and turn>.5 and load_gap>.2)
	print("ROUTES_OK 40 DETOURS_OK 18")
