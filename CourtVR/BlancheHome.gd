extends Node3D
const PLACES=["Встретиться","Сесть на диван","Чай за столом","Полежать рядом","Спокойной ночи"]
const OPEN=["welcome","sofa","tea","rest","night"]
var phone:=preload("res://BlanchePhone.gd").new()
var phone_delay:=12.
var chat_delay:=8.
var habit_delay:=32.
var mode:=-1
var saved:=Transform3D.IDENTITY
var caption:=Label3D.new()
var actor
var room:=Node3D.new()
var wait:=0.
var decay:=0.
var silence:=0.
var conversation:=""
var queued:=""
var clock:=0.
var status:=""
var sleepy:=false
var previous_view:=Transform3D.IDENTITY

var memory:=preload("res://BlancheMemory.gd").new()
var props:=preload("res://HomeProps.gd").new()
var house:Node3D
var proposal:=""
var advice_playing:=""
var recall_pause:=0.
var pending:=0.
var height:=0.
var launch:=-1.
var jump_delay:=0.
var restock:=""
var invite_time:=0.
var approach:=preload("res://BlancheApproach.gd").new()
var reading:=0.
const EXTRA=["Позвать · Зелинн","Наедине · Бланш","Коллекция · 3D","Шкаф · Примерить"]
const PRIVATE_TOPICS=["private_talk","private_silk","private_joke"]
var private_chat:=false
var wardrobe:=preload("res://BlancheWardrobe.gd").new()
var collection:=preload("res://HomeCollection.gd").new()
var alarm:=preload("res://HomeAlarm.gd").new()
var visitors:=preload("res://HomeVisitors.gd").new()
var balls:=preload("res://HomeBallGame.gd").new()
var house_menu:=false
var house_item:=0
var pending_ball:=-1
var together:=preload("res://BlancheTogether.gd").new()
var routine:=preload("res://BlancheRoutine.gd").new()
var next_action:=0.
var dance_delay:=0.
var next_dance:=0
var music:=preload("res://DanceMusic.gd").new()

func dance():
	actor.motion.life.posture.idle.reset()
	actor.motion.life.study.start_dance(actor,next_dance)
	next_dance=1-next_dance
	dance_delay=150.
	next_action=maxf(next_action,24.)
	silence=maxf(silence,12.)
	phone_delay=maxf(phone_delay,12.)
	chat_delay=maxf(chat_delay,12.)
	habit_delay=maxf(habit_delay,12.)
	height=0.
	launch=-1.
	room_breath.stop()

func build(c):
	var cottage:=memory.house==0
	if not house:
		house=(preload("res://assets/home/cottage.gltf") if cottage else preload("res://assets/studio.gltf")).instantiate()
		add_child(house)
		for part in house.find_children("*","MeshInstance3D",true,false):
			part.cast_shadow=GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
			if c.graphics.balanced:
				part.lod_bias=.4
				if part.name.begins_with("Parallax foliage"): part.hide()
	house.transform=Travel.view(mode,not cottage)
	if mode==2:
		# Low table in the lounge. The existing furniture stays in the baked scene.
		var z:=.74 if cottage else 1.45
		var y:=.241 if cottage else .198
		for s in [-1.,1.]:
			c.oval(room,"eee6d7",s*.3,y+.008,z,.174,.014,.174)
			c.oval(room,"cc8462",s*.3,y+.059,z,.117,.11,.117)
			c.oval(room,"57321f",s*.3,y+.098,z,.095,.01,.095)
	var light:=OmniLight3D.new()
	room.add_child(light)
	light.position=Vector3(.55,2.1,.77)
	light.omni_range=4.
	# Reuse the room light; no additional shadow maps on the headset.
	var hour:int=Time.get_time_dict_from_system().hour
	var daylight:=smoothstep(5.,9.,hour)*(1.-smoothstep(16.,21.,hour))
	actor.motion.life.daylight=0. if mode==4 else daylight
	light.light_color=Color("ffcca1").lerp(Color("fff1dd"),daylight)
	light.light_energy=.32 if mode==4 else lerpf(1.03,1.23,daylight)
	light.light_specular=.59 if mode==4 else .78

const Travel=preload("res://BlancheTravel.gd")
var travel:Travel
var shade:=MeshInstance3D.new()
var curtain:=ShaderMaterial.new()
var arrival:=""

func setup_curtain(cam:Camera3D):
	var shader:=Shader.new()
	shader.code="""shader_type spatial;
render_mode unshaded,cull_disabled,depth_test_disabled,depth_draw_never,fog_disabled;
uniform float fade;
void vertex(){POSITION=vec4(VERTEX.xy,1.,1.);}
void fragment(){ALBEDO=vec3(0.0); ALPHA=fade;}"""
	curtain.shader=shader
	curtain.render_priority=126
	var quad:=QuadMesh.new()
	quad.size=Vector2(2,2)
	shade.mesh=quad
	shade.material_override=curtain
	shade.extra_cull_margin=8.
	shade.cast_shadow=GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	shade.hide()
	cam.add_child(shade)
	shade.position.z=-.5

func move_to(c,index:int,automatic:bool=false):
	if not automatic: routine.cancel()
	var target:=posmod(index,5)
	if target==mode or travel: return
	var blocker:=Vector3.INF
	if c.active:
		blocker=house.to_local(c.get_viewport().get_camera_3d().global_position)
		blocker.y=Travel.anchor(mode,memory.house==1).y
	travel=Travel.new(mode,target,memory.house,blocker)
	phone.close()
	props.clear()
	c.voice.silence()
	room_breath.stop()
	var life=actor.motion.life
	life.touch.reset()
	life.asleep=false
	life.reading=false
	life.occupied=true
	life.reach_out=0.
	life.attention=Vector3.INF
	life.startle=0.
	life.duration=0.
	life.face_cues.current=-1
	life.travel=travel
	caption.text="A  Пропустить переход    B / X  Выход"

func advance_walk(c,dt:float):
	var pace:=1.
	if c.active:
		pace=travel.pace_for(house.to_local(c.get_viewport().get_camera_3d().global_position),dt)
		caption.text=("Пропусти меня, пожалуйста.    " if pace<.05 else "")+"A  Пропустить переход    B / X  Выход"
	travel.elapsed=minf(travel.duration,travel.elapsed+dt*pace)
	var distance:=travel.station_distance()
	if travel.landing_time>0.:
		if not travel.at_landing and travel.elapsed>=travel.landing_time and travel.elapsed<travel.cut:
			travel.at_landing=true
			var station:Transform3D=house.transform*travel.spectator()
			place_view(c,station.origin,station.basis.get_euler().y)
	var fade:=1.-smoothstep(.06,Travel.FADE_TIME,distance)
	shade.visible=fade>.001 and not travel.direct
	curtain.set_shader_parameter("fade",fade)
	if travel.elapsed>=travel.cut and not travel.changed:
		travel.changed=true
		switch(c,travel.end)
	travel.sample()
	actor.transform=house.transform*travel.frame
	actor.motion.life.travel=travel
	actor.apply_pose(0,0.,0,dt)
	if travel.footfall>=0:
		c.motion_audio.lock[0]=0.
		foley(c,0,actor.point("LFoot" if travel.footfall==0 else "RFoot"))
	if travel.elapsed>=travel.duration:
		actor.transform=Travel.rest(mode)
		actor.motion.life.travel=null
		actor.motion.life.face_cues.current=-1
		actor.motion.life.occupied=false
		travel=null
		shade.hide()
		caption.text=""
		if mode!=0: foley(c,3,actor.point("Hips"))
		if pending_ball>=0:
			balls.start(self,pending_ball)
			pending_ball=-1
			wait=0.
		else: say(c,arrival)

func enter(c,index:int):
	memory.enabled=DisplayServer.get_name()!="headless"
	memory.restore()
	together.previous_time=memory.last_time
	topic=clampi(memory.topic,0,Album.TOPICS.size()-1)
	add_child(room_breath)
	add_child(music)
	room_breath.unit_size=.78
	room_breath.max_distance=5.
	memory.visits+=1
	c.voice.dialogue.decks=memory.decks
	c.voice.dialogue.last=memory.last
	if index!=0:
		memory.house=index-1
		memory.place=0
	saved=c.origin.transform
	var camera:Camera3D=c.get_viewport().get_camera_3d()
	previous_view=camera.transform
	c.world.hide()
	c.rig.hide()
	c.dashboard.sprite.hide()
	c.label.hide()
	c.board_node.hide()
	c.breath_player.silence()
	c.motion_audio.silence()
	actor=preload("res://TrainerRig.gd").new()
	add_child(actor)
	if not actor.setup(false,false,true): return false
	apply_style()
	wardrobe.restore(actor,memory)
	add_child(room)
	add_child(props)
	add_child(phone)
	setup_curtain(camera)
	camera.add_child(caption)
	caption.position=Vector3(0,-.31,-1.08)
	caption.font_size=33
	caption.pixel_size=.00061
	caption.outline_size=9
	caption.no_depth_test=true
	caption.render_priority=5
	caption.width=1440
	caption.autowrap_mode=TextServer.AUTOWRAP_WORD_SMART
	switch(c,memory.place)
	var saved_line:String=str(memory.moments.get("unfinished",""))
	if mode!=4 and saved_line.begins_with("memo_") and c.voice.dialogue.LINES.has(saved_line):
		interrupted=saved_line
	return true

func place_view(c,eye:Vector3,yaw:float):
	var cam:Camera3D=c.get_viewport().get_camera_3d()
	if c.active:
		c.origin.transform=Transform3D(Basis(Vector3.UP,yaw-cam.rotation.y),Vector3.ZERO)
		c.origin.global_position+=eye-cam.global_position
	else:
		cam.position=eye
		cam.rotation=Vector3(0,yaw,0)

func switch(c,index:int):
	phone.close()
	advice_playing=""
	var first:=mode<0
	browsing=false
	interrupted=""
	story_id=-1
	tension=0
	cool=0.
	pending_line=""
	senses=preload("res://BlanchePresence.gd").new()
	var woke:=mode==4
	props.clear()
	proposal=""
	restock=""
	invite_time=0.
	next_action=randf_range(13.,22.)
	launch=-1.
	height=0.
	mode=posmod(index,5)
	memory.place=mode
	memory.record("enter" if first else "place",PLACES[mode])
	for n in room.get_children(): n.free()
	build(c)
	balls.arrange(self)
	var life=actor.motion.life
	life.touch.reset()
	life.home_pose=mode
	approach=preload("res://BlancheApproach.gd").new()
	life.posture.approach=approach
	life.reach_out=0.
	life.reading=false
	life.mood=memory.mood
	life.asleep=false
	sleepy=false
	clock=0.
	queued=""
	conversation=""
	actor.transform=Travel.rest(mode)
	var eye:=Vector3(0,1.59,.76)
	var yaw:=0.
	if mode in [1,2]:
		eye=Vector3(.28,1.2,-.43)
		yaw=1.21
	elif mode>=3:
		eye=Vector3(.33,.874,-.46)
		yaw=1.43
	if not travel: actor.apply_pose(0,0.,0,.016)
	place_view(c,eye,yaw)
	c.voice.silence()
	var greeting:String="wake" if woke and mode!=4 else OPEN[mode]

	if first and mode!=4:
		var now:=Time.get_datetime_dict_from_system()
		greeting=together.greeting(memory,now.hour,int(Time.get_unix_time_from_system()))
		if memory.visits>1 and memory.page>0 and memory.page<5: greeting="return_book"
		var today:="%04d-%02d-%02d"%[now.year,now.month,now.day]
		var occasion:=Album.calendar(now)
		if memory.day!=today and occasion!="":
			memory.day=today
			greeting=occasion
	if travel:
		arrival=greeting
		return
	if mode!=0: foley(c,3,actor.point("Hips"))
	if greeting=="return_book":
		proposal="resume_book"
		pending=18.
	say(c,greeting)

func say(c,event:String):
	if c.voice.talking:
		queued=event
		return
	queued=""
	last_event=event
	advice_playing=""
	if event.begins_with("advice_"):
		if event.ends_with("_ask"):
			proposal=event
			pending=22.
		elif event.get_slice("_",2) in ["ra","rb"]:
			advice_playing=event
	var cues=actor.motion.life.face_cues
	cues.history=memory
	cues.story=story_id
	cues.doubts=tension
	var resume:=event==interrupted and interrupted!=""
	status=c.voice.line(event,actor.motion.life,c.history.voice_on(),resume)
	if resume:
		if event.begins_with("memo_"): memory.moments.erase("unfinished")
		interrupted=""
	memory.record(event,status)
	actor.motion.life.mood=memory.mood
	wait=maxf(3.1,status.length()*.077)
	actor.motion.life.duration=maxf(actor.motion.life.duration,wait)
	silence=randf_range(25.,45.)
	if event in ["story","hard"]: conversation=event
	elif event in ["comfort","listen","laugh"]: conversation=""

func update_routine(c,life,dt:float):
	# After arrival let the greeting finish before taking a book or drink.
	var available:bool=(mode!=4 and not browsing and cool<=0. and story_id<0 and not life.touch.active
		and invite_time<=0. and approach.phase==0. and approach.weight==0. and life.reach_out<.01
		and phone.phase=="" and props.stage=="" and pending_line=="" and queued==""
		and interrupted=="" and proposal=="" and conversation=="" and restock==""
		and not senses.close and launch<0. and not life.asleep)
	var quiet:bool=not c.voice.talking and wait<=0. and life.duration<=0.
	if routine.after_walk!="" and available and not quiet:
		return
	if routine.ready(dt,available and quiet,senses.visible):
		if routine.after_walk!="":
			var activity:=routine.after_walk
			routine.after_walk=""
			if activity=="dance": dance()
			elif activity in ["tea","breakfast","clean"]: props.prepare(c,activity)
			elif activity=="book": start_reading(c)
			else: props.soda(memory.drink,false)
		elif routine.action!="":
			start_activity(c)
		else:
			routine.preview(routine.choose(mode,late,memory.mood,memory.page))

func start_activity(c):
	var target:=routine.commit(mode)
	next_action=randf_range(26.,39.)
	silence=maxf(silence,16.)
	if mode!=target: move_to(c,target,true)

func end_pair(c):
	together.panel=""
	together.quiet=0.
	together.kiss_wait=0.
	c.voice.silence()
	wait=0.
	queued=""
	silence=maxf(silence,18.)
	next_action=maxf(next_action,14.)
	phone_delay=maxf(phone_delay,9.)
	chat_delay=maxf(chat_delay,9.)

func pair_input(c,code:int):
	if code==2:
		c.close_home()
		return
	if together.quiet>0.:
		if code in [0,3,7]: end_pair(c)
		return
	match together.panel:
		"question":
			if code==7:
				end_pair(c)
			elif code in [0,3]:
				var branch:="a" if code==0 else "b"
				c.voice.silence()
				together.remember(memory,together.cursor,branch)
				together.panel="reply"
				if together.cursor==5: together.date=0 if branch=="a" else 1
				if together.cursor==15 or (together.cursor==2 and branch=="a"): together.date=2
				if together.cursor==4: together.date=4
				say(c,"us_%d_%s"%[together.cursor,branch])
		"reply":
			if code==3: end_pair(c)
			elif code in [0,7]:
				c.voice.silence()
				if code==7: together.panel="dates"
				else: together.open(memory)
		_:
			if code==3: end_pair(c)
			elif code==7: together.cycle(memory)
			elif code in [4,5,8,9]: together.scroll(memory,1 if code in [4,9] else -1)
			elif code==0 and together.panel=="topics":
				together.panel="question"
				say(c,"us_%d_q"%together.cursor)
			elif code==0 and together.panel=="dates":
				end_pair(c)
				together.choose_date(memory)
				match together.date:
					0:
						invite_time=6.
						if mode==0: approach.invite()
						say(c,"gentle")
					1:
						together.quiet=60.
						say(c,"us_pause")
					2:
						if mode==0: dance()
						else:
							routine.preview("stand")
							start_activity(c)
							routine.after_walk="dance"
							routine.remaining=1.2
					4:
						actor.motion.life.duration=0.
						together.kiss_wait=10.
						together.quiet=10.
					3:
						routine.preview("book")
						start_activity(c)

const LOOKS=["Молочный","Лаванда","Мята","Пудра","Небесный","Графит"]
const HAIR_STYLES=["Хвост","Высокий хвост","Хвост набок","Низкий хвост","На другое плечо","Высоко набок","Низко набок"]
func apply_style():
	var tint:Vector3=[Vector3.ONE,Vector3(.63,.48,.94),Vector3(.34,.86,.74),Vector3(.94,.49,.56),Vector3(.36,.61,.93),Vector3(.13,.14,.17)][memory.moments.get("kit",0)]
	actor.motion.body.set_shader_parameter("kit_tint",tint)
	actor.motion.face.set_shader_parameter("kit_tint",tint)
	actor.motion.hair_style=int(memory.moments.get("style",0))

func open_house(c):
	c.voice.silence()
	room_breath.stop()
	routine.cancel()
	browsing=false
	house_menu=true
	wait=0.
	queued=""
	together.panel=""

func house_input(c,code:int):
	if code==2:
		c.close_home()
		return
	if code==3 or code==10:
		house_menu=false
		return
	if code==7:
		house_menu=false
		together.open(memory)
		return
	if code in [4,5,8,9]:
		house_item=posmod(house_item+(1 if code in [4,9] else -1),20+EXTRA.size())
	if code!=0: return
	if house_item in [15,16]:
		var look:="kit" if house_item==15 else "style"
		memory.moments[look]=(int(memory.moments.get(look,0))+1)%(LOOKS.size() if house_item==15 else HAIR_STYLES.size())
		apply_style()
		memory.record("look",look)
		return
	if house_item>=20:
		house_menu=false
		match house_item:
			23: wardrobe.open(actor)
			20: visitors.begin(self,c,visitors.ZELINNE)
			21:
				private_chat=true
				var turn:=posmod(int(memory.moments.get("private_turn",0)),PRIVATE_TOPICS.size())
				memory.moments["private_turn"]=(turn+1)%PRIVATE_TOPICS.size()
				say(c,PRIVATE_TOPICS[turn])
			22:
				collection.show_item(c.get_viewport().get_camera_3d(),0)
				house_menu=collection.model==null
		return
	if house_item>=17:
		house_menu=false
		routine.preview(["breakfast","tea","clean"][house_item-17])
		start_activity(c)
		return
	if house_item>=13:
		var key:="visits_on" if house_item==13 else "dark_on"
		memory.moments[key]=not memory.moments.get(key,true)
		memory.record("house_setting",key)
		return
	house_menu=false
	if house_item<5:
		if mode!=0:
			pending_ball=house_item
			move_to(c,0)
		else: balls.start(self,house_item)
	elif house_item>=10: start_alarm(c,house_item-5)
	else: visitors.begin(self,c,house_item-5)

func house_caption()->String:
	var title:=""
	if house_item<5: title="Мяч · "+balls.LABELS[house_item]
	elif house_item<13: title=("Позвать · " if house_item<10 else "Погасить свет · ")+visitors.NAMES[house_item-5]
	elif house_item==15: title="Форма · "+LOOKS[memory.moments.get("kit",0)]
	elif house_item==16: title="Волосы · "+HAIR_STYLES[memory.moments.get("style",0)]
	elif house_item>=20: title=EXTRA[house_item-20]
	elif house_item>=17: title=["Приготовить завтрак","Заварить чай","Протереть стол"][house_item-17]
	else:
		var key:="visits_on" if house_item==13 else "dark_on"
		title=("Гости" if house_item==13 else "Отключения света")+" · "+("Вкл" if memory.moments.get(key,true) else "Выкл")
	return "Дом  %d / %d   ‹ %s ›\nКурки  Листать    A  Выбрать    Y  Закрыть"%[house_item+1,20+EXTRA.size(),title]

func start_alarm(c,id:int):
	alarm.threat.concurrent=true
	alarm.begin(self,c,id)

func input(c,code:int):
	if wardrobe.active:
		if code==2: c.close_home()
		else:
			wardrobe.input(actor,memory,code)
			house_menu=not wardrobe.active
		return
	if alarm.threat.id>=0:
		if code==2: c.close_home()
		elif code in [0,3]: alarm.finish(self,c)
		return
	if collection.model or private_chat:
		if code==2:
			c.close_home()
		elif collection.model:
			if code in [3,10]:
				collection.close()
				house_menu=true
			elif code==0: collection.rotating=not collection.rotating
			elif code in [4,5,8,9]: collection.show_item(c.get_viewport().get_camera_3d(),1 if code in [4,9] else -1)
		elif code in [3,10] or (code==0 and last_event not in PRIVATE_TOPICS):
			c.voice.silence()
			private_chat=false
			house_menu=true
			wait=0.
		elif code in [0,4,5] and last_event in PRIVATE_TOPICS:
			c.voice.silence()
			memory.moments["private_pause"]=code!=0
			if last_event=="private_silk" and code==0: memory.moments["silk_visit"]=memory.visits
			say(c,"private_more_"+last_event.get_slice("_",1) if code==0 else "private_stop")
		return
	if house_menu:
		house_input(c,code)
		return
	if visitors.id>=0:
		if code==10 and visitors.phase in ["chat","reply"]:
			visitors.scare_after=INF
			start_alarm(c,[5,6,7].pick_random())
		else: visitors.input(self,c,code)
		return
	if balls.index>=0:
		if code==2: c.close_home()
		elif code==3: balls.finish(self)
		elif code in [4,5]: balls.change_style(self,1 if code==4 else -1)
		elif code==0:
			var eye:Camera3D=c.get_viewport().get_camera_3d()
			balls.guided(actor.skeleton.to_local(eye.global_position))
		return
	if browsing and code==10 and not travel and mode!=4:
		open_house(c)
		return
	if together.panel=="album" and code==7:
		open_house(c)
		return
	if together.panel!="" or together.quiet>0.:
		pair_input(c,code)
		return
	if browsing and code==7 and not travel and mode!=4:
		if actor.motion.life.touch.active or actor.motion.life.study.index>=0: return
		c.voice.silence()
		room_breath.stop()
		browsing=false
		queued=""
		wait=0.
		together.open(memory)
		return
	if not travel and routine.action!="":
		if code==0:
			start_activity(c)
			return
		if code==3 and routine.action=="book": routine.book_pause=120.
		routine.cancel()
		if code==3: return
	if not travel and routine.after_walk!="": routine.cancel()
	if not travel and code!=2 and (invite_time>0. or approach.phase>0.):
		if code==3: invite_time=0.
		return
	if not travel and mode==0 and code!=2:
		var study=actor.motion.life.study
		if study.index>=0:
			if study.leaving: return
			if study.routine>=0:
				if code in [3,10]: study.close(actor)
				return
			if study.index>=200:
				var start:=200 if study.index<205 else 205
				match code:
					0: study.select(actor,study.index+(5 if start==200 else -5))
					4,5: study.select(actor,start+posmod(study.index+(1 if code==4 else -1),5))
					3,6,10: study.close(actor)
				return
			match code:
				6: study.select(actor,200)
				7: dance()
				0: study.select(actor,((study.index/10+1)*10)%200)
				4,5: study.select(actor,posmod(study.index+(1 if code==4 else -1),200))
				3,10: study.close(actor)
			return
		if code==10 and balls.left_near: return
		if code==10 and phone.phase=="" and props.stage in ["","down"] and not actor.motion.life.touch.active:
			c.voice.silence()
			room_breath.stop()
			actor.motion.life.posture.idle.reset()
			study.select(actor,0)
			return
	if travel:
		if code==2: c.close_home()
		elif code==0:
			travel.elapsed=travel.duration
			advance_walk(c,.016)
		return
	if phone.friend_id>=0 and code in [0,3,6,7,8,9]:
		if phone.phase=="news" and code in [0,3]:
			c.voice.silence()
			phone.change("lower")
			if code==0:
				memory.heard_news(phone.news_key)
				say(c,phone.news_key)
			else: memory.record("news_deferred")
		elif code==3 and phone.phase in ["inbox","compose","record"]:
			if phone.phase=="record": c.voice.silence()
			phone.change("lower")
			memory.record("friend_defer")
		return
	if code in [6,7] and phone.phase!="": phone.close()
	if code==2:
		c.close_home()
	elif code in [8,9]: browse(1 if code==9 else -1)
	elif code in [4,5]: move_to(c,mode+(1 if code==4 else -1))
	elif code==0 or code==3:
		if mode==4:
			move_to(c,3)
		elif cool>0.: return
		elif phone.phase in ["read","ask"]:
			if c.voice.talking: c.voice.silence()
			wait=0.
			if code==3:
				phone.change("lower")
				story_id=-1
			else:
				story_id=phone.id
				phone.change("show")
				say(c,"memo_%d_a"%story_id)
		elif browsing:
			if code==3: browsing=false
			else: answer(c,0)
		elif interrupted!="" and code==0:
			if pending_line!=interrupted: plan(interrupted,.38)
		elif story_id>=0: answer(c,code)
		elif proposal!="":
			var chosen:=proposal
			proposal=""
			if chosen.begins_with("advice_"):
				var id:=int(chosen.get_slice("_",1))
				var branch:="a" if code==0 else "b"
				memory.advise(id,branch)
				c.voice.silence()
				say(c,"advice_%d_%s"%[id,branch])
				return
			if chosen.begins_with("news_"):
				c.voice.silence()
				if code==0:
					memory.heard_news(chosen)
					say(c,chosen)
				else: memory.record("news_deferred")
				return
			if code==3:
				if chosen=="resume_book": routine.book_pause=120.
				say(c,"decline")
			else:
				memory.record("accepted",chosen)
				match chosen:
					"ball_invite","ball_rematch":
						c.voice.silence()
						wait=0.
						balls.serve(self)
					"invite_sofa": move_to(c,1)
					"invite_rest": move_to(c,3)
					"invite_hug":
						invite_time=6.
						if mode==0: approach.invite()
						say(c,"gentle")
					"resume_book":
						if mode==0:
							routine.preview("book")
							start_activity(c)
						else: start_reading(c)
					"invite_read": start_reading(c)
					"invite_soda":
						conversation="drink"
						wait=9.
		elif conversation=="drink":
			conversation=""
			memory.drink="Pepsi" if code==0 else "Coca-Cola"
			props.soda(memory.drink,true)
			say(c,"offer")
		elif props.stage=="book":
			if code==3:
				routine.book_pause=120.
				props.clear()
			else: read_next(c)
		elif conversation=="hard": say(c,"comfort")
		elif conversation=="story": say(c,"laugh" if code==3 else "listen")
		elif code==3: say(c,"hard")
		else: browse(0)
	elif code==6:
		story_id=-1
		browsing=false
		pending_line=""
		if mode==4: return
		if props.stage=="book": props.clear()
		elif mode in [1,2,3]: start_reading(c)
	elif code==7 and mode<3:
		story_id=-1
		browsing=false
		pending_line=""
		props.clear()
		proposal=""
		conversation="drink"
		say(c,"invite_soda")

func start_reading(c):
	routine.book_pause=0.
	proposal=""
	conversation=""
	props.book(c)
	if memory.page>=5: memory.page=0
	read_next(c)

func read_next(c):
	if c.voice.talking:
		reading=.4
		return
	if memory.page>=5:
		props.clear()
		say(c,"book_end")
		return
	var key:String=["read","page_b","page_c","page_d","page_e"][memory.page]
	memory.page+=1
	say(c,key)
	reading=wait+3.2

func jump(y:float,dt:float)->bool:
	jump_delay=maxf(0.,jump_delay-dt)
	if height==0.: height=y
	if launch<0.:
		if y-height>.105 and jump_delay<=0.: launch=0.
		else: height=lerpf(height,y,1.-exp(-dt*2.6))
	else:
		launch+=dt
		if launch>.87 or y<height+.045:
			var ok:=launch>.115 and launch<.86 and y<height+.045
			launch=-1.
			if ok: jump_delay=5.
			return ok
	return false

func move_viewer(c,cam:Camera3D,dt:float):
	if c.active and mode==0:
		var stick:Vector2=c.right_hand.get_vector2("primary")
		if stick.length()>.22:
			var delta:=Vector3(stick.x,0,-stick.y)*minf(dt,.05)*.8
			var next:Vector3=cam.global_position+delta
			var width:=.48 if memory.house==0 else 1.65
			if Vector2(next.x,next.z).length()>.30 and absf(next.x)<width and next.z>-.93 and next.z<1.32: c.origin.position+=delta

func tick(c,dt:float):
	var study=actor.motion.life.study
	if study.index>=0:
		if study.routine>=0:
			var eye:Camera3D=c.get_viewport().get_camera_3d()
			move_viewer(c,eye,dt)
			study.observe(actor,eye.global_position,-eye.global_basis.z,dt)
		var finale:bool=study.routine>=0 and study.part==4
		if c.active:
			var palms:=[Vector3.INF,Vector3.INF]
			c.player_hands.sample(c.history.hands_on())
			for i in 2:
				if c.player_hands.valid[i]:
					palms[i]=actor.skeleton.to_local(c.player_hands.to_global(c.player_hands.palms[i]))
			var ready:bool=study.settled() and study.routine<0 and study.exercise_id()<0 and not c.voice.talking
			var hit:String=actor.motion.life.touch.playful(actor,palms,minf(dt,.05),ready)
			if hit in ["hem","knee_stroke"]: say(c,"hem_flirt" if hit=="hem" else "knee_flirt")
		caption.text=study.tick(actor,dt)
		if last_event in ["hem_flirt","knee_flirt"]:
			wait-=dt
			c.voice.follow(dt,actor,"",false,c.history.voice_on())
			if wait>0. or c.voice.talking: caption.text=status+"\n"+caption.text
		var local_head:Vector3=c.get_viewport().get_camera_3d().position
		caption.text+=music.follow(study,local_head.x,c.history.option(3))
		if finale and study.leaving and study.part==5:
			if c.history.option(3) and music.score>0:
				var best:int=memory.moments.get("best_dance",0)
				memory.moments["best_dance"]=maxi(best,music.score)
				queued="dance_best" if music.score>best else "dance_done_pair"
			memory.record("dance_done",str(music.score))
		var phase:float=actor.motion.breath_phase
		if phase>=0. and c.history.sound_on():
			var half:=int(phase>=.5)
			room_breath.global_position=actor.skeleton.to_global(actor.point("Head"))
			if half!=breath_half:
				room_breath.stream=(c.breath_player.INHALE if half==0 else c.breath_player.EXHALE).pick_random()
				room_breath.pitch_scale=clampf(4./study.breath_period(),.81,1.15)
				room_breath.volume_db=-25.+4.*actor.motion.exertion
				room_breath.play()
			breath_half=half
		else:
			room_breath.stop()
			breath_half=-1
		return
	if travel:
		advance_walk(c,dt)
		return
	var life=actor.motion.life
	var cam:Camera3D=c.get_viewport().get_camera_3d()
	if wardrobe.active:
		wardrobe.tick(actor,dt)
		actor.apply_pose(0,0.,0,dt)
		caption.text=wardrobe.caption()
		return
	if collection.model or private_chat:
		actor.apply_pose(0,0.,0,dt)
		if collection.model:
			caption.text=collection.tick(dt)
		else:
			c.voice.follow(dt,actor,"",false,c.history.voice_on())
			caption.text=status+"\n"+("A  Расскажи ещё    Курок  Сменить тему    Y  Назад" if last_event in PRIVATE_TOPICS else "A / Y  Назад")
		return
	if house_menu:
		actor.apply_pose(0,0.,0,dt)
		caption.text=house_caption()
		return
	if alarm.threat.id>=0:
		alarm.tick(self,c,dt,to_local(cam.global_position))
		c.voice.follow(dt,actor,"",false,c.history.voice_on())
		return
	if visitors.id>=0:
		if visitors.phase in ["chat","reply"] and memory.moments.get("dark_on",true):
			visitors.dark_delay-=dt
			visitors.scare_after-=dt
			if minf(visitors.dark_delay,visitors.scare_after)<=0.:
				visitors.scare_after=INF
				start_alarm(c,[5,6,7].pick_random())
				return
		visitors.tick(self,c,dt,to_local(cam.global_position))
		c.voice.follow(dt,actor,"",false,c.history.voice_on())
		actor.apply_pose(0,0.,0,dt)
		return
	if together.panel!="":
		life.occupied=false
		life.reading=false
		life.attention=Vector3.INF
		c.voice.follow(dt,actor,"",false,c.history.voice_on())
		actor.apply_pose(0,0.,0,dt)
		caption.text=together.caption(memory,status)
		return
	clock+=dt
	wait-=dt
	silence-=dt
	pending-=dt
	recall_pause=maxf(0.,recall_pause-dt)
	invite_time-=dt
	next_action-=dt
	dance_delay=maxf(0.,dance_delay-dt)
	move_viewer(c,cam,dt)
	var points:=[Vector3.INF,Vector3.INF]
	var closed:=[false,false]
	var viewer:Vector3=actor.skeleton.to_local(cam.global_position)
	if c.active:
		c.player_hands.sample(c.history.hands_on())
		for i in range(2):
			if c.player_hands.valid[i]:
				points[i]=actor.skeleton.to_local(c.player_hands.to_global(c.player_hands.palms[i]))
				closed[i]=c.player_hands.closed[i]
	var available:bool=(mode<4 and not life.touch.active and not browsing and pending_line=="" and queued=="" and not life.asleep
		and not c.voice.talking and wait<=0. and phone.phase=="" and props.stage=="" and proposal=="" and not sleepy
		and conversation=="" and interrupted=="" and story_id<0 and cool<=0. and together.quiet<=0.
		and invite_time<=0. and approach.phase==0. and approach.weight==0. and routine.action=="" and routine.after_walk=="")
	if balls.index<0 and c.active:
		balls.pickup(self,c,points,closed,available,-cam.global_basis.z)
		if travel: return
	if balls.index>=0:
		balls.tick(self,c,points,closed,viewer,dt)
		c.voice.follow(dt,actor,"",false,c.history.voice_on())
		return
	if c.active:
		life.touch.update(actor,minf(dt,.05),points,closed if props.stage=="" else [false,false],viewer)
		var contact:String=life.touch.playful(actor,points,minf(dt,.05),mode<4 and cool<=0. and not life.touch.active and life.touch.response=="" and not browsing and phone.phase=="" and conversation=="" and props.stage=="")
		if available and contact in ["hem","knee_stroke"]:
			say(c,"hem_flirt" if contact=="hem" else "knee_flirt")
		if life.touch.response!="" and together.quiet>0.:
			memory.record(life.touch.response)
			life.mood=memory.mood
		if life.touch.response!="" and mode!=4 and cool<=0. and together.quiet<=0.:
			proposal=""
			if life.touch.hugging or life.touch.caress>0.: props.clear()
			say(c,"comfort" if conversation=="hard" else life.touch.response)
	if life.touch.hugging: invite_time=0.
	signals(c,dt,cam,viewer,points)
	if mode==0:
		var free:bool=(senses.visible and not life.touch.active and not life.tired and not life.asleep
			and not c.voice.talking and life.duration<=0. and life.stretch<.01 and not browsing
			and approach.phase==0. and invite_time<=0. and life.reach_out<.01 and cool<=0.
			and phone.phase=="" and props.stage=="" and proposal=="" and pending_line==""
			and story_id<0 and conversation=="" and interrupted=="")
		approach.offer(actor,viewer,points,closed,free,memory.mood,dt)
	life.posture.idle.observe(viewer,senses.visible,points,closed,dt)
	if (life.touch.active or (phone.friend_id>=0 and senses.close)) and phone.phase!="":
		if phone.phase=="record" and last_event.begins_with("friend_voice_"): c.voice.silence()
		if phone.phase=="read": story_id=-1
		phone.close()
	match phone.update(dt,c.voice.talking):
		"draft":
			memory.friends.draft(memory,phone.friend_id)
			phone.compose()
		"record":
			phone.change("record")
			phone.foot.text="Запись голосового"
			phone.display.render_target_update_mode=SubViewport.UPDATE_ONCE
			say(c,"friend_voice_%d"%phone.friend_id)
		"news": say(c,"friend_ask")
		"private","send":
			var step:int=memory.friends.progress.get(phone.friend_id,{}).get("step",0)
			phone.news_key="news_%d_%d"%[phone.friend_id,step] if phone.method!="private" else ""
			memory.defer_news(phone.news_key)
			memory.friends.finish(memory,phone.friend_id,Time.get_datetime_dict_from_system())
			life.mood=memory.mood
			if phone.method=="private": phone.change("lower")
			else: phone.receipt()
		"ask": say(c,"phone_ask")
		"tell": say(c,"memo_%d_a"%phone.id)
	if phone.gaze.is_finite(): life.attention=phone.gaze
	if together.quiet>0.:
		life.occupied=false
		life.reading=false
		together.quiet=maxf(0.,together.quiet-dt)
		if together.kiss_wait>0.:
			together.kiss_wait=maxf(0.,together.kiss_wait-dt)
			if senses.visible and not life.touch.active and not life.tired and life.mood>-.15 and life.duration<=0. and life.beat<0.:
				life.sequence+=posmod(-life.sequence,3)
				life.cooldown=0.
				life.contact=.69
			if life.beat>0. and life.sequence%3==0:
				together.kiss_wait=0.
				together.quiet=4.
		c.voice.follow(dt,actor,"",false,c.history.voice_on())
		actor.apply_pose(0,0.,0,dt)
		if together.kiss_wait>0.:
			caption.text="Давай чуть позже    Y  Закончить" if life.tired or life.mood<=-.15 else "Посмотри на Бланш    Y  Закончить"
		elif together.date==4: caption.text=""
		else: caption.text=(status if wait>0. else "")+"\nТихая минута    Y  Закончить" if together.quiet>0. else ""
		return
	if mode!=4 and not c.voice.talking and phone.phase=="":
		phone_delay-=dt
		chat_delay-=dt
		habit_delay-=dt
	if cool>0.:
		cool-=dt
		if cool<=0.:
			tension=0
			plan("repair",.5)
	if pending_line!="":
		line_delay-=dt
		if line_delay<=0. and not c.voice.talking:
			say(c,pending_line)
			pending_line=""
	if mode==0 and cool<=0. and phone.friend_id<0 and jump(cam.global_position.y,dt) and not life.touch.hugging:
		say(c,"jump" if memory.jumps==0 or randf()<.54 else "again")
	if proposal!="" and pending<0.:
		if proposal=="resume_book": routine.book_pause=120.
		proposal=""
		if mode!=4 and not c.voice.talking: plan("quiettime",.55)
	if mode!=4 and not c.voice.talking and wait<0.:
		decay+=dt
		if decay>10.:
			decay=0.
			memory.mood=lerpf(memory.mood,.26,.085)
			life.mood=memory.mood
	if mode==0: balls.cooldown-=dt
	# Keep the outcome pending if the player leaves or interrupts before it finishes.
	if advice_playing!="" and interrupted=="" and not c.voice.talking and wait<=0.:
		memory.finish_advice(advice_playing)
		recall_pause=22.
		advice_playing=""
	if available and not c.voice.talking and wait<=0. and not life.touch.active and queued=="" and pending_line=="" and not senses.close:
		var question:=memory.advice_question(last_event)
		var outcome:=memory.due_advice() if recall_pause<=0. and clock>9. and senses.visible and life.mood>-.25 else ""
		if question!="":
			say(c,question)
			available=false
		elif outcome!="":
			say(c,outcome)
			phone_delay=maxf(phone_delay,18.)
			next_action=maxf(next_action,15.)
			available=false
	var visitor_id:=visitors.due(memory,mode,dt,available and not life.touch.active and senses.visible and not senses.close and not c.voice.talking and wait<=0. and phone.phase=="" and memory.due_line()=="" and together.due(memory)=="",available)
	if visitor_id>=0:
		if visitor_id in [5,6,7]: start_alarm(c,visitor_id)
		else: visitors.begin(self,c,visitor_id)
		return
	update_routine(c,life,dt)
	if travel or study.index>=0: return
	if not c.voice.talking:
		if queued!="": say(c,queued)
		elif phone.phase!="": pass
		elif mode==4 and clock>4.:
			life.asleep=true
			sleepy=true
		elif props.stage=="book":
			reading-=dt
			if reading<=0.: read_next(c)
		elif routine.action!="" or routine.after_walk!="": pass
		elif invite_time>0. or approach.phase>0. or approach.weight>0.: pass
		elif mode!=4 and not browsing and cool<=0. and story_id<0 and pending_line=="" and not life.touch.active and proposal=="" and conversation=="" and props.stage in ["","down"] and wait<0.:
			var recall:=memory.due_line() if recall_pause<=0. and senses.visible and not senses.close and interrupted=="" and invite_time<=0. and props.stage=="" else ""
			var personal:=together.due(memory) if recall_pause<=0. and senses.visible and not senses.close and interrupted=="" and props.stage=="" else ""
			if interrupted.begins_with("memo_") and senses.visible and not senses.close and clock>9.:
				say(c,interrupted)
			elif personal!="" and (recall=="" or memory.visits%2==0):
				if memory.due_advice()!="": recall_pause=22.
				together.consume(memory,personal)
				say(c,personal)
				phone_delay=maxf(phone_delay,18.)
				next_action=maxf(next_action,15.)
			elif recall!="":
				if memory.due_advice()!="": recall_pause=22.
				memory.consume_line(recall)
				say(c,recall)
				phone_delay=maxf(phone_delay,18.)
				next_action=maxf(next_action,15.)
			elif clock>12. and senses.visible and not senses.close and interrupted=="" and props.stage=="" and memory.deferred_news()!="":
				proposal=memory.deferred_news()
				memory.moments["news_visit"]=memory.visits
				pending=16.
				say(c,"friend_ask")
			elif (mode==0 and balls.cooldown<=0. and available and not late and memory.mood>=.05
					and not life.tired and not senses.close and senses.visible and viewer.z>.53
					and absf(viewer.x)<.56 and restock=="" and life.duration<=0. and launch<0.):
				proposal=balls.suggest(memory)
				say(c,proposal)
				pending=16.
				next_action=25.
			elif restock!="" and props.stage=="":
				props.soda(restock,false)
				restock=""
			elif chat_delay<=0. and props.stage=="" and invite_time<=0. and interrupted=="" and not senses.close:
				chat_delay=randf_range(82.,115.)
				var friend:=memory.friends.choose(Time.get_datetime_dict_from_system(),memory.mood)
				if friend>=0 and memory.mood>=-.25:
					phone.open_chat(memory.friends,friend)
					phone_delay=maxf(phone_delay,40.)
					next_action=maxf(next_action,18.)
				elif memory.mood<-.25 and "habit_low" not in memory.recent: say(c,"habit_low")
			elif habit_delay<=0. and senses.visible and props.stage=="" and interrupted=="" and invite_time<=0.:
				habit_delay=randf_range(135.,195.)
				var habit:=memory.habit(Time.get_datetime_dict_from_system())
				if not habit in memory.recent: say(c,habit)
			elif phone_delay<=0. and memory.mood>=-.25 and not late and props.stage=="" and invite_time<=0. and interrupted=="":
				phone_delay=randf_range(55.,95.)
				next_action=randf_range(20.,32.)
				phone.start(Album.pick(memory,[14,16].pick_random()),true)
				memory.record("phone_read",str(phone.id))
			elif next_action<=0.:
				next_action=randf_range(24.,42.)
				if routine.book_pause<=0. and not senses.visible and mode in [1,2,3] and props.stage=="": start_reading(c)
				elif not senses.visible: pass
				elif (mode==0 and dance_delay<=0. and not late and memory.mood>=.1
						and not senses.close and Vector2(viewer.x,viewer.z).length()>.7
						and viewer.z>.5 and props.stage=="" and interrupted==""
						and invite_time<=0. and life.reach_out<.01 and life.duration<=0.
						and not life.tired and not life.speaking and launch<0.):
					dance()
					return
				elif (not together.suggested and memory.visits>=2 and memory.mood>.14
						and interrupted=="" and props.stage=="" and memory.shared.size()<together.STORIES.size()):
					room_breath.stop()
					together.suggested=true
					together.open(memory)
					together.panel="question"
					say(c,"us_%d_q"%together.cursor)
					return
				elif memory.mood<-.34 and randf()<.42: say(c,"quiet")
				elif mode==2 and randf()<.49: props.soda(memory.drink,false)
				elif routine.book_pause<=0. and mode==1 and randf()<.24: start_reading(c)
				else:
					proposal=memory.suggest(mode)
					if proposal=="invite_read" and routine.book_pause>0.:
						proposal=""
					else:
						say(c,proposal)
						pending=15.
			elif silence<=0. and senses.visible and props.stage=="":
				if mode==3 or late or memory.mood<-.25: say(c,"quiet")
				else:
					topic=randi_range(0,18)
					answer(c,0)
	c.voice.follow(dt,actor,"",false,c.history.voice_on())
	if c.voice.talking and room_breath.playing: room_breath.stop()
	life.object_grip=props.stage
	life.reading=props.stage=="book"
	life.occupied=phone.phase!="" or props.stage not in ["","down"]
	life.tired=late or memory.mood<-.34
	life.reach_out=lerpf(life.reach_out,1. if invite_time>0. and not life.touch.active else 0.,1.-exp(-dt*5.))
	actor.apply_pose(0,0.,0,dt)
	phone.animate(actor,viewer)
	var result:=props.animate(actor,dt,points,closed,viewer)
	if result=="take":
		restock=memory.drink
		say(c,"take")
	elif result=="sip":
		foley(c,1,actor.point("Head"))
		say(c,"sip")
	elif result=="drop":
		foley(c,2,actor.skeleton.to_local(props.item.global_position))
		life.attention=actor.skeleton.to_local(props.item.global_position)
		senses.attention=life.attention
		senses.held=1.35
		life.startle=.58
		memory.record(result,str(props.item.global_position.snapped(Vector3.ONE*.1)))
		say(c,"drop")
	elif result!="": memory.record(result)
	var prompt:="A  Поговорить    Y  Как ты?"
	if conversation=="hard": prompt="A  Поддержать"
	if conversation=="story": prompt="A  Выслушать    Y  Пошутить"
	if conversation=="drink": prompt="A  Пепси    Y  Кола"
	if proposal!="": prompt="A  Давай    Y  Позже"
	if proposal.begins_with("advice_"):
		var key:=proposal.get_slice("_",1)
		var choices:Array=memory.ADVICE[int(key)]
		var prior=memory.advice.get(key,{})
		var branch:String=str(prior.get("branch","")) if prior is Dictionary else ""
		prompt="%s    A  %s%s    Y  %s%s"%[choices[0],choices[1]," ✓" if branch=="a" else "",choices[2]," ✓" if branch=="b" else ""]
	if proposal in ["ball_invite","ball_rematch"]:
		prompt="%s · Цель %d подряд    A  Давай    Y  Позже"%[balls.LABELS[balls.offer],balls.goal]
	if proposal.begins_with("news_"): prompt="Новости · "+memory.friends.NAMES[int(proposal.get_slice("_",1))]+"    A  Расскажи    Y  Потом"
	if proposal=="resume_book": prompt="A  Продолжить книгу    Y  Позже"
	if props.stage=="book": prompt="A  Дальше    Y  Закрыть"
	if props.stage=="offer": prompt="Возьми банку хватом или щипком"
	if story_id>=0: prompt="A  А дальше?    Y  Да ладно?"
	if story_id>=164: prompt="A  Я слушаю    Y  Сомневаюсь"
	if story_id in phone.CHOICES: prompt="A  %s    Y  %s"%phone.CHOICES[story_id]
	if phone.phase in ["read","ask"]: prompt="A  Покажи    Y  Потом"
	if phone.friend_id>=0:
		prompt="Y  Отложить" if phone.phase in ["compose","inbox","record"] else ""
	if phone.phase=="news": prompt="A  Расскажи    Y  Потом"
	if browsing: prompt="‹ "+Album.TOPICS[topic]+" ›   A  Спросить   R3 / D  Вдвоём   L хват / P  Дом   Y  Закрыть"
	if interrupted!="": prompt="A  Продолжить"
	if cool>0.: prompt="Пауза"
	if mode==4: prompt="A  Проснуться"
	var help:="Курки  Место    "+prompt+"    B / X  Выход"
	if browsing: help=prompt
	if invite_time>0.: help="Y  Отменить объятие    B / X  Выход"
	elif approach.phase>0.: help="B / X  Выход"
	elif mode==0 and not browsing: help+="    L хват / P  Позы"
	var info:=invite_time>0. or phone.phase!="" or interrupted!="" or browsing or story_id>=0 or clock<9. or conversation!="" or proposal!="" or wait>0. or props.stage!=""
	caption.text=(status if (wait>0. or c.voice.talking or proposal.begins_with("advice_")) and not browsing else "")+"\n"+(help if info else "")
	if routine.action!="": caption.text=routine.hint()
	if props.stage in ["breakfast","tea","clean"]: caption.text=routine.LABELS[props.stage]
	if sleepy: caption.text=""

func leave(c):
	if alarm.threat.id>=0: alarm.finish(self,c)
	collection.close()
	private_chat=false
	if visitors.id>=0: visitors.stop(self)
	if balls.index>=0: balls.finish(self)
	if interrupted.begins_with("memo_"):
		memory.moments["unfinished"]=interrupted
	elif c.voice.talking and last_event.begins_with("memo_"):
		memory.moments["unfinished"]=last_event
	memory.record("exit")
	c.voice.nearness=0.
	c.voice.off_axis=0.
	c.voice.evening=0.
	c.voice.silence()
	c.breath_player.silence()
	if c.player_hands: c.player_hands.sample(false)
	c.origin.transform=saved
	if not c.active: c.get_viewport().get_camera_3d().transform=previous_view
	shade.free()
	caption.free()
	c.world.show()
	c.dashboard.sprite.hide()

const Album=preload("res://BlancheAlbum.gd")
var senses:=preload("res://BlanchePresence.gd").new()
var topic:=0
var browsing:=false
var stick_ready:=false
var story_id:=-1
var tension:=0
var cool:=0.
var pending_line:=""
var line_delay:=0.
var last_event:=""
var interrupted:=""
var previous_hug:=false
var fatigue_check:=0.
var late:=false
var room_breath:=AudioStreamPlayer3D.new()
var breath_half:=-1
var breath_time:=0.

func plan(key:String,delay:float):
	pending_line=key
	line_delay=delay

func browse(step:int):
	if mode==4 or cool>0. or phone.friend_id>=0: return
	if browsing: topic=posmod(topic+step,Album.TOPICS.size())
	phone.close()
	browsing=true
	tension=0
	interrupted=""
	proposal=""
	conversation=""
	queued=""
	pending_line=""
	story_id=-1
	props.clear()

func answer(c,choice:int):
	if cool>0.: return
	if c.voice.talking:
		c.voice.silence()
		memory.record("interrupted",last_event)
	queued=""
	browsing=false
	conversation=""
	if story_id<0:
		story_id=Album.pick(memory,topic)
		memory.topic=topic
		memory.record("selected",Album.TOPICS[topic])
		if story_id in phone.CARDS:
			phone_delay=randf_range(55.,95.)
			phone.start(story_id,false)
		else: plan("memo_%d_a"%story_id,randf_range(.24,.62))
	elif story_id in phone.CHOICES:
		var suffix:="b" if choice==0 else "c"
		plan("memo_%d_%s"%[story_id,suffix],.32)
		memory.remember_choice(story_id,suffix)
		story_id=-1
		tension=0
	elif choice==0:
		memory.record("story_listened",str(story_id))
		tension=0
		plan("memo_%d_b"%story_id,randf_range(.28,.67))
		story_id=-1
	else:
		var style:String=Album.INDEX[story_id][1]
		tension+=1
		if tension>=2:
			plan("pause",.48)
			cool=9.
			memory.mood-=.27
		elif story_id>=164:
			plan("reply_%d"%floori((story_id-164)/5.),.49)
		elif style in ["fear","sad"]: plan("guard",.65)
		elif style=="think": plan("perspective",.41)
		else: plan("doubt",.22)

func signals(c,dt:float,cam:Camera3D,viewer:Vector3,points:Array):
	var life=actor.motion.life
	var sk:Skeleton3D=actor.skeleton
	var head:Vector3=actor.point("Head")+Vector3(0,.07,.048)
	var forward:Vector3=sk.global_basis.inverse()*(-cam.global_basis.z)
	var contact:bool=life.touch.active or invite_time>0.
	var alert:=senses.tick(dt,head,viewer,forward,points,contact,mode==0,cam.global_basis.z.y>.75)
	life.startle=senses.startle
	life.attention=senses.attention
	if props.stage=="carried": life.attention=sk.to_local(props.item.global_position)
	if mode==0:
		if approach.step(viewer,dt,invite_time>0.,life.touch.hugging or life.touch.owner!=[-1,-1],senses.visible):
			invite_time=0.
		actor.position.z=approach.distance-senses.retreat
	if mode in [1,2] and senses.close:
		life.startle=maxf(life.startle,.36)
	if senses.floor_time>1. and not life.reading: life.attention=Vector3(viewer.x,.1,viewer.z)
	if together.quiet<=0. and mode!=4 and alert!="" and cool<=0. and not browsing and (alert=="space" or (phone.phase=="" and story_id<0 and conversation=="" and proposal=="" and props.stage!="book")):
		if alert=="space" and c.voice.talking and phone.friend_id<0:
			if interrupted=="": interrupted=last_event
			c.voice.silence()
		if not c.voice.talking and pending_line=="":
			plan(alert,.26 if alert in ["space","wave"] else .66)
	if c.active:
		var axis:float=c.left_hand.get_vector2("primary").x
		if absf(axis)<.28: stick_ready=true
		if together.quiet<=0. and stick_ready and absf(axis)>.7 and invite_time<=0. and approach.phase==0.:
			browse(1 if axis>0. else -1)
			stick_ready=false
	for i in range(4): c.motion_audio.lock[i]=maxf(0.,c.motion_audio.lock[i]-dt)
	if c.history.movement_on():
		if alert=="space" and mode==0: foley(c,0,actor.point("LFoot"))
		if previous_hug!=life.touch.hugging: foley(c,3,actor.point("Chest"))
	previous_hug=life.touch.hugging
	fatigue_check-=dt
	if fatigue_check<=0.:
		var h:int=Time.get_time_dict_from_system().hour
		late=h>=22 or h<6
		fatigue_check=45.
	c.voice.nearness=1.-smoothstep(.27,.94,senses.distance)
	c.voice.evening=1. if late else 0.
	var face:Basis=sk.get_bone_global_pose(actor.bones.Head).basis
	c.voice.off_axis=1.-smoothstep(-.4,.75,face.z.dot(head.direction_to(viewer)))
	var period:=6. if life.asleep else 3.55 if life.startle>.04 or cool>0. else 4.86
	breath_time=fposmod(breath_time+dt/period,1.)
	life.breath_phase=breath_time
	var half:=int(breath_time>=.5)
	room_breath.global_position=sk.to_global(head)
	if not c.voice.talking and c.history.sound_on():
		if half!=breath_half:
			room_breath.stream=(c.breath_player.INHALE if half==0 else c.breath_player.EXHALE).pick_random()
			room_breath.volume_db=-29.+4.*c.voice.nearness
			room_breath.pitch_scale=clampf(4./period,.81,1.15)
			room_breath.play()
	else: room_breath.stop()
	breath_half=half

func foley(c,kind:int,at:Vector3):
	if c.history.movement_on():
		c.motion_audio.emit_contact(kind,c.motion_audio.to_local(actor.skeleton.to_global(at)),.69,1.,-14.)
