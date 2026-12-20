extends RefCounted
const ZELINNE=8
var row:=0
var concurrent:=false
var scare_after:=INF
const ALARM=["У двери кто-то парит! Бланш, бежим!","Оно ползёт за нами! Сюда, скорее!","Слышишь железо? Он уже здесь!"]
const ALERT=["За дверью мелькнула белая фигура.","Длинные руки тянутся из темноты.","Металлические шаги всё ближе."]
const FILES=["blonde","casual","curly2","casual2","curly","cloth","country","hl2"]
const NAMES=["Ирис Мартен","Нора Леви","Самия Бенсаид","Адель Морель","Бланш Перрен","Призрак","Дорожная тварь","Сталкер","Зелинн"]
const INTRO=["Ирис принесла слойки. Слышишь, коробка шуршит?","У Норы с собой микрофон. Интересно, что она здесь услышала?","Самия заглянула после эфира. Говорит, есть дело на двоих.","Это Адель из моего класса. Я до сих пор храню её заколку.","Вторая Бланш! Мы с Перрен выросли по соседству."]
const CHAT=[
	["Мне нужно честное жюри. Внутри груша с тимьяном. Или оставить просто грушу?","С тимьяном","Просто грушу","Отлично. Дам папе попробовать и не скажу, что там зелень.","Тогда доставайте тарелки. Партию с тимьяном придётся съесть нам."],
	["Пишу звуки для короткометражки. Что у вас тут ночью скрипит?","Пол в коридоре","Дверца шкафа","Отлично. Пройдите по одному. Шаги у влюблённых всегда разные.","Только не смазывайте петли до завтра. Я вернусь со стойкой."],
	["Ребята на радио собирают звуки Лиона. С чего бы вы начали?","Лестницы","Булочная Ирис","Запишем подъём, потом спуск. Проверим, кто узнает свой двор.","В четыре утра будем у печи. Ирис обещала завтрак всей редакции."],
	["Бланш, помнишь нашу ссору из-за места в автобусе? Я тогда боялась признаться, что меня укачивает.","Показать заколку","Заварить чай","Лимон! А у меня осталась пчела. Надо сфотографировать их рядом.","С удовольствием. С тех пор я научилась просить место у окна."],
	["Скажи честно, когда у вас звонит телефон и просят Бланш, ты уточняешь, какую именно?","Теперь буду","Спрошу попугая","Правильно. Нам с Бенатар понадобилось целое детство, чтобы это наладить.","Он опять назовёт её фамилию. У него с детства любимица."],
	["Я внизу два раза поправила помаду. А ведь шла к подруге. Угадаешь, для кого?","Догадываюсь","Только дружба","Вот и хорошо. А то я уже собиралась оставить подсказку на твоей щеке.","Договорились. Тогда спаси меня от Бланш. Я опять забыла вернуть ей шарф."],
	["Если я приглашу тебя на свидание и попрошу не говорить Бланш, с какого слова для тебя начинается измена?","С просьбы скрыть","Уже со свидания","А я думала, ты скажешь «с поцелуя». Ладно, секретов не будет.","Поняла. Тогда зови Бланш, у меня как раз три билета."],
	["В баре внизу спорили, кто лучше владеет языком. Я сказала, что мне нужен судья. Ты покраснел или здесь жарко?","А судья тоже сдаёт экзамен?","Давай без намёков","Конечно. Я за взаимность. Удивительно, как быстро ты понял правила.","Хорошо. Кстати, там по четвергам живая музыка. Бланш любит их пианистку."],
	["Я принесла пластинки. Бланш сказала, у тебя можно научиться сводить треки. С какой начнём?","С медленной","С танцевальной","Тогда ставь вторую сторону. Там слышно, как певица смеётся в конце.","Бланш, убери чашки! Сейчас будем двигать стол."]]
const RETURN=["В этот раз Ирис заранее подписала коробку. Для нас двоих.","Нора вернулась. Говорит, у нашего дома теперь есть свой голос.","Самия снова к нам. У неё новости из студии.","Адель снова здесь. Уже без школьных недоразумений.","Перрен обещала заглянуть. Угадаешь, которую Бланш сейчас позвали?"]
const UNEASE=["Я не слышу шагов. А ткань движется. Ты тоже это видишь?","Тихо. Оно пригибается, когда идёт мимо нас.","Слышишь? Два удара, потом пауза. Свет где-то у входа."]
var id:=-1
var phase:=""
var age:=0.
var elapsed:=0.
var choice:=-1
var model:Node3D
var sk:Skeleton3D
var sound:AudioStreamPlayer3D
var rim:OmniLight3D
var lamp:OmniLight3D
var energy:=1.
var route:=PackedVector3Array()
var guest_delay:=randf_range(85.,145.)
var dark_delay:=randf_range(240.,420.)
var step_id:=-1
var stride:=0.
var caption:=""
var clips:={}
var again:=false
var guest_voice:AudioStreamPlayer3D
var round_kind:="memory"
var pattern:=[]
var cursor:=0

func speak(c,which:int):
	if not c.history.voice_on() or not model: return
	var path:="res://voice/home/guestline_%d_%d.wav"%[row,which]
	if which>=10: path="res://voice/home/alarmguest%d.wav"%(which-10)
	if not ResourceLoader.exists(path): return
	if not is_instance_valid(guest_voice):
		guest_voice=AudioStreamPlayer3D.new()
		model.add_child(guest_voice)
		guest_voice.position.y=1.48
	guest_voice.pitch_scale=[1.,.98,.94,1.105,.89,1.04][mini(id,5)]
	guest_voice.stream=load(path)
	guest_voice.play()


func due(m,mode:int,dt:float,free:bool,audible:bool=false)->int:
	if mode==4: return -1
	if m.moments.get("visits_on",true) and mode<3: guest_delay-=dt
	if m.moments.get("dark_on",true): dark_delay-=dt
	if not free and (not audible or dark_delay>0. or not m.moments.get("dark_on",true)): return -1
	for dark in [true,false]:
		if dark and (dark_delay>0. or not m.moments.get("dark_on",true)): continue
		if not dark and (not free or guest_delay>0. or mode>=3 or not m.moments.get("visits_on",true)): continue
		var key:="last_dark" if dark else "last_guest"
		var options:=range(5,8) if dark else [0,1,2,3,4,ZELINNE]
		options.erase(m.moments.get(key,-1))
		if not dark:
			for friend in 3:
				if friend in options and m.friends.progress.has(friend) and not m.seen.has("guest_"+str(friend)):
					return friend
		return options.pick_random()
	return -1

func cue(kind:String,at:Vector3):
	if not sound: return
	if not clips.has(kind):
		var duration:=.44 if kind=="knock" else 1.35 if kind=="wind" else .19
		var data:=PackedByteArray()
		var count:=int(22050*duration)
		data.resize(count*2)
		var noise:=0.
		for i in count:
			var t:=i/22050.
			var u:=fposmod(t,.19) if kind=="knock" else t
			noise=lerpf(noise,randf_range(-1.,1.),.12)
			var v:float=(.55*sin(TAU*131*u)+noise)*exp(-28*u)
			if kind=="wind": v=noise*.68*pow(sin(PI*t/duration),2)
			if kind=="metal": v=(.24*sin(TAU*690*u)+noise)*exp(-23*u)
			if kind=="step": v=(noise+.28*sin(TAU*79*u))*exp(-20*u)
			data.encode_s16(i*2,clampi(int(v*20000),-32767,32767))
		var wav:=AudioStreamWAV.new()
		wav.format=AudioStreamWAV.FORMAT_16_BITS
		wav.mix_rate=22050
		wav.data=data
		clips[kind]=wav
	sound.position=at
	sound.stream=clips[kind]
	sound.volume_db=-8.
	sound.play()

func begin(h,c,index:int):
	id=index
	scare_after=randf_range(5.,9.) if randf()<.24 else INF
	row=id
	if id==ZELINNE:
		row=8 if h.memory.moments.get("zel_friends",false) else 5+posmod(int(h.memory.moments.get("zel_turn",0)),3)
	elapsed=0.
	age=0.
	stride=0.
	step_id=-1
	choice=-1
	again=h.memory.seen.has("guest_"+str(id))
	var dark:=id in [5,6,7]
	phase="blackout" if dark else "door"
	guest_delay=randf_range(175.,320.)
	dark_delay=randf_range(430.,780.) if dark else maxf(75.,dark_delay)
	if h.mode==0:
		var s:=1. if h.memory.house==0 else -1.
		route=PackedVector3Array([Vector3(s*1.04,0,.49),Vector3(s*.82,0,-.72),Vector3(s*.34,0,-1.15),Vector3(-s*.69,0,-.69)])
	elif h.mode<3:
		route=PackedVector3Array([Vector3(.99,-.11,.6),Vector3(.53,-.11,.33),Vector3(.01,-.11,.13),Vector3(-.65,-.11,.27)])
	else:
		route=PackedVector3Array([Vector3(-1.42,-.04,.98),Vector3(-1.28,-.04,.24),Vector3(-1.31,-.04,-.43),Vector3(-1.34,-.04,-1.1)])
	if dark:
		route.reverse()
		for node in h.room.get_children():
			if node is OmniLight3D:
				lamp=node
				energy=lamp.light_energy
				break
		rim=OmniLight3D.new()
		rim.light_color=Color("7794ca")
		rim.light_energy=1.05
		rim.omni_range=3.5
		rim.position=route[1]+Vector3(0,1.74,.6)
		h.add_child(rim)
	if c.history.movement_on():
		sound=AudioStreamPlayer3D.new()
		h.add_child(sound)
	if not concurrent: cue("metal" if dark else "knock",route[0]+Vector3.UP)
	h.memory.moments["last_dark" if dark else "last_guest"]=id
	h.memory.record("blackout" if dark else "doorbell",NAMES[id])
	h.actor.motion.life.touch.reset()
	h.room_breath.stop()
	h.actor.motion.life.occupied=true
	caption="Свет погас…   Y  Вернуть свет" if dark else NAMES[id]+" у двери   A  Впустить    Y  Позже"

func load_model(h):
	var path:String="res://assets/collection/zelinne-the-olive-night-muse.glb" if id==ZELINNE else "res://assets/visitors/"+FILES[id]+".glb"
	var scene:=load(path) as PackedScene
	if scene==null: return false
	model=scene.instantiate()
	h.add_child(model)
	if id!=ZELINNE: sk=model.find_children("*","Skeleton3D",true,false)[0]
	for mesh in model.find_children("*","MeshInstance3D",true,false):
		mesh.cast_shadow=GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	model.position=route[0]
	return true

func stop(h):
	if is_instance_valid(lamp): lamp.light_energy=energy
	lamp=null
	for n in [model,sound,rim]:
		if is_instance_valid(n): n.queue_free()
	model=null
	sk=null
	sound=null
	rim=null
	h.shade.hide()
	h.curtain.set_shader_parameter("fade",0.)
	h.actor.motion.life.attention=Vector3.INF
	h.actor.motion.life.occupied=false
	h.caption.text=""
	h.next_action=18.
	h.silence=15.
	h.phone_delay=maxf(h.phone_delay,12.)
	h.chat_delay=maxf(h.chat_delay,12.)
	id=-1
	phase=""

func result(h,c,won:bool):
	var high:="best_"+round_kind+"_"+str(id)
	var previous:=int(h.memory.moments.get(high,0))
	h.memory.moments[high]=maxi(previous,cursor)
	var streak:="wins_"+round_kind+"_"+str(id)
	h.memory.moments[streak]=int(h.memory.moments.get(streak,0))+1 if won else 0
	h.memory.moments["game_visit"]=h.memory.visits
	h.memory.moments["game_win"]=won
	h.memory.record("guest_game",str(id)+"/"+round_kind+"/"+str(cursor))
	var key:="guest_fast" if won and round_kind!="memory" else "guest_win" if won else "guest_close" if cursor>=pattern.size()-1 else "guest_miss"
	h.say(c,key)
	caption=("Победа!" if won else "Верных шагов · "+str(cursor))+"   Рекорд · "+str(h.memory.moments[high])+"\nA  Ещё раз    Y  Закончить"
	if won: caption+=("    Серия · %d"%h.memory.moments[streak])
	elif cursor>previous: caption+="    Новый рекорд"
	phase="score"
	age=0.

func play_round(kind:String):
	if is_instance_valid(guest_voice): guest_voice.stop()
	round_kind=kind
	pattern.clear()
	for i in (4 if kind=="memory" else 6): pattern.append(randi()%2)
	cursor=0
	phase="watch" if kind=="memory" else "ready"
	age=0.

func input(h,c,code:int):
	if code==2:
		c.close_home()
		return
	if id in [5,6,7]:
		if code in [3,0]: stop(h)
		return
	if phase=="reply" and code in [4,5,6,7]:
		play_round("reverse" if code in [4,5] else "speed" if code==6 else "memory")
		return
	if phase in ["watch","echo","ready","speed","score"]:
		if code==3:
			phase="leave"
			age=0.
		elif phase=="score" and code==0:
			play_round(round_kind)
		elif phase in ["echo","speed"] and code in [4,5]:
			var expected:int=1-pattern[cursor] if round_kind=="reverse" else pattern[cursor]
			if expected!=code-4:
				result(h,c,false)
			else:
				cursor+=1
				if cursor==pattern.size(): result(h,c,true)
				elif phase=="speed":
					age=0.
					phase="ready"
		return
	if phase=="door" and code==0:
		if not load_model(h):
			stop(h)
			return
		phase="enter"
		age=0.
		h.memory.record("guest_"+str(id))
		h.say(c,"visitor_%d_%s"%[id,"back" if again else "hello"])
	elif phase=="chat" and code in [0,3]:
		choice=1 if code==0 else 2
		if id==ZELINNE:
			if row==5 and choice==2 or row==7 and choice==2:
				h.memory.moments["zel_friends"]=true
			elif row<8:
				h.memory.moments["zel_turn"]=(row-4)%3
		h.memory.record("visitor_answer",str(id)+"/"+str(choice))
		speak(c,choice+2)
		phase="reply"
		age=0.
	elif (phase=="reply" and code in [0,3]) or (phase=="chat" and code in [4,5]) or (phase!="leave" and code==3):
		if model:
			phase="leave"
			age=0.
		else: stop(h)

func bone(key:String,x:float,y:float,z:float):
	sk.set_bone_pose_rotation(sk.find_bone(key),Quaternion.from_euler(Vector3(x,y,z)))

func animate(t:float,walking:float,dt:float,viewer:Vector3):
	var pos:=route[0].lerp(route[1],t) if id not in [5,6,7] else route[mini(2,int(t*3))].lerp(route[mini(2,int(t*3))+1],t*3.-mini(2,int(t*3)))
	var delta:Vector3=pos-model.position
	delta.y=0.
	var speed:=delta.length()/maxf(.001,dt)
	var dir:=delta if speed>.08 else viewer-pos
	var yaw:=atan2(dir.x,dir.z)
	model.rotation.y=lerp_angle(model.rotation.y,yaw,1.-exp(-dt*6.))
	stride+=delta.length()*TAU/(.72 if id==7 else 1.24 if id==6 else .92)
	var step:=int(stride/PI)
	if step!=step_id and walking>.05 and id!=5:
		cue("metal" if id==7 else "step",pos)
		step_id=step
	var amp:=clampf(speed*1.55,0.,1.)*walking
	var move:=sin(stride)*amp
	if id==ZELINNE:
		model.position=pos+Vector3.UP*(.016*absf(move)+.003*sin(elapsed*2.))
		model.rotation.z=.012*move+.009*sin(elapsed*1.6)
		return
	if id==5:
		pos.y+=.16+.086*sin(elapsed*1.75)
		model.rotation.z=.1*sin(elapsed*1.3)
		bone("Chest",.085*sin(elapsed*1.9),.19*sin(elapsed*1.43),.072*sin(elapsed*2.2))
	else:
		pos.y+=.023*absf(move)
		var crouch:=.39 if id==6 else .12 if id==7 else .0
		bone("Chest",crouch+.023*sin(elapsed*2.),.087*move,.035*move)
		for j in 2:
			var s:=1. if j==0 else -1.
			var suffix:="L" if j==0 else "R"
			var bend:=maxf(0.,cos(stride)*s)*amp
			bone("Leg"+suffix,-s*move*.33-.29*bend,0.,0.)
			bone("Knee"+suffix,.63*bend,0.,0.)
			var hello:=.7*sin(PI*minf(1.,age/2.)) if j==0 and phase=="chat" and id<3 else 0.
			bone("Arm"+suffix,.23*s*move-.13*absf(move)-hello,0.,s*(.04+hello*.46))
	var gaze:=clampf(angle_difference(model.rotation.y,atan2(viewer.x-pos.x,viewer.z-pos.z)),-.6,.6)
	bone("Head",-.12 if id==6 else .04*sin(age*2.2),gaze+.09*sin(age*1.7),.085*sin(age*1.18))
	model.position=pos

func tick(h,c,dt:float,viewer:Vector3):
	age+=dt
	elapsed+=dt
	if id in [5,6,7]:
		var duration:float=[12.,10.,11.][id-5]
		var dark:=smoothstep(0.,.85,age)*(1.-smoothstep(duration-1.1,duration,age))
		if lamp: lamp.light_energy=energy*(1.-dark)
		rim.light_energy=.9*dark
		h.shade.visible=true
		h.curtain.set_shader_parameter("fade",.64*dark)
		if age>=duration:
			stop(h)
			return
		if age>(1.68 if concurrent else .95) and not model:
			if not load_model(h):
				stop(h)
				return
			if not concurrent: h.say(c,"visitor_%d_hello"%id)
			if id==5: cue("wind",route[0]+Vector3.UP)
		if model:
			var u:=smoothstep(1.,duration-1.,age)
			if id==6: u=.44*smoothstep(1.,3.5,age)+.56*smoothstep(5.6,9.,age)
			if id==7: u=.29*smoothstep(1.,3.,age)+.34*smoothstep(4.,6.3,age)+.37*smoothstep(7.4,10.,age)
			animate(u,1.,dt,viewer)
			caption=UNEASE[id-5]+"\nY  Вернуть свет"
	elif phase=="door":
		if age>16.:
			stop(h)
			return
	else:
		if phase=="enter":
			var u:=smoothstep(0.,2.35,age)
			animate(u,1.,dt,viewer)
			caption=(h.status if id==ZELINNE else (RETURN[id] if again else INTRO[id]))+"\nY  Попрощаться"
			if age>2.6 and not c.voice.talking:
				phase="chat"
				speak(c,0)
				age=0.
		elif phase in ["watch","echo","ready","speed","score"]:
			animate(1.,0.,dt,viewer)
			if phase=="ready":
				caption=("Жми противоположный курок" if round_kind=="reverse" else "Повтори направление курком")+"    %d / 6    Y  Выйти"%(cursor+1)
				if age>.44:
					age=0.
					phase="speed"
			if phase=="speed":
				caption=("→ Правый" if pattern[cursor]==0 else "← Левый")+"   ·   %d / 6   Y  Выйти"%(cursor+1)
				if round_kind=="reverse": caption="Наоборот!   "+("→" if pattern[cursor]==0 else "←")+"    ·   %d / 6   Y  Выйти"%(cursor+1)
				if age>1.65-.13*cursor: result(h,c,false)
			elif phase=="watch":
				var n:=mini(3,int(age/.9))
				caption="Запомни · %d / 4   "%[n+1]+(("→" if pattern[n]==0 else "←") if fposmod(age,.9)<.72 else "·")
				if age>=3.6:
					phase="echo"
					age=0.
			elif phase=="echo": caption="Повтори курками · %d / 4     Y  Закончить"%cursor
			if age>(7. if phase=="score" else 30.):
				phase="leave"
				age=0.
		elif phase=="leave":
			animate(1.-smoothstep(0.,2.35,age),1.,dt,viewer)
			caption=NAMES[id]+" уходит"
			if age>=2.35:
				stop(h)
				return
		else:
			animate(1.,0.,dt,viewer)
			var line:Array=CHAT[row]
			caption=NAMES[id]+" · "+line[0]+"\nA  "+line[1]+"    Y  "+line[2]+"    Курок  Уйти    Л. хват  Шорох"
			if phase=="reply": caption=NAMES[id]+" · "+line[choice+2]+"\nR3  Память    L3 / S  Реакция    Курок  Наоборот    A  Уйти"
			if age>(22. if phase=="chat" else 7.):
				phase="leave"
				age=0.
	if model: h.actor.motion.life.attention=h.actor.skeleton.to_local(model.to_global(Vector3.UP*1.43))
	h.caption.text=caption
