extends Node3D
const PLACES=["Встретиться","Сесть на диван","Чай за столом","Полежать рядом","Спокойной ночи"]
const OPEN=["welcome","sofa","tea","rest","night"]
var mode:=-1
var saved:=Transform3D.IDENTITY
var caption:=Label3D.new()
var actor
var room:=Node3D.new()
var wait:=0.
var silence:=0.
var conversation:=""
var queued:=""
var clock:=0.
var status:=""
var sleepy:=false
var quiet:=false
var previous_view:=Transform3D.IDENTITY

func build(c):
	c.block(room,"ab8365",0,-.08,0,8,.16,8)
	c.block(room,"e0d1bc",0,1.57,-3.2,8,3.15,.1)
	c.block(room,"e0d1bc",0,1.57,3.2,8,3.15,.1)
	for s in [-1.,1.]:
		c.block(room,"cdbdaa",3.4*s,1.57,0,.1,3.15,6.4)
		c.block(room,"79523a",0,.08,3.11*s,7,.16,.05)
	c.block(room,"f0e7da",0,3.16,0,7,.12,6.4)
	c.block(room,"674c3b",0,1.77,-3.10,3.18,1.89,.08)
	for i in range(3):
		c.block(room,"344867" if mode==4 else "9bc8db",(i-1)*1.02,1.77,-3.04,.97,1.77,.04)
		for j in range(3):
			c.block(room,"364759" if mode==4 else "859aab",(i-1)*1.02+(j-1)*.304,1.04,-3.01,.30,.28+.15*cos(i+j),.04)
	for s in [-1.,1.]:
		for i in range(7): c.oval(room,"b49480",s*(1.58+i*.13),1.53,-2.88,.22,3.03,.20)
	c.block(room,"dbbf96",0,.009,0,3.7,.018,3.35)
	for s in [-1.,1.]:
		c.block(room,"94644e",0,.02,1.51*s,3.46,.007,.048)
		c.block(room,"94644e",1.71*s,.02,0,.048,.007,3.03)
	c.block(room,"604032",2.27,.38,-1.27,.69,.76,.61)
	c.oval(room,"df9a61",2.27,1.,-1.27,.29,.48,.29)
	c.oval(room,"ffdfac",2.27,1.32,-1.27,.59,.44,.59)
	var light:=OmniLight3D.new()
	room.add_child(light)
	light.position=Vector3(.92,2.37,1.25)
	light.omni_range=6.
	light.light_color=Color("ffdfbc")
	light.light_energy=.44 if mode==4 else 1.45
	if mode<3:
		var z:=-.61 if mode>0 else -2.
		c.block(room,"335353",0,.27,z,2.55,.34,.95)
		c.block(room,"3a6060",0,.64,z-.45,2.54,.85,.24)
		for i in range(3):
			c.block(room,"507373",(i-1)*.76,.422,z,.745,.106,.82)
			c.block(room,"456c6b",(i-1)*.76,.77,z-.326,.745,.61,.16).rotation.x=-.12
		for s in [-1.,1.]:
			c.block(room,"355657",s*1.21,.51,z,.16,.47,.95)
			c.oval(room,"cc8958",s*.94,.66,z-.17,.34,.43,.3).rotation.z=-s*.26
		if mode==2:
			c.block(room,"805739",0,.713,.14,1.84,.065,.66)
			for s in [-1.,1.]:
				c.block(room,"573d30",s*.81,.355,.14,.09,.71,.55)
				c.oval(room,"e0d6c3",s*.37,.755,.126,.21,.014,.21)
				c.block(room,"eddfc7",s*.37,.809,.126,.096,.10,.096)
				c.oval(room,"593827",s*.37,.861,.126,.087,.006,.087)
	else:
		c.block(room,"76503a",0,.24,.14,2.04,.38,2.26)
		c.block(room,"eadccc",0,.476,.14,2,.185,2.23)
		c.block(room,"855943",0,.60,-1.04,2.1,1.12,.12)
		for s in [-1.,1.]:
			c.oval(room,"fff3df",s*.44,.632,-.61,.82,.164,.49)
		c.block(room,"688383",0,.64,.811,2.03,.18,.914)
		c.oval(room,"8da19c",0,.749,.406,2.01,.135,.255)

func enter(c,index:int):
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
	camera.add_child(caption)
	caption.position=Vector3(0,-.31,-1.08)
	caption.font_size=33
	caption.pixel_size=.00061
	caption.outline_size=9
	caption.no_depth_test=true
	caption.render_priority=5
	caption.width=1440
	caption.autowrap_mode=TextServer.AUTOWRAP_WORD_SMART
	switch(c,index)
	return true

func switch(c,index:int):
	var woke:=mode==4
	mode=posmod(index,5)
	for n in room.get_children(): n.free()
	build(c)
	var life=actor.motion.life
	life.touch.reset()
	life.home_pose=mode
	life.asleep=false
	sleepy=false
	quiet=false
	clock=0.
	queued=""
	conversation=""
	actor.transform=Transform3D.IDENTITY
	var eye:=Vector3(0,1.59,.76)
	var yaw:=0.
	if mode in [1,2]:
		actor.position=Vector3(-.325,0,-.61)
		actor.rotation.y=.75 if mode==1 else .21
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
	say(c,"wake" if woke and mode!=4 else OPEN[mode])

func say(c,event:String):
	if c.voice.talking:
		queued=event
		return
	queued=""
	status=c.voice.line(event,actor.motion.life,c.history.voice_on())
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
		elif conversation=="hard": say(c,"comfort")
		elif conversation=="story": say(c,"laugh" if code==3 else "listen")
		else: say(c,"hard" if code==3 else "story")
	elif code==6 and not c.active: quiet=not quiet

func tick(c,dt:float):
	var life=actor.motion.life
	var cam:Camera3D=c.get_viewport().get_camera_3d()
	clock+=dt
	wait-=dt
	silence-=dt
	if c.active and mode==0:
		var stick:Vector2=c.right_hand.get_vector2("primary")
		if stick.length()>.22:
			var delta:=Vector3(stick.x,0,-stick.y)*minf(dt,.05)*.76
			var next:Vector3=cam.global_position+delta
			if Vector2(next.x,next.z).length()>.30 and absf(next.x)<1.55 and next.z>-.94 and next.z<2.2: c.origin.position+=delta
	if c.active:
		c.player_hands.sample(c.history.hands_on())
		var points:=[Vector3.INF,Vector3.INF]
		for i in range(2):
			if c.player_hands.valid[i]:
				points[i]=actor.skeleton.to_local(c.player_hands.to_global(c.player_hands.palms[i]))
		life.touch.update(actor,minf(dt,.05),points,c.player_hands.closed,actor.skeleton.to_local(cam.global_position))
		if life.touch.response!="" and mode!=4:
			say(c,"comfort" if conversation=="hard" else life.touch.response)
	if not c.voice.talking:
		if queued!="": say(c,queued)
		elif mode==4 and clock>4.:
			life.asleep=true
			sleepy=true
		elif silence<=0. and mode!=4 and not quiet and not life.touch.active and conversation=="": say(c,"quiet" if mode==3 else "story")
	c.voice.follow(dt,actor,"",false,c.history.voice_on())
	if not c.voice.talking and c.history.sound_on(): c.breath_player.follow(fposmod(clock/5.,1.),5.,0,true)
	else: c.breath_player.silence()
	actor.apply_pose(0,0.,0,dt)
	var prompt:="A  Поговорить    Y  Как ты?"
	if conversation=="hard": prompt="A  Поддержать"
	if conversation=="story": prompt="A  Выслушать    Y  Пошутить"
	if mode==4: prompt="A  Проснуться"
	var help:="Курки  Место    "+prompt+"    B / X  Выход"
	caption.text=(status if wait>0. or c.voice.talking else "")+"\n"+(help if clock<9. or conversation!="" or wait>0. else "")
	if sleepy: caption.text=""

func leave(c):
	c.voice.silence()
	c.breath_player.silence()
	if c.player_hands: c.player_hands.sample(false)
	c.origin.transform=saved
	if not c.active: c.get_viewport().get_camera_3d().transform=previous_view
	caption.free()
	c.world.show()
	c.dashboard.sprite.hide()
