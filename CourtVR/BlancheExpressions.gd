extends RefCounted
const FIRST=164
# Brow lift, inner lift, asymmetry / lids, gaze X,Y / smile, gap, lip skew / pitch, roll, detail.
# 5 is neutral except lids (3), gap and detail (0). Details 1–4 flush, 5–9 tears.
const KEYS=[
	"565456405650", # 0 Тихая печаль
	"465858305850", # 1 Разочарование
	"675322425370", # 2 Тоска по близкому
	"48348420566p", # 3 Обида
	"675456717581", # 4 Грустная улыбка
	"455655435670", # 5 Опустошённость
	"47542831577b", # 6 Вина
	"685351305355", # 7 Сдерживает слёзы
	"685455205659", # 8 Тихий плач
	"495955185659", # 9 Рыдания
	"555455705550", # 10 Довольная улыбка
	"665858805772", # 11 Смущённая радость
	"55735581757w", # 12 Игривое подмигивание
	"86515584545p", # 13 Приятное удивление
	"765355945552", # 14 Радость встречи
	"555955805250", # 15 Облегчение
	"65638270856b", # 16 Сдерживаемый смешок
	"548455808280", # 17 Самодовольная улыбка
	"785355945457", # 18 Слёзы счастья
	"645855995272", # 19 Хохот
	"315455405550", # 20 Раздражение
	"424351435350", # 21 Досада
	"325483304660", # 22 Злой взгляд искоса
	"41742421857n", # 23 Презрение с отвращением
	"535155345560", # 24 Возмущённое недоумение
	"215352405850", # 25 Холодная злость
	"325955305650", # 26 Сдерживает гнев
	"21545533565t", # 27 Стиснутые зубы
	"32432535557p", # 28 Упрёк
	"11545519545n", # 29 Вспышка ярости
	"737215405540", # 30 Настороженность
	"57533742576b", # 31 Предчувствие
	"685255714562", # 32 Нервная улыбка
	"86505554575p", # 33 Внезапный испуг
	"775055435550", # 34 Оцепенение
	"42595522575t", # 35 Зажмурилась
	"585151245350", # 36 Надвигающаяся угроза
	"585255325658", # 37 Страх со слезами
	"675185265780", # 38 Паника
	"765055195550", # 39 Крик ужаса
	"855255505550", # 40 Лёгкое удивление
	"865185525540", # 41 Неожиданная новость
	"43855540559s", # 42 Недоумение с прищуром
	"765252825450", # 43 Озарение
	"875155955450", # 44 Приятный сюрприз
	"87525350565b", # 45 Скрытое удивление
	"86515156535p", # 46 Вау
	"628485838581", # 47 Ироничное недоверие
	"975055535650", # 48 Нет слов
	"985055595550", # 49 Крайнее изумление
	"445568305660", # 50 Брезгливость
	"32548233656n", # 51 Неприятный запах
	"33595530555p", # 52 Горький вкус
	"42742421858n", # 53 Брезгливая гримаса
	"67515833575t", # 54 Испуг от гадости
	"44555571455n", # 55 Вежливая улыбка
	"43742621362s", # 56 Отворачивается
	"31545527565l", # 57 Показывает язык
	"56535830575p", # 58 Подступает тошнота
	"32595515545n", # 59 Крайнее отвращение
	"434555405350", # 60 Холодное презрение
	"439455719570", # 61 Скептическая ухмылка
	"544415406350", # 62 Взгляд искоса
	"445557405150", # 63 Свысока
	"558467707380", # 64 Снисходительная улыбка
	"534351405350", # 65 Закатывает глаза
	"555625435270", # 66 Скука
	"32842562857n", # 67 Язвительная усмешка
	"547955707260", # 68 Превосходство
	"655415958280", # 69 Открытая насмешка
	"565758806772", # 70 Улыбка от комплимента
	"766185535552", # 71 Поймали взгляд
	"545252716852", # 72 Кокетство
	"57532742566b", # 73 Прикусила губу
	"665555945594", # 74 Улыбка с румянцем
	"865155505653", # 75 Оговорка
	"566352717562", # 76 Прячет неловкость
	"42595532575t", # 77 Мучительное воспоминание
	"475498405874", # 78 Избегает взгляда
	"675955965294", # 79 Смущённый смех
	"554385717650", # 80 Взгляд украдкой
	"575352805872", # 81 Взаимная симпатия
	"665355725590", # 82 Заворожённость
	"565382706382", # 83 Мечтательность
	"875155965453", # 84 Долгожданная встреча
	"65635581867w", # 85 Флирт
	"56585881577b", # 86 Любовное сообщение
	"55595551545p", # 87 Ждёт поцелуя
	"685455935477", # 88 После признания
	"665455807592", # 89 Глубокая нежность
	"855115535550", # 90 Подозрение
	"325382405850", # 91 Ревнивый взгляд
	"42538283568t", # 92 Натянутая улыбка
	"46542741576b", # 93 Сравнение с соперницей
	"435385305250", # 94 Показное безразличие
	"45542520567p", # 95 Надутые губы
	"63835371889s", # 96 Ревнивый сарказм
	"215412405850", # 97 Скрытая ревность
	"585324325668", # 98 Страх потери
	"427155355580", # 99 Возмущённый вопрос
	"775155435530", # 100 Растерянность
	"685455707672", # 101 Улыбка сквозь боль
	"44532520555p", # 102 Обиженные губы
	"45585840588b", # 103 Молчаливая обида
	"445556305250", # 104 Задетая гордость
	"325352405880", # 105 Укор
	"32538331566b", # 106 Обида со злостью
	"585351405355", # 107 Сдерживает слёзы
	"485955305859", # 108 Тихий плач
	"685355345476", # 109 За что
	"85515853565p", # 110 Поняла ошибку
	"77531550555b", # 111 Поймали на лжи
	"676352707680", # 112 Неловкая шутка
	"56542741576b", # 113 Перед признанием
	"465858425950", # 114 Виноватый взгляд вниз
	"32595532575t", # 115 Мучительное сожаление
	"585252435870", # 116 Робкое признание
	"475428405770", # 117 Понимание чужой боли
	"585455205658", # 118 Раскаяние
	"685355615684", # 119 Просьба простить
	"665222405552", # 120 Все смотрят
	"575458706775", # 121 Краснеет
	"46552840582b", # 122 Отводит глаза
	"465358405754", # 123 Самообладание
	"46535240595h", # 124 Прячется в плечи
	"32595532575n", # 125 Мучительный стыд
	"535975435334", # 126 Скрывает румянец
	"585437305778", # 127 Унижение
	"445858405954", # 128 Низко опущенная голова
	"455657435680", # 129 Опустошение после стыда
	"545455706450", # 130 Тихая гордость
	"565858805772", # 131 Скромность
	"558455708280", # 132 Уверенность
	"545355505250", # 133 Достоинство
	"665382935373", # 134 Гордость за подругу
	"555955805350", # 135 После тяжёлого труда
	"647382817680", # 136 Я же говорила
	"425455505350", # 137 Вопреки сомнениям
	"775352815357", # 138 Гордость со слезами
	"755355985260", # 139 Триумф
	"675382705381", # 140 Белая зависть
	"536385525550", # 141 Чужой успех
	"43545841585b", # 142 Болезненное сравнение
	"44542583565t", # 143 Неискреннее поздравление
	"445315405250", # 144 Безразличие напоказ
	"47532220568p", # 145 Почему не я
	"43835540769s", # 146 Скепсис
	"214352406850", # 147 Скрытая зависть
	"465658315670", # 148 Горечь
	"325352617750", # 149 Решимость
	"546455405560", # 150 Едва заметная досада
	"575467305750", # 151 Погасшее предвкушение
	"778235525570", # 152 Не верит услышанному
	"575456706672", # 153 Вежливая улыбка после отказа
	"465578405870", # 154 Прощается с надеждой
	"47533520556p", # 155 Разочарование в близком
	"43545940585b", # 156 Недовольство собой
	"557424617670", # 157 Горькая усмешка
	"485454305768", # 158 Слёзы после долгого ожидания
	"565657505671", # 159 Тихое принятие
]

var current:=-1
var age:=0.
var strength:=0.
var brow:=Vector4.ZERO # lift, inner slope, sided lift, eye opening
var lips:=Vector4.ZERO # smile, opening, skew, protrusion
var detail:=Vector4.ZERO # blush, nose wrinkle, teeth, tongue
var gaze:=Vector4.ZERO # horizontal, vertical, pitch, roll
var lids:=Vector4.ZERO # closure, wink, tears, shrug
var wanted:=[Vector4.ZERO,Vector4.ZERO,Vector4.ZERO,Vector4.ZERO,Vector4.ZERO]
var history
var story:=-1
var doubts:=0
var accent:=1.

# Yaw in degrees, lower lid tension, pressed lips, chin, shoulder lift, flushing.
# Signed yaw is independent of the pupil target so a glance can lead a turn.
const ACTING={
	100:[-5,.05,.0,.06,.04,.10], 101:[7,.38,.51,.35,.08,.26],
	102:[12,.18,.15,.8,.06,.12], 103:[-12,.24,.84,.36,.16,.13],
	104:[10,.19,.56,.45,0.,.08], 105:[-6,.34,.38,.19,.01,.1],
	106:[6,.58,.19,.49,.1,.26], 107:[-2,.48,.86,.75,.14,.31],
	108:[-4,.63,.36,.77,.29,.46], 109:[5,.44,.08,.51,.14,.32],
	110:[0,.02,.02,.09,.09,.13], 111:[-4,.14,.88,.3,.13,.23],
	112:[6,.27,.22,.12,.34,.32], 113:[-10,.25,.61,.14,.13,.21],
	114:[0,.17,.09,.07,.12,.19], 115:[-4,.81,.05,.59,.31,.39],
	116:[-5,.24,.05,.18,.07,.22], 117:[-13,.31,.68,.41,.09,.16],
	118:[1,.52,.38,.86,.14,.39], 119:[3,.32,.26,.19,.03,.16],
	120:[-2,.04,.43,.21,.34,.38], 121:[6,.28,.19,.32,.32,.92],
	122:[-25,.13,.42,.25,.55,.63], 123:[-4,.17,.91,.58,.27,.67],
	124:[0,.17,.59,.41,1.,.82], 125:[3,.72,.08,.62,.36,.96],
	126:[31,.39,.03,.26,.37,.87], 127:[-8,.43,.39,.59,.38,.77],
	128:[1,.23,.39,.43,.48,.59], 129:[-6,.15,.0,.0,.03,.35],
	150:[-3,.22,.54,.29,.04,.06], 151:[7,.18,.39,.51,.08,.07],
	152:[-13,.08,.04,.07,.08,.1], 153:[4,.19,.48,.17,.12,.29],
	154:[-7,.12,.24,.32,.06,.1], 155:[9,.4,.36,.73,.15,.23],
	156:[-4,.34,.77,.38,.21,.41], 157:[-10,.37,.31,.23,.12,.22],
	158:[5,.54,.62,.72,.18,.28], 159:[-3,.12,.18,.12,0.,.11]
}
var nuance:=Vector4.ZERO # lower lid, lip press, chin lift, wet trail
var pose:=Vector4.ZERO # turn, pitch, shoulder elevation, roll
var eye_target:=Vector4.ZERO
var return_look:=0.
var release:=0.

func direct(dt:float,a:float,life):
	var row:Array=ACTING.get(current,[])
	var face:=Vector4.ZERO
	var body:=Vector4.ZERO
	eye_target=wanted[3]*a
	release=0.
	if row.is_empty() or a<=0.:
		nuance=nuance.lerp(face,1.-exp(-dt*6.))
		pose=pose.lerp(body,1.-exp(-dt*5.))
		return
	var lead:=smoothstep(.09,.54,age)
	var after:=smoothstep(.72,1.47,age)
	var late:=smoothstep(1.72,2.75,age)
	var pivot:=smoothstep(.48,.86,age)
	face=Vector4(row[1],row[2],row[3],0.)
	body=Vector4(deg_to_rad(row[0]),0.,row[4],0.)
	# Catch the listener's eye before looking away, or look back after an admission.
	if current<110:
		eye_target.x*=pivot
		body.x*=pivot
		if current in [100,105,106,109]: eye_target.x*=.36
		if current==104: body.y=-.12
		if current in [107,108]:
			body.y=.14*lead if current==108 else -.065
			face.z+=.11*sin(26.*age)*after
	elif current<120:
		var glance_back:=smoothstep(return_look,return_look+.38,age)
		if current in [111,113,116,117,119]:
			eye_target.x+=(-.13 if current!=111 else .04)*(1.-pivot)
			eye_target.y+=.106*(1.-pivot)
			eye_target.x*=1.-.88*glance_back
			body.x*=1.-.62*glance_back
			body.y=.08*(1.-glance_back)
		if current==114: body.y=.18
		if current==116 or current==119: eye_target.y=-.115*after
		if current==112: body.z*=1.-.74*late
	elif current<130:
		body.y=.065
		if current in [122,126]: body.x*=lead
		if current in [124,128]: body.y=.22
		if current==124: eye_target.y=-.166*after
		if current==129: body.y=.17*after
		if current==120: eye_target.x+=.28*smoothstep(1.05,1.25,age)
		if current==126: body.y=-.07
	else:
		# The initial expectation drops before the shoulders settle.
		release=(1.-pivot)*a
		body.y=.082*after
		body.z*=1.-.64*after
		if current in [151,154,156,159]: eye_target.y+=.056*after
		if current==159: body.y-=.18*late
	face.w=smoothstep(.44,2.45,age)*wanted[4].z
	if life.speaking: face.y*=1.-.89*smoothstep(.015,.28,life.speech.x)
	nuance=nuance.lerp(face*a,1.-exp(-dt*9.))
	pose=pose.lerp(body*a*lead,1.-exp(-dt*6.))

func choose(event:String,life)->int:
	var low:bool=life.mood<-.18 or life.tired
	var close:bool=history!=null and history.affection>=3
	var supported:bool=history!=null and ("comfort" in history.recent or "hug" in history.recent)
	if event.begins_with("alarm_"): return 33
	if event.begins_with("portrait_"): return int(event.get_slice("_",1))
	if event.begins_with("private_"): return 15 if event=="private_stop" else 47
	if event.begins_with("visitor_"):
		return 33 if int(event.get_slice("_",1)) in [5,6,7] else 14
	if event.begins_with("ball_"): return 16 if event=="ball_miss" else 12
	if event.begins_with("advice_"):
		var stage:=event.get_slice("_",2)
		if stage=="ask": return 47 if not low else 4
		if stage in ["ra","rb"]:
			var story_id:=int(event.get_slice("_",1))
			if story_id in [8,74]: return 19 if not low else 16
			return 14 if stage=="ra" else 16
		return 4 if low else (12 if close else 10)
	if event.begins_with("us_"):
		if event in ["us_pause","us_quiet","us_night"]: return 15 if not low else 4
		var part:=event.get_slice("_",1)
		if part in ["8","6","3"]: return 47 if event.ends_with("_q") else 4
		if part in ["1","7","14","15","dance"]: return 16 if low else 19
		if part=="4": return 85 if event.ends_with("_q") else 74
		if part=="9": return 72 if event.ends_with("_b") else 81
		if part=="13": return 76 if event.ends_with("_q") else 88
		if part in ["5","tender","hand","hug"]: return 89 if close else 70
		return 0 if low else (84 if close else 14)
	if event.begins_with("reply_"):
		var group:=int(event.get_slice("_",1))
		if group==15: return 154 if supported else 155
		if group==9: return 93 if close else 98
		if group==10: return 101 if supported else 105
		if group==8: return 81 if close else 70
		return [0,16,26,31,47,55,61,76,70,93,105,116,122,137,148][group]
	if event.begins_with("memo_"):
		var id:=int(event.get_slice("_",1))
		var second:=event.get_slice("_",2)!="a"
		if id>=FIRST: return 2*(id-FIRST)+int(second)
		if id==135: return 46 if event.ends_with("_return") else (12 if second else 16)
		if id==140: return 4 if second else 2
		if id==147 and not second and low: return 156
		if id==150: return 117 if second else 114
		if id==149: return 18 if second else 0
		if id==147: return 149 if second else 140
		if id==156: return 19 if second else 30
		if id==115: return 104 if second else 101
		if id in [12,13,14,15,16,17]: return 32 if second else 30
		if id==142 and event.ends_with("_c"): return 51
		if id==146: return 5 if low else 0
		var theme:int=preload("res://BlancheAlbum.gd").INDEX[id][0]
		if theme==8: return (89 if close else 81) if second else (83 if supported else 80)
		match life.style:
			"sad": return 4 if supported else (1 if low else 0)
			"fear": return 31 if low else 30
			"fun": return (16 if low else 19) if second else 10
			"think": return 42 if second else 40
		return 10 if not low else 0
	match event:
		"welcome","welcome_back","return_hug": return 0 if low else (84 if close else 14)
		"laugh","again": return 16 if low else 19
		"jump","wave": return 43 if low else 13
		"hard","quiettime","habit_low": return 5 if low else 0
		"comfort","listen": return 4 if low else (88 if close else 15)
		"hold","hug","linger","both","cheek": return 15 if low else (89 if close else 70)
		"stare": return 78 if low else (85 if close else 71)
		"space","drop": return 20 if low else 33
		"doubt","guard","perspective","pause":
			if story in range(239,244): return 158 if doubts>1 and low else 154
			if story in [150,115] or story in range(214,229): return 107 if doubts>=2 else 100
			if event=="guard": return 101 if supported else 103
			if event=="pause": return 106 if low else 105
			return 47 if life.mood>.35 else 42
		"repair": return 4 if supported else 103
		"news_0_3","news_2_3": return 138 if history!=null and history.friends.progress.size()>=3 else 134
		"news_1_3": return 135
		"phone_ask","friend_ask": return 10
		"habit_close": return 89
		"habit_late","rest","night": return 15
		"go","train_start": return [10,12,131].pick_random()
		"train_mid","teach_move": return [130,132,134].pick_random()
		"teach_setup","train_next","next": return [10,11,13].pick_random()
		"teach_end","set","train_set": return [14,17,135,136].pick_random()
		"train_pause","idle": return 15 if low else [11,70,81].pick_random()
		"done","train_done": return [18,19,138,139].pick_random()
	return -1

func begin(event:String,life):
	current=choose(event,life)
	age=0.
	accent=1.
	return_look=1.18 if history!=null and ("comfort" in history.recent or history.affection>=3) else 1.92
	if current<0 or current>=KEYS.size():
		current=-1
		return
	var key:String=KEYS[current]
	var v:=[]
	for i in range(11): v.append(float(key[i]))
	var d:=key[11]
	var wet:=float(d) if d.is_valid_int() else 0.
	var blush:=wet/4. if wet<5. else .24
	if history!=null:
		if history.seen.get(event,0)>0: accent*=.91
		if life.tired: accent*=.86
		if life.mood<-.2 and current in range(10,20): accent*=.72
		if event.ends_with("_b") and history.recent.size()>0:
			var prior:String=history.recent.back()
			if prior.begins_with("reply_") or prior=="repair": accent*=.76
	wanted[0]=Vector4((v[0]-5.)*.25,(v[1]-5.)*.25,(v[2]-5.)*.25,maxf(0.,3.-v[3])/3.)
	wanted[1]=Vector4((v[6]-5.)*.25,v[7]/9.,(v[8]-5.)*.25,1. if d=="p" else (-.8 if d=="b" else 0.))
	wanted[2]=Vector4(blush,float(d=="n"),float(d=="t"),float(d=="l"))
	wanted[3]=Vector4((v[4]-5.)*.058,(v[5]-5.)*.034,(v[9]-5.)*.069,(v[10]-5.)*.059)
	wanted[4]=Vector4(maxf(0.,v[3]-3.)/6.,1. if d=="w" else (.72 if d=="s" else 0.),maxf(0.,wet-4.)*.2,float(d=="h"))

func tick(dt:float,life):
	age+=dt
	var idle=life.posture.idle
	var active:bool=current>=0 and not life.asleep and (life.duration>0. or life.speaking or (idle.kind>=idle.NECK and idle.amount>.12))
	var fast:=current in [33,39,40,41,45,49,54,71,90,100,110]
	var a:=accent if active else 0.
	direct(dt,a,life)
	var rate:=1.-exp(-dt*((19. if fast else 9.) if active else 5.))
	strength=lerpf(strength,a,rate)
	var arch:Vector4=wanted[0]*a
	arch.x+=release*.43
	if current in [101,107,108,116,118,119,127,158]: arch.y=maxf(arch.y,.89*a)
	brow=brow.lerp(arch,rate)
	gaze=gaze.lerp(eye_target,1.-exp(-dt*(16. if active else 5.)))
	var skin:Vector4=wanted[2]*a
	if ACTING.has(current):
		skin.x=ACTING[current][5]*a*smoothstep(.08,1.22,age)
	detail=detail.lerp(skin,rate*.62)
	# During a reflective reaction the eyes move before the mouth. Leave speech independent.
	var delay:=.055 if current in range(100,130) or current>=150 else .018
	var onset:=smoothstep(delay,delay+.125,age) if active and not fast else 1.
	var mouth:Vector4=wanted[1]*a*onset
	var lid:Vector4=wanted[4]*a
	if current in [101,112,119,121,153,157]:
		mouth.y=0.
		mouth.x=maxf(mouth.x,.47*a)
	if current==102: mouth.w=.78*a
	if current==115 or current==125:
		mouth.y=.29*a
		detail.z=a
	if current in [103,114,128]: lid.x=minf(lid.x,.58*a)
	if current in [107,108,118,127,158]: mouth.z+=.085*sin(age*25.)*nuance.w
	if current>=150:
		mouth.x=lerpf(mouth.x,.31*a,release)
		lid.x*=1.-release
		if current==159: mouth.x+=.24*smoothstep(1.92,2.65,age)*a
	lid.y*=smoothstep(.08,.24,age)*(1.-smoothstep(.38,.64,age)) if current in [12,85] else 1.
	lid.z*=smoothstep(.22,1.5,age)
	if current in [9,19,79]: mouth.y*=.79+.21*sin(age*17.)
	if current==39 or current==29: mouth.y*=1.-.75*smoothstep(.65,1.7,age)
	lips=lips.lerp(mouth,rate*.81)
	lids=lids.lerp(lid,rate)
