extends RefCounted

# Also read by tools/voice_bank.py. Audio keys are stable per exercise and step.
const OPEN = ["Смотри, начнём вот так. ","Сначала посмотри на меня. ","Начнём с исходного положения. ","Лови подсказку. ","Сейчас покажу. "]
const MOVE = ["А теперь плавно. ","Вот так, без спешки. ","Лови ритм. ","Смотри внимательно. "]
const END = ["И вот ещё что. ","И маленький нюанс. ","Ага, и последнее. ","Почти всё. "]
const SPECIAL = {
"0":["Стопы на ширине плеч, носки чуть врозь. Видишь, у меня вся стопа на полу?","На вдохе отвожу таз назад, будто сажусь на стул. Колени смотрят туда же, куда носки. Глубина комфортная.","А теперь выдох. Оттолкнись всей стопой и встань. Вот так, без рывка."],
"1":["Встань ровно. Если пошатывает, придержись за устойчивую опору.","Поднимаю пятки и замираю на носках. Раз… Видишь, стопы не заваливаются в стороны?","Медленно опусти пятки. Тихонько, будто за стенкой кто-то спит."],
"2":["Выпрямись, плечи отпусти. Перенеси вес на одну стопу.","Поднимаю колено, а вперёд идёт противоположная рука. Раз, и мягко ставлю стопу.","Теперь меняем сторону. Поймали ритм? Раз, два. Корпус остаётся ровным."],
"5":["Стопы на ширине таза. Оставь между ними дорожку, так легче держать равновесие.","Шагаю назад и сгибаю колени. Передняя пятка на полу, заднее колено плавно идёт вниз.","Толкни пол передней стопой и вернись в стойку. Не торопись, я подожду."],
"7":["Сначала посмотри, потом сними шлем. Ладони чуть шире плеч, от головы до пяток одна линия.","На вдохе плавно опускаю грудь. Локти идут немного назад, живот подтянут. Раз, два.","Выдох, оттолкни пол. Грудь и таз поднимаются вместе. Вот в этом весь фокус."],
"9":["Смотри, потом повтори без шлема. Ляг на спину, согни колени, стопы поставь на пол.","На выдохе поднимаю таз. Плечи, таз и колени на одной линии. Выше за счёт поясницы не тянусь.","А теперь медленно вниз. Чувствуешь, как работают ягодицы? Давай ещё раз в своём темпе."],
"10":["Стой ровно, обе стопы на полу. Одну руку вытягиваю вверх.","Тянусь за пальцами в сторону. Плечи остаются над тазом в одной плоскости, грудь смотрит вперёд.","Спокойный выдох. Вернись в центр без пружинок. Ух, как приятно потянуться!"],
"94":["Посмотри на мои ноги. Повторяй только без шлема, на свободном месте. Слегка сгибаю колени.","Прыжком ставлю ноги врозь, руки вверх. Мягко приземляюсь, колени чуть согнуты. Вторым прыжком возвращаюсь. Это один повтор."]
}
var exercise:=-1
var step:=-1
var seconds:=0.
var length:=0.
var caption:=""
var phase:=0.
var finished:=false

func reset():
	exercise=-1
	step=-1
	phase=0.
	caption=""
	finished=false

func advance(dt:float,item:Dictionary,voice,life,enabled:bool):
	var id:int=item.demo
	if exercise!=id:
		reset()
		exercise=id
	if finished: return
	var total:int=item.steps.size()
	if step<0 or seconds>=length:
		if voice.talking: return
		step+=1
		if step>=total:
			finished=true
			caption=""
			phase=0.
			return
		var words:Array=OPEN if step==0 else END if step==total-1 else MOVE
		caption=words[(id+step)%words.size()]+item.steps[step]
		if SPECIAL.has(str(id)): caption=SPECIAL[str(id)][step]
		var event:="teach_setup" if step==0 else "teach_end" if step==total-1 else "teach_move"
		life.feel(event)
		var key:="tech_%d_%d"%[id,step]
		length=maxf(3.1,caption.length()*.074)
		if enabled and ResourceLoader.exists("res://voice/home/"+key+".wav"):
			voice.play_recording(event,key,caption,life,true)
			length=voice.stream.get_length()+.35
		seconds=0.
	seconds+=dt
	# One slow repetition split into setup, load and release. Alternating
	# drills keep both sides in the demonstration.
	var t:=smoothstep(0.,length,seconds)
	var peak:=.56 if id==0 else .5
	if step==0: phase=0.
	elif id==2: phase=.5*(step-1+t)
	elif id==94: phase=t
	elif step==1 and total>=3: phase=peak*t
	elif step==2 and total>=3: phase=lerpf(peak,1.,t)
	else: phase=t
