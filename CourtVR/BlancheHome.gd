extends Node3D
const PLACES=["Встретиться","Сесть на диван","Чай за столом","Полежать рядом","Спокойной ночи"]
const OPEN=["welcome","sofa","tea","rest","night"]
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
var pending:=0.
var height:=0.
var launch:=-1.
var jump_delay:=0.
var restock:=""
var invite_time:=0.
var reading:=0.
var next_action:=0.

func build(c):
	var cottage:=memory.house==0
	if not house:
		house=(preload("res://assets/home/cottage.gltf") if cottage else preload("res://assets/studio.gltf")).instantiate()
		add_child(house)
		for part in house.find_children("*","MeshInstance3D",true,false):
			part.cast_shadow=GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
			if c.graphics.balanced and part.name.begins_with("Parallax foliage"): part.hide()
	var anchor:=Vector3(-.87,0,-2.43) if cottage else Vector3(-.49,0,-7.61)
	var yaw:=0.
	var local:=Vector3.ZERO
	if mode in [1,2]:
		anchor=Vector3(1.55,.153,-1.16) if cottage else Vector3(-2.39,.153,-3.84)
		yaw=PI if cottage else -PI*.5
		local=Vector3(0,0,-.61)
		if mode==2:
			# Low table in the lounge. The existing furniture stays in the baked scene.
			var z:=.74 if cottage else 1.45
			var y:=.241 if cottage else .198
			for s in [-1.,1.]:
				c.oval(room,"eee6d7",s*.3,y+.008,z,.174,.014,.174)
				c.oval(room,"cc8462",s*.3,y+.059,z,.117,.11,.117)
				c.oval(room,"57321f",s*.3,y+.098,z,.095,.01,.095)
	elif mode>=3:
		anchor=Vector3(.93,2.81,-4.91) if cottage else Vector3(-.24,3.55,-10.08)
		local=Vector3(0,0,.14)
	house.rotation.y=yaw
	house.position=local-house.basis*anchor
	var light:=OmniLight3D.new()
	room.add_child(light)
	light.position=Vector3(.55,2.1,.77)
	light.omni_range=4.
	light.light_color=Color("ffdfbc")
	light.light_energy=.32 if mode==4 else 1.28

func enter(c,index:int):
	memory.enabled=DisplayServer.get_name()!="headless"
	memory.restore()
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
	if not actor.setup(): return false
	add_child(room)
	add_child(props)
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
	return true

func switch(c,index:int):
	var first:=mode<0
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
	var life=actor.motion.life
	life.touch.reset()
	life.home_pose=mode
	life.reach_out=0.
	life.reading=false
	life.mood=memory.mood
	life.asleep=false
	sleepy=false
	clock=0.
	queued=""
	conversation=""
	actor.transform=Transform3D.IDENTITY
	var eye:=Vector3(0,1.59,.76)
	var yaw:=0.
	if mode in [1,2]:
		actor.position=Vector3(-.325,0,-.61)
		actor.rotation.y=.65 if mode==1 else .16
		eye=Vector3(.28,1.2,-.43)
		yaw=1.21
	elif mode>=3:
		actor.position=Vector3(-.29,.762,.965)
		actor.basis=Basis(Vector3.FORWARD,1.28)*Basis(Vector3.RIGHT,-PI/2.)
		eye=Vector3(.33,.874,-.46)
		yaw=1.43
	actor.apply_pose(0,0.,0,.016)
	var cam:Camera3D=c.get_viewport().get_camera_3d()
	if c.active:
		c.origin.transform=Transform3D(Basis(Vector3.UP,yaw-cam.rotation.y),Vector3.ZERO)
		c.origin.global_position+=eye-cam.global_position
	else:
		cam.position=eye
		cam.rotation=Vector3(0,yaw,0)
	c.voice.silence()
	var greeting:String="wake" if woke and mode!=4 else OPEN[mode]
	if first and memory.visits>1 and mode!=4:
		greeting="welcome_back"
		if memory.page>0 and memory.page<5: greeting="return_book"
		elif "take" in memory.recent: greeting="return_soda"
		elif "hug" in memory.recent: greeting="return_hug"
	say(c,greeting)

func say(c,event:String):
	if c.voice.talking:
		queued=event
		return
	queued=""
	status=c.voice.line(event,actor.motion.life,c.history.voice_on())
	memory.record(event,status)
	actor.motion.life.mood=memory.mood
	wait=maxf(3.1,status.length()*.077)
	silence=randf_range(25.,45.)
	if event in ["story","hard"]: conversation=event
	elif event in ["comfort","listen","laugh"]: conversation=""

func input(c,code:int):
	if code==2:
		c.close_home()
	elif code in [4,5]: switch(c,mode+(1 if code==4 else -1))
	elif code==0 or code==3:
		if mode==4:
			switch(c,3)
		elif proposal!="":
			var chosen:=proposal
			proposal=""
			if code==3:
				say(c,"decline")
			else:
				memory.record("accepted",chosen)
				match chosen:
					"invite_sofa": switch(c,1)
					"invite_rest": switch(c,3)
					"invite_hug":
						invite_time=6.
						say(c,"gentle")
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
			if code==3: props.clear()
			else: read_next(c)
		elif conversation=="hard": say(c,"comfort")
		elif conversation=="story": say(c,"laugh" if code==3 else "listen")
		else: say(c,"hard" if code==3 else "story")
	elif code==6:
		if mode==4: return
		if props.stage=="book": props.clear()
		elif mode in [1,2,3]: start_reading(c)
	elif code==7 and mode<3:
		props.clear()
		proposal=""
		conversation="drink"
		say(c,"invite_soda")

func start_reading(c):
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

func tick(c,dt:float):
	var life=actor.motion.life
	var cam:Camera3D=c.get_viewport().get_camera_3d()
	clock+=dt
	wait-=dt
	silence-=dt
	pending-=dt
	invite_time-=dt
	next_action-=dt
	if c.active and mode==0:
		var stick:Vector2=c.right_hand.get_vector2("primary")
		if stick.length()>.22:
			var delta:=Vector3(stick.x,0,-stick.y)*minf(dt,.05)*.8
			var next:Vector3=cam.global_position+delta
			var width:=.48 if memory.house==0 else 1.65
			if Vector2(next.x,next.z).length()>.30 and absf(next.x)<width and next.z>-.93 and next.z<1.32: c.origin.position+=delta
	var points:=[Vector3.INF,Vector3.INF]
	var closed:=[false,false]
	var viewer:Vector3=actor.skeleton.to_local(cam.global_position)
	if c.active:
		c.player_hands.sample(c.history.hands_on())
		for i in range(2):
			if c.player_hands.valid[i]:
				points[i]=actor.skeleton.to_local(c.player_hands.to_global(c.player_hands.palms[i]))
				closed[i]=c.player_hands.closed[i]
		life.touch.update(actor,minf(dt,.05),points,closed if props.stage=="" else [false,false],viewer)
		if life.touch.response!="" and mode!=4:
			proposal=""
			if life.touch.hugging or life.touch.caress>0.: props.clear()
			if life.touch.hugging: invite_time=0.
			say(c,"comfort" if conversation=="hard" else life.touch.response)
	if mode==0 and jump(cam.global_position.y,dt) and not life.touch.hugging:
		say(c,"jump" if memory.jumps==0 or randf()<.54 else "again")
	if proposal!="" and pending<0.: proposal=""
	if mode!=4 and not c.voice.talking and wait<0.:
		decay+=dt
		if decay>10.:
			decay=0.
			memory.mood=lerpf(memory.mood,.26,.085)
			life.mood=memory.mood
	if not c.voice.talking:
		if queued!="": say(c,queued)
		elif mode==4 and clock>4.:
			life.asleep=true
			sleepy=true
		elif props.stage=="book":
			reading-=dt
			if reading<=0.: read_next(c)
		elif mode!=4 and not life.touch.active and proposal=="" and conversation=="" and props.stage=="" and wait<0.:
			if restock!="":
				props.soda(restock,false)
				restock=""
			elif next_action<=0.:
				next_action=randf_range(24.,42.)
				if memory.mood<-.34 and randf()<.42: say(c,"quiet")
				elif mode==2 and randf()<.49: props.soda(memory.drink,false)
				elif mode==1 and randf()<.24: start_reading(c)
				else:
					proposal=memory.suggest(mode)
					say(c,proposal)
					pending=15.
			elif silence<=0.: say(c,"quiet" if mode==3 else "story")
	c.voice.follow(dt,actor,"",false,c.history.voice_on())
	if not c.voice.talking and c.history.sound_on(): c.breath_player.follow(fposmod(clock/5.,1.),5.,0,true)
	else: c.breath_player.silence()
	life.reading=props.stage=="book"
	life.reach_out=lerpf(life.reach_out,1. if invite_time>0. and not life.touch.active else 0.,1.-exp(-dt*5.))
	actor.apply_pose(0,0.,0,dt)
	var result:=props.animate(actor,dt,points,closed,viewer)
	if result=="take":
		restock=memory.drink
		say(c,"take")
	elif result=="sip": say(c,"sip")
	elif result!="": memory.record(result)
	var prompt:="A  Поговорить    Y  Как ты?"
	if conversation=="hard": prompt="A  Поддержать"
	if conversation=="story": prompt="A  Выслушать    Y  Пошутить"
	if conversation=="drink": prompt="A  Пепси    Y  Кола"
	if proposal!="": prompt="A  Давай    Y  Позже"
	if props.stage=="book": prompt="A  Дальше    Y  Закрыть"
	if props.stage=="offer": prompt="Возьми банку хватом или щипком"
	if mode==4: prompt="A  Проснуться"
	var help:="Курки  Место    "+prompt+"    B / X  Выход"
	var info:=clock<9. or conversation!="" or proposal!="" or wait>0. or props.stage!=""
	caption.text=(status if wait>0. or c.voice.talking else "")+"\n"+(help if info else "")
	if sleepy: caption.text=""

func leave(c):
	memory.record("exit")
	c.voice.silence()
	c.breath_player.silence()
	if c.player_hands: c.player_hands.sample(false)
	c.origin.transform=saved
	if not c.active: c.get_viewport().get_camera_3d().transform=previous_view
	caption.free()
	c.world.show()
	c.dashboard.sprite.hide()
