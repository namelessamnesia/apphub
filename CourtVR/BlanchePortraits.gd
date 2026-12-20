extends RefCounted

const FLIRT="Рука на бедре|Через плечо|Собрать волосы|Воздушный поцелуй|Секрет за спиной|В профиль|Довольная улыбка|На повороте|Задумалась|Локоть над головой"
const GESTURES="Который час?|Вот это да!|Реверанс|Поцелуй с двух ладоней|Дай руку|Большой шаг|Ой, шнурок!|Предложение|Обнять себя|Поклон"
const CASUAL="Ладонь у шеи|Оглянуться|Потянуться|Скрестить ноги|В раздумье|Сесть на пол|На краю скамьи|На боку|Отдых на спине|На животе"
const REST="Через спинку|Вытянуться на боку|Подтянуть колени|На согнутой руке|Хвост сидя|Руки на груди|По-турецки|Ноги вверх|Боковая опора|Калачиком"
const FACE=[85,80,10,87,11,81,17,14,12,82,42,44,11,87,14,10,49,81,89,19,81,80,83,85,82,17,10,89,15,81,80,85,89,15,81,10,82,12,83,15]
const YAW=[.12,2.31,-.15,.15,0.,1.14,-.1,1.46,.1,-.26,0.,0.,.05,0.,-.12,.95,0.,.28,0.,.05,.27,-2.35,-.12,.03,.46,1.2,.46,1.2,1.2,1.2,.46,1.2,1.2,1.2,.46,1.2,1.2,1.2,1.2,1.2]

static func pose(r,study,k:int,t:float):
	var wave:=sin(t*1.8)
	var reach:=smoothstep(.35,1.18,fposmod(t,3.2))*(1.-smoothstep(2.,3.2,fposmod(t,3.2)))
	if k>=30:
		rest_pose(r,study,k-30,wave)
		return
	if k>=24:
		study.sample_pose(r,[11,18,14,24,21,27][k-24])
		var head:Vector3=r.point("Head")
		var hip:Vector3=r.point("Hips")
		match k:
			24:
				r.wrist_ik("R",head+Vector3(-.12,.05,.05),Vector3(-.28,-1,.6),Quaternion(Vector3.RIGHT,-2.8))
				r.wrist_ik("L",r.point("LShin")+Vector3(-.05,.055,.07),Vector3.RIGHT,Quaternion.IDENTITY)
			25:
				r.wrist_ik("R",Vector3(-.32,.055,-.27),Vector3.BACK,Quaternion(Vector3.RIGHT,-1.3))
				r.wrist_ik("L",r.point("LShin")+Vector3(.04,.01,.09),Vector3.RIGHT,Quaternion.IDENTITY)
			26:
				hip.y=.535
				r.setup_body(hip,Quaternion.IDENTITY,Quaternion(Vector3.RIGHT,-.09),Quaternion(Vector3.RIGHT,-.19),Quaternion(Vector3.RIGHT,-.18))
				for side in ["L","R"]:
					var s:=1. if side=="L" else -1.
					r.ankle_ik(side,Vector3(.085*s,.096,.6),Quaternion.IDENTITY,Vector3(0,1,1),false)
					r.wrist_ik(side,Vector3(.23*s,.49,-.21),Vector3(s,0,-1),Quaternion(Vector3.RIGHT,-1.4))
			27: r.wrist_ik("R",head+Vector3(-.11,.01,.06),Vector3.DOWN,Quaternion(Vector3.RIGHT,-2.5))
			28:
				r.wrist_ik("R",head+Vector3(-.14,.08,-.1),Vector3.LEFT,Quaternion(Vector3.RIGHT,-2.95))
				r.wrist_ik("L",hip+Vector3(.04,.15,-.16),Vector3.RIGHT,Quaternion(Vector3.RIGHT,-1.5))
				r.ankle_ik("R",hip+Vector3(-.12,-.032,.81),Quaternion(Vector3.RIGHT,-PI/2),Vector3.UP,false)
			29:
				r.wrist_ik("R",head+Vector3(-.085,-.036,.12),Vector3.DOWN,Quaternion(Vector3.RIGHT,-2.7))
				r.wrist_ik("L",head+Vector3(.14,-.07,.12),Vector3.RIGHT,Quaternion(Vector3.RIGHT,-1.4))
		return
	var hips:Vector3=r.rest_point("Hips")
	hips.y-=.032
	hips.x+=.01*wave
	var tilt:=Vector3(.01*wave,0,.04)
	if k in [0,5,8,20,23]: hips.x+=.06
	if k in [1,7,21]: tilt.y=.6 if k==21 else -.6
	if k in [4,12,16,19]: tilt.x=[.22,.1,.38,.58][[4,12,16,19].find(k)]
	if k in [2,9,22]: tilt.z=-.16
	if k==17: hips=Vector3(0,.497,0)
	if k==15: hips.y-=.09
	var chest:=Quaternion.from_euler(tilt)
	var glance:=clampf(-float(YAW[k])*.76,-1.22,1.22)
	var face:=Quaternion.from_euler(Vector3(-.16 if k in [6,13,15,18] else .08,glance,.09*wave))
	r.setup_body(hips,Quaternion.IDENTITY,Quaternion.IDENTITY.slerp(chest,.58),chest,face)
	var head:Vector3=r.point("Head")
	for side in ["L","R"]:
		var s:=1. if side=="L" else -1.
		var foot:Vector3=r.rest_point(side+"Foot")
		var wrist:=hips+Vector3(.24*s,-.065,.06)
		var pole:=Vector3(.7*s,-1,-.24)
		var pitch:=0.
		if k in [0,8,12,20,23] and s<0: foot=Vector3(.13,foot.y,.18)
		if k in [2,6,9,22]: foot.x=.226*s
		if k in [1,3,7,21] and s>0:
			foot=Vector3(.12,.43 if k==3 else .21,-.32)
			pitch=1.04
		match k:
			0,20:
				if s<0: wrist=hips+Vector3(-.18,.08,.07)
				elif k==20: wrist=head+Vector3(.115,-.084,.025)
			2: wrist=head+Vector3(s*.077,.19,.012)
			3: wrist=head+Vector3(-.052,-.04+.07*reach,.16+.31*reach) if s<0 else hips+Vector3(.06,.09,-.19)
			4,23: wrist=hips+Vector3(s*.064,.05,-.185)
			5:
				if s>0: wrist=head+Vector3(.11,-.09,.05)
			6,18: wrist=hips+Vector3(-.17*s,(.42 if k==18 else .29)+.048*s,.184)
			7: wrist+=Vector3(.16*s,.09,.04*s)
			8: wrist=head+Vector3(-.05,-.09,.14) if s<0 else hips+Vector3(-.14,.249,.19)
			9,22:
				if s<0: wrist=head+Vector3(.05,.18,.0)
				elif k==9: wrist+=Vector3(-.18,.16,.12)
			10: wrist=hips+Vector3(.01*s,.27-.055*s,.31)
			11: wrist=head+Vector3(.111*s,-.035,.084)
			12: wrist+=Vector3(.118*s,-.055,.025)
			13: wrist=head+Vector3(.061*s,-.08+.09*reach,.18+.2*reach)
			14: wrist=hips+Vector3(-.12,.293,.57) if s<0 else hips+Vector3(.18,.084,.05)
			15:
				foot.z+=.29*s
				wrist=hips+Vector3(.207*s,.382+.213*s,.39)
			16:
				if s<0: foot=Vector3(-.086,.57,.314)
				wrist=Vector3(-.084+.069*s,.61,.32)
			17:
				foot=Vector3(.12*s,.119,-.42 if s>0 else .42)
				if s>0: pitch=1.42
				wrist=hips+Vector3(.035*s,.296-.09*s,.39)
			19: wrist=hips+Vector3(.61,.06,.08) if s>0 else hips+Vector3(-.04,.09,.205)
		if wrist.y>head.y: pole=Vector3(s,1,.1)
		var bend:=clampf((wrist.y-hips.y)*-4.1,-2.94,-.1)
		if k in [3,13,14,17]: bend=-1.55
		r.ankle_ik(side,foot,Quaternion(Vector3.RIGHT,pitch),Vector3(.12*s,0,1),false)
		r.wrist_ik(side,wrist,pole,Quaternion.from_euler(Vector3(bend,-.17*s,.12*s)))
		if k==13 or (k==3 and s<0): r.Mechanics.gesture(r,side)

static func rest_pose(r,study,k:int,wave:float):
	study.sample_pose(r,[10,24,16,24,11,21,15,27,17,25][k])
	var head:Vector3=r.point("Head")
	var hips:Vector3=r.point("Hips")
	var up:=Quaternion(Vector3.RIGHT,-2.62)
	match k:
		0:
			r.world_rotation("Chest",Quaternion(Vector3.UP,-.56))
			r.world_rotation("Head",Quaternion(Vector3.UP,-.95))
			r.wrist_ik("R",Vector3(-.27,.89,-.187),Vector3.LEFT,Quaternion.IDENTITY)
		1,3,9:
			r.wrist_ik("R",head+Vector3(.06,-.065,.05),Vector3.DOWN,up)
			r.wrist_ik("L",hips+Vector3(.12,.23 if k==1 else .11,-.14),Vector3.UP,Quaternion.IDENTITY)
			if k==9:
				for side in ["L","R"]:
					var s:=1. if side=="L" else -1.
					r.ankle_ik(side,hips+Vector3(.1,.092*s,-.31),Quaternion.IDENTITY,Vector3.RIGHT,false)
					r.wrist_ik(side,head+Vector3(.24,.067*s,.04),Vector3.RIGHT,up)
		2:
			for side in ["L","R"]:
				var s:=1. if side=="L" else -1.
				r.ankle_ik(side,Vector3(s*.077,.098,.33),Quaternion.IDENTITY,Vector3.UP,false)
				r.wrist_ik(side,Vector3(-s*.099,.36+.034*s,.48),Vector3(s,-1,0),Quaternion.IDENTITY)
		4:
			for side in ["L","R"]:
				var s:=1. if side=="L" else -1.
				r.wrist_ik(side,head+Vector3(.08*s,.18,.02*wave),Vector3(s,1,0),up)
		5:
			for side in ["L","R"]:
				var s:=1. if side=="L" else -1.
				r.wrist_ik(side,r.point("Chest")+Vector3(-.133*s,.165,.047*s),Vector3(s,-1,0),Quaternion.IDENTITY)
		6: r.wrist_ik("R",head+Vector3(-.121,.032,.074),Vector3.LEFT,up)
		7:
			for side in ["L","R"]:
				var s:=1. if side=="L" else -1.
				r.ankle_ik(side,hips+Vector3(-.046*s,.398+.04*s*wave,-.394),Quaternion(Vector3.RIGHT,2.7),Vector3.DOWN,false)
				r.wrist_ik(side,head+Vector3(-.14*s,-.05,.07+.07*s),Vector3(s,-1,0),Quaternion.IDENTITY)
		8:
			r.wrist_ik("R",Vector3(-.38,.06,-.16),Vector3.LEFT,Quaternion(Vector3.RIGHT,-1.4))
			r.wrist_ik("L",r.point("Chest")+Vector3(.095,.057,.146),Vector3.RIGHT,up)
