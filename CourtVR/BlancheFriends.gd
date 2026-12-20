extends RefCounted
# Story progress is local to this save. No system contacts or microphone.
const NAMES=["Ирис","Нора","Самия"]
# Incoming message, reply, mode, mood change, days until the next step.
const THREADS=[
	[
		["Мне дали ключ от старой пекарни. Можно я пока просто похожу там одна?","","private",-.08,1],
		["В среду пробуем с папой печь на старой печке. Что взять?","Жиль наверняка забудет очки. А я принесу его любимые груши.","text",.05,1],
		["У нас с папой первый заказ. Я боюсь снова брать слишком много.","Ирис, начни с одного противня. Остальным пока можно сказать, что мест нет.","voice",-.04,2],
		["Первый противень продали. Второй оставили себе. Папа счастлив.","Отложите кусочек у края. С хрустящей корочкой, ты знаешь.","text",.19,5],
		["Папа впервые доверил мне замес. Видела бы ты его лицо, когда я выключила таймер.", "Пусть теперь он поставит чайник. А я зайду за тёплой булкой.", "text", 0.11, 3],
		["Открываю по субботам на час раньше. Придёшь придумать завтрак для бегунов?", "Только если дадите мне фартук. После тренировки зайдём вдвоём.", "text", 0.09, 0]
	],[
		["Мастерскую Антуана закрывают на ремонт. Успеем записать звонки?","Спрошу у папы, где наша старая плёнка. Сравним звук.","text",.08,1],
		["На старой записи слышно, как мы с мамой спорим. Пожалуйста, не включай при других.","","private",-.12,1],
		["Антуан согласен. Что оставляем в начале?","Оставь скрип двери перед звонками. Я от него сразу вспоминаю наш двор.","voice",.09,1],
		["Скрип оставила. Антуан узнал дверь с первой секунды.","Можно я дам послушать папе только фрагмент с дверью?","text",.14,5],
		["Мама разрешила оставить наш смех в конце. Придёшь на показ?", "Конечно. Оставь нам два места поближе к проходу.", "text", 0.11, 3],
		["Зрители решили, что скрип двери сыграла скрипка. Оставить это в титрах?", "Да! Напиши, что в роли скрипки выступила дверь нашего дома.", "text", 0.09, 0]
	],[
		["Малик согласился рассказать про ночную смену. Кто его встретит утром?","Встречу у ворот. Возьму два кофе и запасной ключ.","text",.06,1],
		["Малик попросил убрать кусок про семью. Удаляю и исходник.","","private",-.06,1],
		["Ребята спорят, чем открыть выпуск про утро. Есть идея?","Давайте начнём со звука ключей. Когда один человек уходит, а другой возвращается.","voice",.1,1],
		["Поставили ключи в начало. Лейла слушала в автобусе до выезда!","Сохрани мне выпуск. Хочу послушать его по дороге на первую группу.","text",.17,5],
		["После эфира позвонила ещё одна водительница. Хочет записать рассвет с конечной.", "Возьми второй микрофон. Вдруг снова запоют дрозды.", "text", 0.11, 3],
		["На конечной было так тихо, что слышно, как водительница перелистывает книгу.", "Сохрани этот кусок. Хочу дать его послушать бабушке.", "text", 0.09, 0]
	]
]
var progress:={}
var last_friend:=-1

static func local_day(date:Dictionary)->int:
	return int(Time.get_unix_time_from_datetime_dict({"year":date.year,"month":date.month,"day":date.day})/86400.)

func choose(date:Dictionary,mood:float)->int:
	if date.hour<7 or date.hour>=23: return -1
	var today:=local_day(date)
	var best:=-1
	var score:=-100.
	for friend in range(NAMES.size()):
		var entry=progress.get(friend,{})
		if not entry is Dictionary: continue
		var step=int(entry.get("step",0))
		if step<0 or step>=THREADS[friend].size() or int(entry.get("due",0))>today: continue
		var weight:=5. if entry.get("draft",false) else 0.
		if friend==last_friend: weight-=.8
		if friend==0 and (date.weekday==3 or date.hour<10): weight+=2.
		if friend==1 and date.hour>=18: weight+=2.
		if friend==2 and (date.weekday==5 or date.hour in range(10,18)): weight+=2.
		if mood<.12 and THREADS[friend][step][2]=="voice": weight-=3.
		if weight>score:
			best=friend
			score=weight
	return best

func row(friend:int)->Array:
	return THREADS[friend][progress.get(friend,{}).get("step",0)]

func draft(memory,friend:int):
	var entry:Dictionary=progress.get(friend,{})
	entry.draft=true
	progress[friend]=entry
	memory.record("friend_draft",NAMES[friend])

func finish(memory,friend:int,date:Dictionary):
	var line:=row(friend)
	var today:=local_day(date)
	var step:int=progress.get(friend,{}).get("step",0)
	progress[friend]={"step":step+1,"date":today,"due":today+line[4],"draft":false}
	last_friend=friend
	memory.mood=clampf(memory.mood+line[3],-1.,1.)
	memory.record("friend_"+line[2],NAMES[friend]+" "+str(step))
