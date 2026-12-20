extends Node3D
# Scripted local cards. IDs are shared with BlancheAlbum and the offline voice bank.
const CARDS={
	55:["Тредс","Шаурма и салат. Кто из них удачнее выбрал себе пиарщика?"],
	56:["Тредс","Нужно ли уступать место в метро? Ветка опять разрослась до ночи."],
	57:["Тредс","Встречать девушку после работы — забота или слабость?"],
	58:["Тредс","Почему разговор о навязчивых взглядах опять свели к одежде?"],
	59:["Тредс","Пасека крошечная. На весь отдел производства одна пчела."],
	60:["Тредс","Продавщица оставляет мне любимый обед. Даже в час пик."],
	61:["Тредс","Подарки всем, кто убирает и готовит у меня дома. Получила их я."],
	62:["Тредс","Во сне я отвечала за переселение русалок между озёрами."],
	63:["Тредс","Полчаса выбирала слова для «привет». И отправила не туда."],
	64:["Тредс","В планах богатый муж и розовая машина. С чего начать?"],
	65:["Тредс","Куда делась январская зарплата? Сейчас ведь ещё декабрь."],
	66:["Тредс","Почему и после пяти, и после девяти часов сна так трудно вставать?"],
	116:["Ирис","Вместо «Леону 5» написала «Лимону 5». Мама именинника просит оставить."],
	117:["Нора","Мне нужен звук дорогой двери. Твой холодильник ещё поёт?"],
	118:["Самия","Включи радио в пятницу. Мама всё-таки согласилась на интервью!"],
	119:["Ирис","Отец сам украсил первый торт. Стрелки на 16:10. Я реву."],
	120:["Нора","Нашла запись пустого зала. На 00:18 ты говоришь «можно уже дышать?»"],
	121:["Самия","Эфир вёл кот. Дети требуют взять его в штат."],
	122:["Ирис","Предложили снова открыть пекарню. Пока страшно. Просто побудь на связи."],
	123:["Нора","Забрала наши кружки из студии. Присмотрись. Обе без точки."],
	124:["Самия","В субботу у нас танцы во дворе. Придёте вдвоём? Плейлист мой."],
	125:["Ирис","Кинза. Термометр. Семь вечера. Ты знаешь, что делать."],
	126:["Нора","Взяла два дня тишины. Можно к тебе без разговоров?"],
	127:["Самия","Нашла твою бутылку в зале. Угадай, сколько ещё рядом."],
128:["Тредс","Я социолог. Если коротко, я бы пока не убирала зимнее одеяло."],
129:["Тредс","Говорят, если жена помолчит, брак станет крепче на 87 процентов."],
130:["Тредс","Жизнь коротка. Успей досмотреть все ролики, которые тебе прислали."],
131:["Тредс","Если у кого-то всё летит к чертям, можно передать с вами папку?"],
132:["Тредс","Дочка бережёт мои деньги. Дорогой принтер попросит у Деда Мороза."],
133:["Тредс","Почему на голове волосы такие нежные, а ниже пояса будто прошли спецподготовку?"],
134:["Тредс","В третьем классе выяснили, что родились в один год. Думали, это судьба."],
135:["Тредс","Клубника в шоколаде своими руками. С виду вышла молодая картошка."],
136:["Тредс","Новости деревни. В одиннадцать над крышей пролетела сова. Я доволен."],
137:["Тредс","Буузы, хинкали или пельмени? За ужином потребовался третейский судья."],
138:["Тредс","Что служит вам полвека? У нас чеснокодавка пережила три кухни."],
139:["Тредс","Вяжу на кухне. Рядом бабушка опять смотрит короткие видео без наушников."],
140:["Тредс","Зачем на тот свет надевают костюм? Там будет собеседование?"],
141:["Тредс","Вместо ответа женщине прислали скрин страны, из которой она пишет."],
142:["Тредс","На лестнице опять пахнет соседским ужином. Сегодня с луком."],
143:["Тредс","Ужин с первым мужем. Макароны, сок в бокалах и кино."],
144:["Тредс","Кто составляет меню на рейс? Перед долгим полётом опять горох."],
145:["Тредс","Открыли сервис обмена книгами. Можно читать в зале. Вход по карточке."],
146:["Тредс","Собаке нужен угол, где её никто не трогает. Хочу быть собакой."],
147:["Тредс","Сначала хотел стать предпринимателем. Теперь хочу, чтобы кто-нибудь предпринял что-нибудь за меня."]}
const CHOICES={128:["Что в ответах?","Дай свой прогноз"],129:["И что там?","А у нас как?"],130:["Убери на минуту","А что за совет?"],131:["Кто-то согласился?","Что за поездка?"],132:["А ты что просила?","Это разорение"],133:["Ты тоже ответила?","Пришли Норе"],134:["Какую?","Дети есть дети"],135:["Попробуем сами","Что скажет Ирис?"],136:["Подписываемся","А наша новость?"],137:["Выбирай ты","А как же манты?"],138:["У нас что останется?","Спроси у Соланж"],139:["Как она сказала?","Научи её замедлять"],140:["Расскажи про деда","Помолчим"],141:["Может, она уехала?","Хватит политики"],142:["У нас тоже пахнет","Прочти как есть"],143:["Где второй?","Что за кино?"],144:["Звучит опасно","Чем бы ты кормила?"],145:["Директор по тишине","А что с просрочкой?"],146:["Иногда мне нужно побыть одному","А тебе нужно?"],147:["Я позвоню","Начни с малого"]}
var display:=SubViewport.new()
var panel:=Sprite3D.new()
var body:Label
var header:Label
var foot:Label
var device:=Node3D.new()
var id:=-1
var phase:=""
var elapsed:=0.
var age:=0.
var share:=0.
var gaze:=Vector3.INF
var tap:=0.
var lift:=0.
var auto_share:=false
var read_seconds:=3.7
var reading_age:=0.

func label_at(at:Vector2,dimensions:Vector2,px:int,color:Color)->Label:
	var l:=Label.new()
	display.add_child(l)
	l.position=at
	l.size=dimensions
	l.add_theme_color_override("font_color",color)
	l.add_theme_font_size_override("font_size",px)
	l.autowrap_mode=TextServer.AUTOWRAP_WORD_SMART
	return l

func _ready():
	add_child(device)
	device.add_child(preload("res://assets/home/BlanchePhone.glb").instantiate())
	display.size=Vector2i(320,672)
	display.disable_3d=true
	display.render_target_update_mode=SubViewport.UPDATE_DISABLED
	add_child(display)
	var bg:=ColorRect.new()
	display.add_child(bg)
	bg.size=display.size
	bg.color=Color("15212e")
	label_at(Vector2(21,24),Vector2(290,40),18,Color("92b8c3")).text="БЛАНШ    /    СЕЙЧАС"
	header=label_at(Vector2(19,80),Vector2(282,60),36,Color("98e2cd"))
	var bubble:=ColorRect.new()
	display.add_child(bubble)
	bubble.position=Vector2(13,151)
	bubble.size=Vector2(294,374)
	bubble.color=Color("24384b")
	body=label_at(Vector2(25,179),Vector2(270,330),26,Color("f6f5ec"))
	foot=label_at(Vector2(23,560),Vector2(282,96),21,Color("9dd5c7"))
	device.add_child(panel)
	panel.texture=display.get_texture()
	panel.pixel_size=.000222
	panel.position=Vector3(0,-.001,-.00465)
	panel.rotation.y=PI
	panel.shaded=false
	panel.transparent=false
	panel.cast_shadow=GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	device.hide()

var friend_id:=-1
var news_key:=""
var incoming:=""
var reply:=""
var method:=""
var saved_draft:=false

func open_chat(friends,index:int):
	var row:Array=friends.row(index)
	friend_id=index
	news_key=""
	incoming=row[0]
	reply=row[1]
	method=row[2]
	saved_draft=friends.progress.get(index,{}).get("draft",false)
	id=-1
	age=0.
	reading_age=0.
	share=0.
	lift=0.
	tap=0.
	header.text=friends.NAMES[index]
	body.text="Личное сообщение" if method=="private" else incoming
	body.position.y=184
	foot.text="Только для Бланш" if method=="private" else "Входящее"
	read_seconds=clampf(2.6+incoming.length()*.021,3.25,5.)
	change("inbox")
	device.show()
	display.render_target_update_mode=SubViewport.UPDATE_ONCE

func compose():
	change("compose")
	body.text=reply if saved_draft else ""
	foot.text="Черновик" if method=="text" else "Голосовое · подготовка"
	display.render_target_update_mode=SubViewport.UPDATE_ONCE

func receipt():
	change("receipt")
	body.text=reply
	foot.text="Голосовое отправлено" if method=="voice" else "Доставлено"
	display.render_target_update_mode=SubViewport.UPDATE_ONCE

func chat_tick(busy:bool)->String:
	if phase=="inbox" and elapsed>=read_seconds and not busy: return "private" if method=="private" else "draft"
	if phase=="compose":
		var duration:=1.7 if saved_draft else (2.1 if method=="voice" else 4.3)
		var count:=int(reply.length()*smoothstep(.1,duration-.4,elapsed))
		if not saved_draft and method=="text" and count!=body.text.length():
			body.text=reply.left(count)
			display.render_target_update_mode=SubViewport.UPDATE_ONCE
		if elapsed>=duration and not busy: return "record" if method=="voice" else "send"
	if phase=="record" and not busy and elapsed>=maxf(3.,reply.length()*.076): return "send"
	if phase=="receipt" and elapsed>1.8 and not busy:
		change("news")
		return "news"
	if phase=="news" and elapsed>11. and not busy: change("lower")
	return ""

func start(index:int,automatic:bool):
	friend_id=-1
	id=index
	age=0.
	reading_age=0.
	share=0.
	lift=0.
	tap=0.
	change("read")
	auto_share=automatic
	header.text=CARDS[id][0]
	body.text=CARDS[id][1]
	# Keep fingertip contact, scrolling and the read receipt on the same clock.
	var pace:float={"Нора":-.18,"Ирис":.06,"Самия":.26}.get(header.text,0.)
	read_seconds=clampf(2.86+body.text.length()*.012+pace+randf_range(-.12,.12),3.1,4.15)
	body.position.y=184
	foot.text="Новая публикация" if CARDS[id][0]=="Тредс" else "Входящее сообщение"
	display.render_target_update_mode=SubViewport.UPDATE_ONCE
	device.show()

func change(state:String):
	phase=state
	elapsed=0.

func close():
	friend_id=-1
	change("")
	device.hide()
	gaze=Vector3.INF
	id=-1
	lift=0.
	tap=0.

func update(dt:float,busy:bool)->String:
	if phase=="": return ""
	age+=dt
	elapsed+=dt
	var event:=""
	if phase=="read" and elapsed>read_seconds and not busy:
		if auto_share:
			change("ask")
			event="ask"
		else:
			change("show")
			event="tell"
	elif phase=="ask" and elapsed>11. and not busy:
		change("lower")
	elif phase=="show" and elapsed>6. and not busy: change("lower")
	elif phase=="lower" and elapsed>.72:
		close()
		return "end"
	lift=smoothstep(0.,.86,age)*(1.-smoothstep(0.,.72,elapsed) if phase=="lower" else 1.)
	share=move_toward(share,1. if phase=="show" else 0.,dt*1.32)
	reading_age=age*3.7/read_seconds
	var swipe:=smoothstep(1.24,1.66,reading_age)
	tap=0.
	for moment in [1.14,2.32,2.66]:
		tap=maxf(tap,smoothstep(moment-.14,moment,reading_age)*(1.-smoothstep(moment+.055+(.43 if moment<2. else 0.),moment+.24+(.43 if moment<2. else 0.),reading_age)))
	if friend_id>=0:
		if phase=="compose" and method=="text": tap=.5+.5*sin(elapsed*23.)
		return chat_tick(busy)
	var y:=184.-floorf(swipe*8.)*3.
	if body.position.y!=y or (reading_age>2.68 and foot.text!="Прочитано" and CARDS[id][0]!="Тредс"):
		body.position.y=y
		if reading_age>2.68 and CARDS[id][0]!="Тредс": foot.text="Прочитано"
		display.render_target_update_mode=SubViewport.UPDATE_ONCE
	return event

func animate(rig,viewer:Vector3):
	if phase=="": return
	var sk:Skeleton3D=rig.skeleton
	var shoulder:Vector3=rig.point("RUpperArm")
	var look:=smoothstep(0.,1.,share)
	var center:Vector3=rig.point("Chest")+Vector3(-.045,.025+.008*sin(age*1.84),.272)
	var reach:Vector3=(viewer+Vector3(-.08,-.19,-.28)-shoulder).limit_length(.401)
	center=center.lerp(shoulder+reach,look)
	var angle:=Basis.from_euler(Vector3(.43,.12,-.083+.017*sin(age*2.)))
	var toward:Vector3=viewer-center
	if toward.length()>.04 and absf(toward.normalized().y)<.98:
		if phase=="record":
			center.y+=.105*smoothstep(0.,.65,elapsed)*(1.-smoothstep(reply.length()*.076-.8,reply.length()*.076,elapsed))
		angle=angle.slerp(Basis.looking_at(toward.normalized(),Vector3.UP),look)
	var wrist:Vector3=rig.point("RHand")
	var offset:=Vector3(-.063,-.078,-.006)
	var base:Vector3=wrist-offset
	center=base.lerp(center,lift)
	var rot:=Quaternion(Vector3.DOWN,Vector3(.37,.78,.51).normalized())
	rig.wrist_ik("R",center+offset,Vector3(-.83,-.83,-.34),sk.get_bone_global_pose(rig.bones.RHand).basis.get_rotation_quaternion().slerp(rot,lift))
	center=rig.point("RHand")-offset
	device.global_transform=sk.global_transform*Transform3D(angle,center)
	var press:=center+angle*Vector3(.009,-.026+.049*smoothstep(1.24,1.66,reading_age),-.012-.052*(1.-tap))
	var typing:=0.
	if phase=="compose" and method=="text":
		typing=smoothstep(0.,.45,elapsed)*(1.-smoothstep(1.15 if saved_draft else 3.7,1.7 if saved_draft else 4.3,elapsed))
		press=center+angle*Vector3(.019*sin(elapsed*8.),-.043+.007*sin(elapsed*13.),-.012-.016*(1.-tap))
	var finger:=Vector3(.019,-.144,.029)
	var point_rot:=Quaternion(finger.normalized(),Vector3(-.67,.18,.72).normalized())
	var left:Vector3=rig.point("LHand")
	var influence:=maxf(typing,smoothstep(.63,1.04,reading_age)*(1.-smoothstep(2.89,3.65,reading_age)))*lift
	if influence>.001:
		rig.wrist_ik("L",left.lerp(press-point_rot*finger,influence),Vector3(.79,-.74,-.3),sk.get_bone_global_pose(rig.bones.LHand).basis.get_rotation_quaternion().slerp(point_rot,influence))
	gaze=center if lift>.62 and phase in ["read","inbox","compose","record","receipt"] else Vector3.INF
	var life=rig.motion.life
	for i in range(2):
		var k:String="LHand" if i==0 else "RHand"
		rig.motion.body.set_shader_parameter("hand_l" if i==0 else "hand_r",sk.get_bone_global_pose(rig.bones[k]).basis)
	for j in range(5):
		life.curls[j]=lerpf(life.curls[j],.01 if j==1 else .51,influence)
		life.curls[5+j]=lerpf(life.curls[5+j],.44 if j==0 else .63,lift)
	rig.motion.body.set_shader_parameter("curl",life.curls)
