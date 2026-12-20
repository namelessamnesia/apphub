extends Control

const Session=preload("res://WorkoutSession.gd")
const CATALOG=Session.CATALOG
const ORDER=[12,7,11,10,5,8,0,1,2,3,4,6,9]
const TITLES=["Быстрый старт","Разминка","Силовые","Заминка","Все упражнения","Неделя","Йога сидя","Тренеры","Комплексы","Журнал","Курс · 12 недель","Звук и руки","Свободный режим"]
const INK=Color("0b1921")
const PAPER=Color("f2f8f7")
const MUTED=Color("aac3cc")
const MINT=Color("aaf4ac")
const SUN=Color("ffd29b")
const CARD=Color("17313e")
const SOFT=Color("223f4c")
var surface:SubViewport
var sprite:Sprite3D
var state:=""
var displayed_tab:=7
var tab:int
var index:int
var items:Array
var vr:bool
var coach:String
var venue:String
var profile:String
var history
var equipment:String
var font:Font
var bold:FontVariation

func attach(host:Node3D):
	surface=SubViewport.new()
	surface.size=Vector2i(1200,960)
	surface.disable_3d=true
	surface.transparent_bg=true
	surface.render_target_update_mode=SubViewport.UPDATE_DISABLED
	host.add_child(surface)
	surface.add_child(self)
	size=surface.size
	font=ThemeDB.fallback_font
	bold=FontVariation.new()
	bold.base_font=font
	bold.variation_embolden=.65
	sprite=Sprite3D.new()
	host.add_child(sprite)
	sprite.texture=surface.get_texture()
	sprite.texture_filter=BaseMaterial3D.TEXTURE_FILTER_LINEAR
	sprite.pixel_size=.00144
	sprite.visible=false
	sprite.no_depth_test=true
	sprite.render_priority=3

func refresh(host):
	var token:=str(host.classic_yoga)+"%d/%d/%d/%d/%s/%s/%s"%[host.menu_tab,host.menu_index,host.coach,host.place,host.graphics.profile(),host.history.sound_on(),host.history.movement_on()]
	token+=str(host.history.save_failed)+str(host.history.voice_on())+str(host.history.hands_on())
	for i in 4: token+=str(host.history.option(i))
	if state==token and sprite.visible: return
	state=token
	tab=host.menu_tab
	index=host.menu_index
	items=host.menu_items()
	vr=host.active or "--photos" in OS.get_cmdline_user_args()
	history=host.history
	coach="Бланш" if tab==12 else ("Йога" if tab==6 and (host.coach!=0 or host.classic_yoga) else host.COACHES[host.coach])
	venue="Дома" if tab==12 else host.COURTS[host.place]
	profile=host.graphics.profile()
	equipment=host.equipment_text(CATALOG[items[index]]) if tab not in [7,9,10,11,12] and items[index]>=0 else ""
	var previous_tab:=7 if not sprite.visible else displayed_tab
	displayed_tab=tab
	sprite.visible=true
	if tab==7 or "--photos" in OS.get_cmdline_user_args(): sprite.position=host.board_node.position
	if tab==7 or "--photos" in OS.get_cmdline_user_args(): sprite.rotation=host.board_node.rotation
	if tab!=7 and previous_tab==7 and not "--photos" in OS.get_cmdline_user_args():
		var camera:Camera3D=host.get_viewport().get_camera_3d()
		if camera:
			var ahead:=-camera.global_basis.z
			ahead.y=0.
			if ahead.length_squared()<.01: ahead=Vector3.FORWARD
			sprite.global_position=camera.global_position+ahead.normalized()*2.15-Vector3.UP*.13
			sprite.look_at(camera.global_position,Vector3.UP,true)
	queue_redraw()
	surface.render_target_update_mode=SubViewport.UPDATE_ONCE

func box(x,y,w,h,c,r=18):
	var style:=StyleBoxFlat.new()
	style.bg_color=c
	style.set_corner_radius_all(r)
	draw_style_box(style,Rect2(x,y,w,h))

func txt(value:String,x,y,px:int,col:Color=PAPER,w:int=1100,strong=false,align=HORIZONTAL_ALIGNMENT_LEFT):
	var f:Font=bold if strong else font
	while px>24 and f.get_string_size(value,HORIZONTAL_ALIGNMENT_LEFT,-1,px).x>w: px-=1
	if f.get_string_size(value,HORIZONTAL_ALIGNMENT_LEFT,-1,px).x>w:
		while value.length()>1 and f.get_string_size(value+"…",HORIZONTAL_ALIGNMENT_LEFT,-1,px).x>w: value=value.left(-1)
		value+="…"
	draw_string(f,Vector2(x,y),value,align,w,px,col)

func _draw():
	if state.is_empty(): return
	box(0,0,1200,960,INK,44)
	for n in range(3):
		draw_line(Vector2(51+n*17,72),Vector2(69+n*17,36),MINT,10,true)
	txt("COURT",126,71,44,PAPER,184,true)
	txt(venue+"   /   "+profile,336,66,30,MUTED,536)
	txt(coach,882,68,34,MINT,262,true,HORIZONTAL_ALIGNMENT_RIGHT)
	var t:=ORDER.find(tab)
	box(48,104,1104,88,CARD)
	txt("‹  "+TITLES[ORDER[posmod(t-1,ORDER.size())]],78,160,32,MUTED,293)
	box(390,112,420,72,SOFT,14)
	txt(TITLES[tab],390,162,38,PAPER,420,true,HORIZONTAL_ALIGNMENT_CENTER)
	txt(TITLES[ORDER[(t+1)%ORDER.size()]]+"  ›",825,160,32,MUTED,297,false,HORIZONTAL_ALIGNMENT_RIGHT)
	var action:="Выбрать"
	if tab==12:
		txt("Вечер с Бланш",48,257,42,PAPER,1000,true)
		var homes:=["Продолжить · последнее место","Copperleaf Cottage · дневной свет","Sable Atelier · вечер"]
		for i in range(3):
			var y:=280+i*91
			box(48,y,1104,80,SOFT if i==index else CARD,16)
			txt(homes[i],82,y+46,34,MINT if i==index else PAPER,1030,i==index)
		txt("Нажми правый стик для напитков, левый — для книги",52,598,30,PAPER)
		txt("Левый стик в стороны · темы разговора",52,650,30,MUTED)
		txt("Курки меняют место  ·  A / Y — разговор  ·  B — выйти",52,702,28,MUTED)
		txt("Руки включены" if history.hands_on() else "Для касаний включи руки в разделе «Звук и руки»",52,748,28,MINT)
		action="К Бланш"
	elif tab==11:
		var flags:=[history.voice_on(),history.sound_on(),history.movement_on(),history.hands_on()]
		for i in 4: flags.append(history.option(i))
		var names:=["Голос Бланш","Дыхание","Звуки движений","Руки в VR · Бланш","Подсчёт повторений по шлему","Адаптация сложности тренировок","Реакция на темп игрока","Музыка танца"]
		txt("Звук, руки и тренировки",48,263,38,PAPER,1030,true)
		for i in range(8):
			var y:=278+53*i
			box(48,y,1104,49,SOFT if i==index else CARD,12)
			txt(names[i],76,y+35,29,MINT if i==index else PAPER,760,true)
			txt("Вкл" if flags[i] else "Выкл",920,y+35,28,MINT if flags[i] else MUTED,175,false,HORIZONTAL_ALIGNMENT_RIGHT)
		var info:="Приседания и подъёмы на носки · параметры независимы"
		match index:
			4: info="Выкл · подход идёт по таймеру. Вкл · счёт по высоте шлема."
			5: info="Выкл · план без изменений. Вкл · при замедлении −2 повтора, +15 с отдыха."
			6: info="Выкл · без подсказок. Вкл · подсказки о ритме без изменения плана."
		txt("Ошибка сохранения настроек" if history.save_failed else info,50,745,27,SUN if history.save_failed else MUTED)
		action="Выключить" if flags[index] else "Включить"
	elif tab==10:
		action=course()
	elif tab==5:
		action=week()
	elif tab==9:
		journal()
		action="Дыхание    ·    "+("вкл" if history.sound_on() else "выкл")
	else:
		action=catalog()
	box(48,782,1104,86,MINT,22)
	txt(("A" if vr else "Enter")+"    "+action,68,838,36,INK,1064,true,HORIZONTAL_ALIGNMENT_CENTER)
	txt("← →  Разделы     ↑ ↓  Выбор     B / X  Назад     Y  Зал" if vr else "← →  Разделы     ↑ ↓  Выбор     X  Назад     C  Зал",48,924,30,MUTED,1104,false,HORIZONTAL_ALIGNMENT_CENTER)

func week()->String:
	var plan:Array=Session.DAYS[index][1]
	var pos:int=history.checkpoint(index)
	for i in range(7):
		var x:=48+159*i
		var chosen:=i==index
		box(x,222,150,98,MINT if chosen else CARD)
		txt("День %d"%(i+1),x,281,31,INK if chosen else PAPER,150,chosen,HORIZONTAL_ALIGNMENT_CENTER)
		if history.checkpoint(i)>0 or not history.last_date(i).is_empty():
			draw_circle(Vector2(x+75,303),5,INK if chosen else SUN)
	txt(Session.DAYS[index][0],48,396,55,PAPER,745,true)
	txt("%d упражнений"%plan.size(),815,391,33,MUTED,337,false,HORIZONTAL_ALIGNMENT_RIGHT)
	for i in range(plan.size()):
		var item:Dictionary=CATALOG[plan[i]]
		var y:=411+44*i
		if i==pos: box(48,y,1104,44,CARD,11)
		txt("%02d"%(i+1),72,y+33,28,MINT if i==pos else MUTED,76,true)
		txt(item.name,154,y+33,30,MUTED if i<pos else PAPER,731)
		txt(dose(item,true),903,y+33,28,MINT if i==pos else MUTED,224,false,HORIZONTAL_ALIGNMENT_RIGHT)
	txt(("Правый хват — заново" if vr else "S — заново") if pos else ("Курки меняют день" if vr else "Q / R меняют день"),54,755,28,MUTED,782)
	var date:String=history.last_date(index)
	if date!="": txt(date,841,748,27,SUN,305,false,HORIZONTAL_ALIGNMENT_RIGHT)
	return "Продолжить с %d из %d"%[pos+1,plan.size()] if pos else "Выбрать день %d"%(index+1)

func dose(d:Dictionary,in_plan:bool)->String:
	return "%d × %d%s"%[mini(2,d.sets) if in_plan else d.sets,d.lo," с" if d.metric=="HOLD" else " повт."]

static func plan_title(id:int)->String:
	return Session.DAYS[-3-id][0]

func title(id:int)->String:
	if tab==7: return ["Бланш","Мира","Ангелина","Йога"][id]
	if id<=-3: return plan_title(id)
	if id<0: return "Всё тело" if id==-1 else "Только стоя"
	return CATALOG[id].name

func catalog()->String:
	var first:=clampi(index-2,0,maxi(0,items.size()-5))
	var id:int=items[index]
	txt("Выбери тренера" if tab==7 else "Выбери тренировку" if tab in [8,0] else "Выбери упражнение",48,263,39,PAPER,926,true)
	txt("%d / %d"%[index+1,items.size()],963,261,30,MUTED,184,false,HORIZONTAL_ALIGNMENT_RIGHT)
	for j in range(first,mini(first+5,items.size())):
		var y:=294+(j-first)*77
		var value:int=items[j]
		var chosen:=j==index
		box(48,y,1104,70,SOFT if chosen else CARD,16)
		if chosen: box(48,y+9,7,52,MINT,3)
		txt("%02d"%(j+1),73,y+47,29,MINT if chosen else MUTED,70)
		txt(title(value),147,y+47,34,MINT if chosen else PAPER,745,chosen)
		var tag:=""
		if tab==7: tag="Сидя" if value==3 else "3D"
		elif value<=-3: tag="%d упр."%Session.DAYS[-3-value][1].size()
		elif value<0: tag="10 упр." if value==-1 else "7 упр."
		else: tag=dose(CATALOG[value],false)
		txt(tag,902,y+47,28,MUTED,224,false,HORIZONTAL_ALIGNMENT_RIGHT)
	var note:=equipment.capitalize()
	if tab==7: note="5 упражнений сидя" if id==3 else "План на 7 дней и отдельные упражнения"
	elif id<=-3: note="Первое упражнение  ·  "+CATALOG[Session.DAYS[-3-id][1][0]].name
	elif id<0: note="Разминка, силовой блок и заминка" if id==-1 else "Без пола и инвентаря"
	if id<=-3 and history.checkpoint(-3-id)>0:
		txt("Правый хват — заново" if vr else "S — заново",52,731,32,SUN)
		return "Продолжить с упражнения %d"%(history.checkpoint(-3-id)+1)
	if tab==7 and id==0 and history.hands_on(): note="Правый стик — подойти · хват или щипок у кисти"
	txt(note,52,731,32,MUTED,1095)
	return "К плану" if tab==7 else "Выбрать"

func journal():
	var rows:Array=history.results()
	for i in range(3):
		var x:=48+i*372
		box(x,228,360,145,CARD)
		txt(str(history.total(["plans","seconds","reps"][i]) if i!=1 else int(history.total("seconds")/60.)),x+24,300,48,MINT,308,true)
		txt(["Программ","Минут","Повторений"][i],x+24,348,30,MUTED,308)
	if rows.is_empty():
		txt("Журнал пока пуст",48,486,44,PAPER,1080,true)
		txt("Здесь появятся завершённые упражнения.",48,550,33,MUTED)
	else:
		var row:Array=rows[index]
		txt("%s   ·   %s   ·   %d / %d"%[row[0],row[1],index+1,rows.size()],48,437,32,MUTED)
		txt(row[3],48,509,44,PAPER,1096,true)
		txt("%s   ·   %d подх.   ·   %d с   ·   %d повт."%[row[2],row[4],row[7],row[6]],48,570,33)
	txt(history.week_summary(Time.get_date_string_from_system()),48,624,28,MINT,1096)
	txt("Звуки движения    %s    ·    %s"%["вкл" if history.movement_on() else "выкл","Правый хват" if vr else "S"],48,683,32,MUTED)
	txt("Ошибка записи" if history.save_failed else "По шлему · %d всего, %d в записи"%[history.total("tracked"),int(rows[index][9]) if not rows.is_empty() and rows[index].size()>9 else 0],48,741,28,SUN if history.save_failed else MUTED)

func course()->String:
	var week_index:=int(index/7)
	var base:=week_index*7
	var done:int=history.course_completed()
	var day:=Session.course_id(index)
	txt("Неделя %d / 12"%[week_index+1],48,251,36,PAPER,360,true)
	txt(("Курки" if vr else "Q / R")+" меняют неделю",404,249,26,MUTED,409)
	txt("%d / 36 занятий"%done,812,249,29,MINT,340,false,HORIZONTAL_ALIGNMENT_RIGHT)
	box(48,270,1104,7,SOFT,3)
	if done>0: box(48,270,1104.*done/36.,7,MINT,3)
	for i in range(7):
		var x:=48+159*i
		var key:=Session.course_id(base+i)
		var chosen:=index==base+i
		var badge:="Отдых" if key<0 else "Занятие"
		if key>=0 and history.checkpoint(key)>0: badge="Пауза"
		elif key>=0 and history.last_date(key)!="": badge="Готово"
		box(x,301,150,101,MINT if chosen else CARD)
		txt("%s  %02d"%[["Пн","Вт","Ср","Чт","Пт","Сб","Вс"][i],base+i+1],x,344,30,INK if chosen else PAPER,150,true,HORIZONTAL_ALIGNMENT_CENTER)
		txt(badge,x,381,24,INK if chosen else MUTED if key<0 else MINT,150,false,HORIZONTAL_ALIGNMENT_CENTER)
	if day<0:
		txt("День отдыха",48,500,53,PAPER,1080,true)
		var following:=Session.next_training(index)
		if following<0:
			txt("Курс пройден" if done==36 else "Конец расписания  ·  Осталось занятий %d"%(36-done),48,581,34,MINT)
			return "К началу" if done==36 else "К пропущенному занятию"
		txt("Дальше   ·   "+Session.plan_name(Session.course_id(following)),48,580,35,MINT)
		txt("В этот день нет обязательной тренировки.",48,665,31,MUTED)
		return "К дню %d"%(following+1)
	var plan:Array=Session.plan_for(day)[1]
	var pos:int=history.checkpoint(day)
	txt(Session.plan_for(day)[0],48,466,44,PAPER,690,true)
	txt(["Вводная","Основная","Полная","Облегчённая"][week_index%4]+"   /   %d упр."%plan.size(),740,460,27,MUTED,412,false,HORIZONTAL_ALIGNMENT_RIGHT)
	for i in range(plan.size()):
		var y:=484+40*i
		var item:Dictionary=CATALOG[plan[i]]
		if i==pos: box(48,y,1104,40,CARD,9)
		txt("%02d"%(i+1),71,y+30,26,MINT if i==pos else MUTED,61)
		txt(item.name,144,y+30,28,MUTED if i<pos else PAPER,754)
		txt(dose(item,true),908,y+30,27,MINT if i==pos else MUTED,219,false,HORIZONTAL_ALIGNMENT_RIGHT)
	if pos: return "Продолжить %d/%d    ·    %s заново"%[pos+1,plan.size(),"Правый хват" if vr else "S"]
	return ("Повторить" if history.last_date(day)!="" else "Выбрать")+" день %d"%(index+1)

