extends RefCounted
# Metres in Blanche's skeleton frame. +Z points towards the player.
const FILES=["beach","soccer","cheap","tennis","worn"]
const LABELS=["Пляжный","Футбольный","Дворовый","Теннисный","Бейсбольный"]
const RADII=[.178,.11,.108,.0335,.037]
const BOUNCE=[.60,.71,.51,.76,.34]
const DRAG=[.86,.12,.16,.13,.07]
const REST=[Vector3(-.41,.178,.50),Vector3(.39,.11,.22),Vector3(-.38,.108,1.18),Vector3(.27,.0335,1.01),Vector3(.33,.037,.54)]
const G=9.81
var nodes:={}
var index:=-1
var state:=""
var pos:=Vector3.ZERO
var vel:=Vector3.ZERO
var aim:=Vector3.ZERO
var ready:=0.
var kick:=false
var left:=true
var user:=-1
var last:=Vector3.INF
var release:=Vector3.ZERO
var missing:=0.
var age:=0.
var idle:=0.
var streak:=0
var best:=0
var misses:=0
var passes:=0
var event:=""
var receiver:=Vector3.ZERO
var lead:=Vector3.ZERO
var tracked:=Vector3.INF
var mode:=0
var spin:=Vector3.ZERO
var sound:AudioStreamPlayer3D
var sample:AudioStreamWAV
var audio_on:=false
var impact_delay:=0.
var left_near:=false
var previous:=[false,false]

const STYLES=["Спокойно","В ритме","По сторонам"]
const STYLE_LINES=["ball_easy","ball_flow","ball_sides"]
var style:=1
var offer:=-1
var cooldown:=45.
var serving:=false
var goal:=3
var peak:=0
var pace:=0.

func suggest(m)->String:
	# Previous games and completed rallies count more than a single pickup.
	offer=0
	var high:=-1
	for i in FILES.size():
		var score:=mini(8,int(m.moments.get("best_"+FILES[i],0)))+2*mini(12,int(m.seen.get("play_"+FILES[i],0)))
		if score>high:
			offer=i
			high=score
	cooldown=240.
	goal=maxi(3,int(m.moments.get("best_"+FILES[offer],0))+1)
	return "ball_rematch" if goal>3 else "ball_invite"

func change_style(h,step:int):
	style=posmod(style+step,STYLES.size())
	h.memory.moments["style_"+FILES[index]]=style
	h.memory.record("ball_style",FILES[index]+"/"+str(style))
	event=STYLE_LINES[style]

func serve(h):
	start(h,offer)
	serving=true
	kick=index in [1,2]
	left=true
	state="kick" if kick else "caught"
	pos=Vector3(.17,RADII[index] if kick else 1.13,.28)
	aim=pos
	ready=1.
	event="ball_serve"

func score_return():
	misses=0
	streak+=1
	best=maxi(best,streak)
	peak=maxi(peak,streak)
	if streak==goal:
		event="ball_record" if goal>3 else "ball_three"
		goal+=maxi(2,streak/2)
	elif streak in [2,5,10] and event=="": event="ball_good"

func arrange(h):
	for node in nodes.values():
		if is_instance_valid(node): node.queue_free()
	nodes.clear()
	mode=h.mode
	if mode==4: return
	var ids:Array=[0,1,3] if mode==0 else [2,4] if mode<3 else [3]
	for i in ids:
		add_ball(h,i)
		var at:Vector3=REST[i]
		if mode in [1,2]:
			at=Vector3(-.13,RADII[i]-.11,.09) if i==2 else Vector3(.18,RADII[i]-.11,-.13)
		elif mode==3: at=Vector3(-.98,.01,.24)
		nodes[i].position=at

func add_ball(h,i:int):
	if nodes.has(i): return
	var packed:=load("res://assets/balls/"+FILES[i]+".glb") as PackedScene
	var n:=packed.instantiate()
	h.add_child(n)
	n.scale=Vector3.ONE*RADII[i]
	n.position=REST[i]
	nodes[i]=n

func pickup(h,c,points:Array,closed:Array,free:bool,forward:Vector3):
	left_near=false
	for j in 2:
		var p:Vector3=points[j]
		var pressed:bool=closed[j] and not previous[j]
		previous[j]=closed[j]
		if not free or not p.is_finite() or mode>=4: continue
		var hand:Vector3=h.actor.skeleton.to_global(p)
		var best:=-1
		var distance:=INF
		for i in nodes:
			var delta:Vector3=nodes[i].global_position-hand
			var d:=delta.length()
			if d<distance and (d<RADII[i]+.13 or (d<1.64 and forward.y<-.4 and forward.dot(delta.normalized())>.92)):
				best=i
				distance=d
		if j==0: left_near=best>=0
		if best>=0 and pressed:
			if mode!=0:
				h.pending_ball=best
				h.move_to(c,0)
				return
			start(h,best)
			grab(j,p)
			return

func start(h,i:int):
	add_ball(h,i)
	index=i
	serving=false
	peak=0
	pace=0.
	style=clampi(int(h.memory.moments.get("style_"+FILES[i],1)),0,2)
	mode=h.mode
	pos=h.actor.skeleton.to_local(nodes[i].global_position)
	if mode>0: pos=Vector3(.22,RADII[i],.46)
	if mode==0 and (pos.z<.08 or pos.y<0. or pos.z>1.35): pos=REST[i]
	vel=Vector3.ZERO
	spin=Vector3.ZERO
	state="loose"
	age=0.
	idle=0.
	user=-1
	last=Vector3.INF
	tracked=Vector3.INF
	lead=Vector3.ZERO
	streak=0
	passes=0
	misses=0
	best=int(h.memory.moments.get("best_"+FILES[i],0))
	goal=maxi(3,best+1)
	event="ball_air" if i==0 else "ball_kick" if i in [1,2] and mode==0 else "ball_catch"
	ready=0.
	h.actor.motion.life.touch.reset()
	h.actor.motion.life.occupied=true
	h.room_breath.stop()
	h.routine.cancel()
	h.memory.record("play_"+FILES[i])
	for j in nodes: nodes[j].visible=j==i

func finish(h):
	if index<0: return
	h.memory.moments["best_"+FILES[index]]=best
	h.memory.record("ball_end",FILES[index]+"/"+str(peak))
	cooldown=210.
	serving=false
	if sound: sound.queue_free()
	sound=null
	index=-1
	state=""
	user=-1
	ready=0.
	h.actor.motion.life.attention=Vector3.INF
	h.actor.motion.life.occupied=false
	h.next_action=18.
	h.silence=18.
	h.caption.text=""
	arrange(h)

func impact(at:Vector3,power:float):
	if not audio_on or impact_delay>0. or power<.54 or not sound: return
	impact_delay=.092
	if sample==null:
		var bytes:=PackedByteArray()
		bytes.resize(4800)
		for i in 2400:
			var t:=i/22050.
			var v:float=(sin(TAU*(118.-t*370.)*t)*.78+randf_range(-.3,.3))*exp(-39.*t)
			bytes.encode_s16(i*2,int(v*21000))
		sample=AudioStreamWAV.new()
		sample.mix_rate=22050
		sample.format=AudioStreamWAV.FORMAT_16_BITS
		sample.data=bytes
	sound.stream=sample
	sound.global_position=at
	sound.pitch_scale=[.67,.97,.84,1.91,1.46][index]
	sound.volume_db=clampf(-21.+power*3.,-22.,-7.)
	sound.play()

func grab(i:int,p:Vector3):
	if state=="back": score_return()
	user=i
	state="held"
	release=Vector3.ZERO
	last=p
	age=0.
	idle=0.
	missing=0.
	vel=Vector3.ZERO

func throw_ball(v:Vector3):
	vel=v.limit_length(8.)
	spin=Vector3(vel.z,-vel.x,-vel.x)*minf(15.,.57/RADII[index])
	state="in" if vel.z<-.12 and pos.z>.12 else "loose"
	if state=="in":
		# Smooth actual release speed. Assisted passes never train the pace.
		pace=lerpf(pace,clampf((-vel.z-1.8)/1.6,-1.,1.),.45)
	age=0.
	idle=0.
	user=-1

func hands(points:Array,closed:Array,dt:float):
	if state=="held":
		var p:Vector3=points[user]
		if not p.is_finite():
			missing+=dt
			if missing>.18: throw_ball(Vector3.ZERO)
			return
		if missing>0.: last=p
		missing=0.
		var change:=p-last
		if change.length()<.28:
			release=release.lerp((change/maxf(dt,.001)).limit_length(8.),1.-exp(-dt*25.))
		else: release=Vector3.ZERO
		last=p
		pos=pos.lerp(p,1.-exp(-dt*36.))
		pos.y=maxf(RADII[index],pos.y)
		if not closed[user]: throw_ball(release)
		return
	if state in ["caught","kick","tap"]: return
	for i in 2:
		var p:Vector3=points[i]
		if not p.is_finite(): continue
		if state=="back" and age<.10: continue
		if closed[i] and (p.distance_to(pos)<RADII[index]+.103 or (state=="loose" and idle>.7 and not previous[i])):
			grab(i,p)
			return
		if state=="back" and not closed[i] and p.distance_to(pos)<RADII[index]+.076:
			if index==0:
				score_return()
				aim=Vector3(.16*signf(pos.x),1.25,.23)
				launch(aim,.39)
				state="in"
				return

func launch(target:Vector3,duration:float):
	# Exact initial speed for linear drag and gravity, integrated below.
	var k:float=DRAG[index]
	var scale:float=(1.-exp(-k*duration))/k
	vel=(target-pos+Vector3.UP*(G/k)*(duration-scale))/scale
	spin=Vector3(vel.z,vel.x,-vel.x)*3.
	age=0.
	idle=0.
	user=-1

func guided(viewer:Vector3):
	if state in ["in","caught","tap","kick"]: return
	if state=="back":
		if age<.16 or absf(pos.z-viewer.z)>.36 or absf(pos.x-viewer.x)>.54: return
		score_return()
	var s:=1. if passes%2==0 else -1.
	pos=Vector3(s*.17,clampf(viewer.y-.51,.75,1.22),maxf(.64,viewer.z-.09))
	if index in [1,2] and mode==0:
		pos.y=RADII[index]
		vel=Vector3(0,0,-1.75)
		spin=Vector3(-15,0,0)
		age=0.
		user=-1
	else:
		launch(Vector3(.15*s,(1.38 if index==0 else 1.12) if mode==0 else .94,.25),.42)
	state="in"
	idle=0.

func intercept():
	var r:float=RADII[index]
	var zone:=.26 if mode==0 else .32
	var t:=clampf((pos.z-zone)/maxf(.1,-vel.z),0.,.55)
	var future:=pos+vel*t+Vector3.DOWN*(.5*G*t*t)
	future.y=maxf(r,future.y)
	kick=mode==0 and index in [1,2] and future.y<.54
	left=future.x>=0.
	aim=future
	aim.z=zone
	aim.x=clampf(aim.x,-.49,.49)
	aim.y=clampf(aim.y,.11,.46) if kick else clampf(aim.y,.91 if mode==0 else .62,1.66 if mode==0 else 1.26)
	if absf(future.x)<.59 and absf(future.y-aim.y)<.3: ready=maxf(ready,1.-smoothstep(.04,.48,t))

func advance(dt:float,viewer:Vector3):
	age+=dt
	idle+=dt
	impact_delay-=dt
	if state=="held": return
	if state in ["caught","tap","kick"]:
		var delay:=.38 if state=="caught" else .085 if state=="tap" else .155
		if serving: delay=1.45
		elif style==0 or misses>0: delay+=.15
		ready=1.
		if age<delay: return
		serving=false
		var easy:=style==0 or misses>0
		var ground:=state=="kick"
		var to:=receiver
		if style==2 and not easy:
			var offset:=minf(.32,.19+.02*streak)
			to.x=viewer.x+(offset if passes%2==0 else -offset)
		to.x=clampf(to.x,-.78+RADII[index],.78-RADII[index])
		to.z=maxf(to.z,pos.z+.27)
		if ground:
			to.y=RADII[index]
			var flat:=Vector3(to.x-pos.x,0,to.z-pos.z)
			# Set arrival speed first, then allow for rolling resistance.
			var friction:=1.83 if index==2 else 1.18
			var arrival:=.55 if easy else clampf(1.02+.07*streak+.24*pace,.78,1.9)
			vel=flat.normalized()*sqrt(arrival*arrival+(2.*friction+.32)*flat.length())
			vel.y=.54 if not easy and index==1 and passes%3==2 else .0
			spin=Vector3(vel.z/RADII[index],0.,-vel.x/RADII[index])
			age=0.
		else:
			var duration:=clampf(.51+.08*(to-pos).length()+.035*misses-.016*mini(streak,6)-.06*pace,.38,.68)
			if easy: duration=maxf(.60,duration)
			if index==0: duration+=.075
			if index==4 and not easy: duration=minf(.51-.035*pace,duration)
			if index==3 and passes%2==1 and not easy and to.z-pos.z>.32 and to.y<=1.16:
				# Pick an impact time that leaves enough upward speed for the palm.
				var drop:=maxf(.01,pos.y-RADII[index])
				var up:=sqrt(2.*G*(to.y-RADII[index]+.10))
				var down:float=up/BOUNCE[index]
				var flight:=(down+sqrt(maxf(0.,down*down-2.*G*drop)))/G
				var rise:=(up-sqrt(.2*G))/G
				var fraction:=(1.-exp(-DRAG[index]*flight))/(1.-exp(-DRAG[index]*(flight+rise)))
				var floor_hit:=pos.lerp(to,fraction)
				floor_hit.y=RADII[index]
				launch(floor_hit,flight)
			else: launch(to,duration)
		passes+=1
		state="back"
		idle=0.
		return
	ready=move_toward(ready,0.,dt*3.8)
	if state=="in": intercept()
	var r:float=RADII[index]
	var k:float=DRAG[index]
	var f:=exp(-k*dt)
	var s:float=(1.-f)/k
	pos+=vel*s+Vector3.DOWN*(G/k)*(dt-s)
	vel=vel*f+Vector3.DOWN*(G*s)
	if pos.y<r:
		pos.y=r
		if vel.y<-.56:
			impact(nodes[index].global_position if nodes.has(index) else pos,-vel.y)
			vel.y=-vel.y*BOUNCE[index]
		else: vel.y=0.
		var drag:float=dt*(1.18 if index!=2 else 1.83)
		var flat:=Vector2(vel.x,vel.z).move_toward(Vector2.ZERO,drag)
		vel.x=flat.x
		vel.z=flat.y
		spin=Vector3(vel.z,0.,-vel.x)/r
	if state=="in" and pos.z<=(.295 if mode==0 else .355) and vel.z<0.:
		if absf(pos.x)<(.42 if kick else .59) and absf(pos.y-aim.y)<(.21 if kick else r+.14) and pos.z>-.03 and vel.length()<7.4:
			state="kick" if kick else "tap" if index==0 else "caught"
			age=0.
			ready=1.
			vel=Vector3.ZERO
			aim=pos
			impact(nodes[index].global_position if nodes.has(index) else pos,2.8)
		else:
			state="loose"
			streak=0
			misses=mini(4,misses+1)
			event="ball_miss"
	if pos.z<.06+r*.4 and vel.z<0.:
		pos.z=.06+r*.4
		vel.z=absf(vel.z)*.35
	if absf(pos.x)>.78-r and pos.x*vel.x>0.: vel.x*=-.48
	if pos.z>maxf(1.44,viewer.z+.42) and vel.z>0.: vel.z*=-.36
	if pos.y>2.35-r and vel.y>0.: vel.y*=-.52
	if state=="back" and (age>2.5 or (age>.68 and vel.length()<.18)):
		state="loose"
		misses=mini(4,misses+1)
		streak=0

func pose(rig):
	if ready<.001: return
	var key:="L" if left else "R"
	var side:=1. if left else -1.
	var a:=smoothstep(0.,1.,ready)
	if kick:
		var foot:Vector3=rig.rest_point(key+"Foot")
		var target:=Vector3(clampf(aim.x,side*.14-.19,side*.14+.19),maxf(.13,aim.y),aim.z-.12)
		if state=="back": target+=Vector3(0,.06,.11)
		rig.ankle_ik(key,foot.lerp(target,a),Quaternion(Vector3.RIGHT,-.25*a),Vector3(.14*side,0,1),false)
		return
	for hand in ["L","R"]:
		if hand!=key and index!=0 and index not in [1,2]: continue
		var sign_x:=1. if hand=="L" else -1.
		var wrist:Vector3=rig.point(hand+"Hand")
		var dest:=aim+Vector3(sign_x*RADII[index]*.7,-.028,-.043)
		if state=="caught" and not serving: dest.z-=.084*sin(PI*minf(1.,age/.38))
		if state=="back": dest.z+=.11
		rig.wrist_ik(hand,wrist.lerp(dest,a),Vector3(.58*sign_x,-1.,-.28),Quaternion(Vector3.RIGHT,-1.55))
	if state=="caught": pos=rig.point(key+"Hand")+Vector3(-side*RADII[index]*.7,.028,.043)

func tick(h,c,points:Array,closed:Array,viewer:Vector3,dt:float):
	var rig=h.actor
	audio_on=c.history.movement_on()
	if audio_on and not sound:
		sound=AudioStreamPlayer3D.new()
		h.add_child(sound)
	hands(points,closed,dt)
	previous=closed.duplicate()
	var palm:Vector3=points[0 if left else 1]
	if not palm.is_finite() or palm.y<=.52 or palm.z<=.37:
		palm=points[1 if left else 0]
	var target:=viewer+Vector3(.14 if left else -.14,-.52,-.12)
	if palm.is_finite() and palm.y>.52 and palm.z>.37:
		if tracked.is_finite() and tracked.distance_to(palm)<.22:
			lead=lead.lerp(((palm-tracked)/maxf(dt,.001)).limit_length(1.5),1.-exp(-dt*12.))
		else: lead=Vector3.ZERO
		target=palm+lead*.14
	tracked=palm
	target.y=clampf(target.y,.55,maxf(.6,viewer.y-.34))
	target.x=clampf(target.x,viewer.x-.4,viewer.x+.4)
	receiver=target
	var steps:=maxi(1,ceili(dt*120.))
	for i in steps: advance(dt/steps,viewer)
	if best>int(h.memory.moments.get("best_"+FILES[index],0)):
		h.memory.moments["best_"+FILES[index]]=best
	var life=rig.motion.life
	life.attention=pos
	rig.apply_pose(0,0.,0,dt)
	pose(rig)
	var node:Node3D=nodes[index]
	node.global_position=rig.skeleton.to_global(pos)
	if spin.length_squared()>.01 and state in ["in","back","loose"]: node.rotate(spin.normalized(),dt*spin.length())
	if event!="" and not c.voice.talking and h.wait<=0.:
		h.say(c,event)
		event=""
	var line:String=LABELS[index]+"   Серия %d / %d   Рекорд %d"%[streak,goal,best]
	if h.wait>0. or c.voice.talking: line=h.status
	if serving: line="Подаёт Бланш · "+("Приготовься" if age<.8 else "Лови!")
	h.caption.text=line+"\nКурки  ‹ "+STYLES[style]+" ›    Хват  Взять    A  Пас    Y  Стоп"
	if idle>18. and state=="loose": finish(h)
