extends SceneTree
const Guests=preload("res://HomeVisitors.gd")
const Game=preload("res://HomeBallGame.gd")
const Dialogue=preload("res://BlancheDialogue.gd")
const Viewer=Vector3(0.,1.59,.76)
class SilentVoice:
	var talking:=false
	func silence(): talking=false
class TestHome extends "res://BlancheHome.gd":
	func say(_c,event:String): last_event=event
class Sound:
	func voice_on(): return false
	func movement_on(): return true
class Room extends Node3D:
	var room:=Node3D.new()
	var shade:=Node3D.new()
	var curtain:=ShaderMaterial.new()
	var caption:=Label3D.new()
	var memory:=preload("res://BlancheMemory.gd").new()
	var actor
	var room_breath:=AudioStreamPlayer3D.new()
	var mode:=0
	var wait:=0.
	var status:=""
	var routine:=preload("res://BlancheRoutine.gd").new()
	var next_action:=0.
	var silence:=0.
	var phone_delay:=0.
	var chat_delay:=0.
	func say(_c,event:String):
		assert(preload("res://BlancheDialogue.gd").LINES.has(event),event)
		status=preload("res://BlancheDialogue.gd").LINES[event][0]
		wait=1.
func _initialize():
	call_deferred("run")
func run():
	var h=Room.new()
	root.add_child(h)
	h.memory.enabled=false
	for n in [h.room,h.shade,h.caption,h.room_breath]: h.add_child(n)
	h.actor=preload("res://TrainerRig.gd").new()
	h.add_child(h.actor)
	assert(h.actor.setup())
	h.actor.motion.life.home_pose=0
	h.actor.apply_pose(0,0.,0,.01)
	var lamp:=OmniLight3D.new()
	h.room.add_child(lamp)
	lamp.light_energy=1.28
	var c={"history":Sound.new(),"voice":{"talking":false}}
	var v=Guests.new()
	v.dark_delay=0.
	h.memory.moments["dark_on"]=false
	assert(v.due(h.memory,0,.05,true)==-1)
	h.memory.moments["dark_on"]=true
	assert(v.due(h.memory,0,.05,true)>=5)
	for home in 2:
		h.memory.house=home
		for i in 9:
			v.begin(h,c,i)
			if i<5 or i==8: v.input(h,c,0)
			var seen:=false
			for frame in 480:
				v.tick(h,c,.05,Viewer)
				if v.model:
					seen=true
					assert(v.sk==null if i==8 else v.sk.get_bone_count()==9)
					assert(v.model.transform.is_finite())
				if v.phase=="chat": v.input(h,c,0 if home==0 else 3)
				if v.id<0: break
			assert(seen and v.id==-1 and not h.shade.visible and is_equal_approx(lamp.light_energy,1.28))
			await process_frame
	for expected in [7,8]:
		v.begin(h,c,8)
		assert(v.row==expected)
		v.input(h,c,0)
		v.tick(h,c,3.,Viewer)
		v.input(h,c,3)
		assert(h.memory.moments["zel_friends"])
		v.stop(h)
		await process_frame
	v.begin(h,c,0)
	v.input(h,c,0)
	v.tick(h,c,3.,Viewer)
	v.input(h,c,0)
	v.input(h,c,6)
	for step in 6:
		v.tick(h,c,.5,Viewer)
		assert(v.phase=="speed")
		v.input(h,c,4+v.pattern[v.cursor])
	assert(v.phase=="score" and h.memory.moments.best_speed_0==6)
	v.input(h,c,0)
	v.tick(h,c,.5,Viewer)
	v.tick(h,c,2.,Viewer)
	assert(v.phase=="score" and v.cursor==0 and h.memory.moments.best_speed_0==6)
	v.phase="reply"
	v.input(h,c,4)
	for step in 6:
		v.tick(h,c,.5,Viewer)
		assert(v.phase=="speed" and v.round_kind=="reverse")
		v.input(h,c,5-v.pattern[v.cursor])
	assert(v.phase=="score" and h.memory.moments.best_reverse_0==6 and h.memory.moments.wins_reverse_0==1)
	v.input(h,c,0)
	v.tick(h,c,.5,Viewer)
	v.input(h,c,4+v.pattern[0])
	assert(v.phase=="score" and h.memory.moments.wins_reverse_0==0 and h.memory.moments.best_reverse_0==6)
	v.input(h,c,3)
	assert(v.phase=="leave")
	v.stop(h)
	await process_frame
	v.begin(h,c,5)
	v.tick(h,c,1.4,Viewer)
	assert(lamp.light_energy<.1)
	v.input(h,c,3)
	assert(is_equal_approx(lamp.light_energy,1.28))
	var b=Game.new()
	b.arrange(h)
	for hz in [36,72,90]:
		for i in 5:
			b.start(h,i)
			b.guided(Viewer)
			var got:=""
			for frame in hz*2:
				b.tick(h,c,[Vector3.INF,Vector3.INF],[false,false],Viewer,1./hz)
				if b.state in ["caught","kick","tap"]: got=b.state
				assert(b.pos.is_finite())
				if b.state=="back": break
			assert(got==["tap","kick","kick","caught","caught"][i],str([hz,i,got,b.pos,b.state]))
			assert(b.passes==1 and b.vel.z>0.)
			b.guided(Viewer)
			assert(b.state=="back" and b.streak==0)
			for step in 120:
				b.advance(1./120.,Viewer)
				if b.age>.18 and b.pos.z>.44: break
			b.guided(Viewer)
			assert(b.state=="in" and b.streak==1,str([i,b.state,b.pos]))
			b.finish(h)
			await process_frame
	b.start(h,3)
	b.pos=Vector3(.19,1.1,.66)
	b.grab(1,b.pos)
	for k in 6:
		b.hands([Vector3.INF,Vector3(.19,1.1,.66-.04*k)],[false,k<5],.02)
	assert(b.state=="in" and b.vel.z<-.55)
	for k in 80:
		b.tick(h,c,[Vector3.INF,Vector3(.22,1.13,.68)],[false,false],Viewer,.01)
		if b.state=="back": break
	assert(b.state=="back")
	for k in 100:
		b.tick(h,c,[Vector3.INF,Vector3(.22,1.13,.68)],[false,true],Viewer,.01)
		if b.state=="held": break
	assert(b.state=="held" and b.streak==1)
	b.guided(Viewer)
	var bounced:=false
	for k in 235:
		var falling:bool=b.state=="back" and b.vel.y<0.
		b.tick(h,c,[Vector3.INF,Vector3(.22,1.13,.82)],[false,true],Viewer,.01)
		if falling and b.vel.y>0.: bounced=true
		if b.state=="held": break
	assert(bounced and b.streak==2,str([bounced,b.streak,b.pos,b.state]))
	b.pos=Vector3(.7,1.2,.55)
	b.throw_ball(Vector3(0,0,-2))
	for k in 25: b.advance(.01,Viewer)
	assert(b.state=="loose" and b.misses==1 and b.streak==0)
	b.grab(1,Vector3(.19,1.1,.45))
	for k in 10: b.hands([Vector3.INF,Vector3.INF],[false,false],.025)
	assert(b.state=="loose" and b.vel==Vector3.ZERO)
	b.finish(h)
	h.memory.moments.clear()
	h.memory.seen.clear()
	assert(b.suggest(h.memory)=="ball_invite" and b.goal==3 and b.cooldown>0.)
	h.memory.moments["best_tennis"]=6
	assert(b.suggest(h.memory)=="ball_rematch" and b.offer==3 and b.goal==7)
	for i in 5:
		for style in 3:
			b.offer=i
			b.serve(h)
			assert(b.serving and b.streak==0 and b.index==i)
			b.change_style(h,style-b.style)
			assert(b.style==style)
			for frame in 100:
				b.tick(h,c,[Vector3.INF,Vector3.INF],[false,false],Viewer,1./72.)
				assert(b.serving and b.passes==0)
			for turn in 4:
				var returned:=false
				for frame in 200:
					b.tick(h,c,[Vector3.INF,Vector3.INF],[false,false],Viewer,1./72.)
					if b.state=="back" and b.age>.21 and b.pos.z>.45:
						if style==2: assert(b.vel.x*(1 if turn%2==0 else -1)>0.)
						b.guided(Viewer)
						returned=true
						break
				assert(returned and b.streak==turn+1,str([i,style,turn,b.state,b.pos,b.streak]))
			b.finish(h)
			b.start(h,i)
			assert(b.style==style and b.best>=4)
			b.finish(h)
			await process_frame
	b.start(h,3)
	for i in 7: b.score_return()
	assert(b.event=="ball_record" and b.goal>7 and b.peak==7)
	b.finish(h)
	var speeds:=[]
	for speed in [.8,3.4]:
		b.start(h,1)
		b.style=1
		b.pos=Vector3(.15,.11,.68)
		b.receiver=Vector3(.15,.11,.8)
		b.throw_ball(Vector3(0,0,-speed))
		var tempo:float=b.pace
		b.state="loose"
		b.guided(Viewer)
		assert(b.pace==tempo)
		b.state="kick"
		b.pos=Vector3(.15,.11,.28)
		b.advance(.4,Viewer)
		speeds.append(b.vel.z)
		b.state="kick"
		b.misses=1
		b.advance(.4,Viewer)
		assert(b.vel.z<speeds.back())
		b.finish(h)
	assert(speeds[0]<speeds[1])
	var home=TestHome.new()
	root.add_child(home)
	home.actor=h.actor
	home.mode=0
	home.memory.enabled=false
	home.add_child(home.room_breath)
	var app={"voice":SilentVoice.new()}
	home.proposal=home.balls.suggest(home.memory)
	home.input(app,3)
	assert(home.proposal=="" and home.balls.index==-1 and home.last_event=="decline")
	home.memory.moments["best_soccer"]=4
	home.proposal=home.balls.suggest(home.memory)
	home.input(app,0)
	assert(home.balls.index==1 and home.balls.serving and home.balls.goal==5)
	home.input(app,4)
	assert(home.balls.style==2)
	home.input(app,5)
	assert(home.balls.style==1)
	home.input(app,3)
	assert(home.balls.index==-1 and not h.actor.motion.life.occupied)
	for n in [home.phone.display,home.phone.panel,home.phone.device,home.phone,home.caption,home.room,home.props,home.shade,home.music]:
		n.free()
	home.queue_free()
	await process_frame
	print("VISITORS_OK BALLS_OK SERVES_OK STYLES_OK OFFER_OK")
	quit()
