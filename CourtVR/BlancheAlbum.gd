extends RefCounted
const TOPICS=["О себе","Лион и детство","Семья","Подруги","Школа и спорт","Странное","Учёба и работа","Поездки","Мы вдвоём","Кино","Музыка","Еда","Стиль и дом","Мечты","Тредс","Взгляды","Подруги · чат","Одноклассники","Соседи родителей","Грусть · истории","Радость · истории","Злость · истории","Страх · истории","Удивление · истории","Отвращение · истории","Презрение · истории","Смущение · истории","Влюблённость · истории","Ревность · истории","Обида · истории","Вина · истории","Стыд · истории","Гордость · истории","Зависть · истории","Разочарование · истории"]
const INDEX=[[1,"soft"],[1,"fun"],[1,"soft"],[1,"sad"],[1,"soft"],[1,"fun"],[4,"sad"],[4,"fun"],[4,"soft"],[4,"fun"],[4,"sad"],[4,"fun"],[5,"fear"],[5,"fear"],[5,"fear"],[5,"fear"],[5,"fear"],[5,"fear"],[2,"soft"],[2,"sad"],[2,"fun"],[2,"soft"],[2,"soft"],[2,"sad"],[3,"fun"],[3,"soft"],[3,"sad"],[3,"sad"],[3,"fun"],[3,"soft"],[7,"soft"],[7,"fun"],[7,"sad"],[7,"soft"],[7,"fun"],[7,"soft"],[6,"soft"],[6,"sad"],[6,"soft"],[6,"fun"],[6,"sad"],[6,"fun"],[8,"soft"],[8,"fun"],[8,"soft"],[8,"fun"],[8,"sad"],[8,"soft"],[0,"soft"],[0,"soft"],[0,"soft"],[0,"soft"],[0,"soft"],[0,"soft"],[0,"soft"],[14,"fun"],[14,"think"],[14,"fun"],[14,"think"],[14,"fun"],[14,"fun"],[14,"fun"],[14,"fun"],[14,"fun"],[14,"fun"],[14,"fun"],[14,"fun"],[15,"think"],[15,"think"],[15,"think"],[15,"think"],[15,"think"],[15,"think"],[9,"soft"],[9,"fun"],[9,"fear"],[9,"soft"],[9,"fun"],[9,"soft"],[9,"fun"],[10,"soft"],[10,"fun"],[10,"soft"],[10,"soft"],[10,"fear"],[10,"sad"],[10,"fun"],[11,"soft"],[11,"fun"],[11,"soft"],[11,"fun"],[11,"soft"],[11,"fun"],[11,"soft"],[12,"soft"],[12,"fun"],[12,"soft"],[12,"fun"],[12,"soft"],[12,"soft"],[12,"fun"],[13,"soft"],[13,"soft"],[13,"sad"],[13,"fun"],[13,"soft"],[13,"soft"],[13,"fun"],[3,"soft"],[3,"sad"],[3,"fun"],[2,"fun"],[2,"soft"],[0,"think"],[0,"think"],[0,"think"],[16,"fun"],[16,"fun"],[16,"soft"],[16,"soft"],[16,"soft"],[16,"fun"],[16,"think"],[16,"fun"],[16,"soft"],[16,"fun"],[16,"think"],[16,"fun"],[14,"fun"],[14,"think"],[14,"fun"],[14,"fun"],[14,"soft"],[14,"fun"],[14,"fun"],[14,"fun"],[14,"soft"],[14,"fun"],[14,"soft"],[14,"fun"],[14,"think"],[14,"think"],[14,"fun"],[14,"fun"],[14,"fun"],[14,"fun"],[14,"soft"],[14,"fun"],[17,"fun"],[17,"soft"],[17,"sad"],[17,"fun"],[17,"think"],[17,"soft"],[17,"fun"],[17,"soft"],[18,"fun"],[18,"soft"],[18,"think"],[18,"fun"],[18,"sad"],[18,"soft"],[18,"fun"],[18,"soft"],[19,"sad"],[19,"sad"],[19,"sad"],[19,"sad"],[19,"sad"],[20,"fun"],[20,"fun"],[20,"fun"],[20,"fun"],[20,"fun"],[21,"think"],[21,"think"],[21,"think"],[21,"think"],[21,"think"],[22,"fear"],[22,"fear"],[22,"fear"],[22,"fear"],[22,"fear"],[23,"think"],[23,"think"],[23,"think"],[23,"think"],[23,"think"],[24,"think"],[24,"think"],[24,"think"],[24,"think"],[24,"think"],[25,"think"],[25,"think"],[25,"think"],[25,"think"],[25,"think"],[26,"soft"],[26,"soft"],[26,"soft"],[26,"soft"],[26,"soft"],[27,"soft"],[27,"soft"],[27,"soft"],[27,"soft"],[27,"soft"],[28,"think"],[28,"think"],[28,"think"],[28,"think"],[28,"think"],[29,"sad"],[29,"sad"],[29,"sad"],[29,"sad"],[29,"sad"],[30,"sad"],[30,"sad"],[30,"sad"],[30,"sad"],[30,"sad"],[31,"sad"],[31,"sad"],[31,"sad"],[31,"sad"],[31,"sad"],[32,"fun"],[32,"fun"],[32,"fun"],[32,"fun"],[32,"fun"],[33,"think"],[33,"think"],[33,"think"],[33,"think"],[33,"think"],[34,"think"],[34,"sad"],[34,"sad"],[34,"think"],[34,"sad"]]

static func calendar(date:Dictionary)->String:
	var m:int=date.month
	var d:int=date.day
	if m==12:
		if d==8: return "lights"
		if d>=15 and d<=23: return "dec"
		if d==24: return "eve"
		if d==25: return "xmas"
		if d==31: return "endyear"
		if d>=26: return "soon"
	if m==1 and d<=6: return "newyear" if d==1 else "january"
	if m==5 and d==14: return "birthday"
	if date.get("weekday",0)==5 and date.get("hour",0)>=16: return "friday"
	return ""

static func pick(memory,topic:int)->int:
	var choices:=[]
	for i in range(INDEX.size()):
		if INDEX[i][0]==topic: choices.append(i)
	var key:="album_"+str(topic)
	if not memory.decks.has(key) or memory.decks[key].is_empty():
		choices.shuffle()
		if choices.back()==memory.last.get(key,-1): choices.reverse()
		memory.decks[key]=choices
	var id:int=memory.decks[key].pop_back()
	memory.last[key]=id
	return id

static func tone(key:String)->String:
	if key.begins_with("us_"):
		var id_text:=key.get_slice("_",1)
		if id_text in ["7","14","15","dance"]: return "fun"
		if id_text in ["3","6","8"]: return "think"
		return "soft"
	if key.begins_with("memo_"):
		return INDEX[int(key.get_slice("_",1))][1]
	if key in ["guard","pause","hard","habit_low"]: return "sad"
	if key in ["repair","perspective","habit_midweek","habit_work","news_1_2"]: return "think"
	if key in ["jump","laugh","doubt","again","news_0_3","news_2_3","habit_weekend"]: return "fun"
	return "soft"
