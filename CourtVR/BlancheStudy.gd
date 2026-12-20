extends RefCounted

# Keep the order of the five reference sheets. All targets are in skeleton space.
const TITLES=[
	"Стоя|Руки на поясе|Руки скрещены|Руки за спиной|Привет|В сторону|Победа|Готовность|Бедро|Наклон",
	"Сидя|Нога на ногу|Вперёд|Привет сидя|С опорой сзади|По-турецки|Обнять колени|Ноги вбок|Одно колено|На пятках",
	"На спине|Колени согнуты|Колено к груди|Потянуться|На локте|Сон|Растяжка бедра|На животе|Стопы вверх|Кобра",
	"С пятки|Перенос веса|Бодрый шаг|Навстречу|Отход|Оглядка|Привет на ходу|Прогулка|Поворот|Поправить волосы",
	"Трусцой|Старт|Спринт|Набегание|Ускорение от меня|Оглядка на бегу|Смена направления|Высокое колено|Скрестный шаг|Торможение",
	"Отталкивание|Вверх|Звезда|Группировка|Победный прыжок|Вбок|С поворотом|Колено вверх|В длину|Приземление",
	"Четверть приседа|До параллели|Глубокий присед|Сумо|Казачий присед|Пистолет|Разножка|Руки вверх|Узкая стойка|Перед прыжком"]
var index:=-1
var age:=0.
var origin:=Transform3D.IDENTITY
var bench:MeshInstance3D

func select(actor,id:int):
	if index<0:
		origin=actor.transform
		bench=MeshInstance3D.new()
		var box:=BoxMesh.new()
		box.size=Vector3(.78,.44,.4)
		bench.mesh=box
		bench.position=Vector3(0,.22,-.015)
		actor.add_child(bench)
	index=posmod(id,70)
	bench.visible=index in range(10,14)
	age=0.
	actor.motion.life.touch.reset()
	actor.motion.life.asleep=index==25

func close(actor):
	actor.transform=origin
	actor.motion.life.asleep=false
	bench.queue_free()
	index=-1

func tick(actor,dt:float)->String:
	age+=dt
	var k:=index%10
	var yaw:=0.
	if index>=60:
		yaw=[.58,-1.38,.37,0.,0.,1.33,-1.13,.35,-.67,1.37][k]
	elif index>=50:
		yaw=[1.25,0.,0.,-.65,0.,.14,0.,-1.2,1.23,.52][k]
		if k==6: yaw+=PI*smoothstep(.46,.98,fposmod(age,2.2))+PI*smoothstep(1.43,2.19,fposmod(age,2.2))
	elif index>=30:
		yaw=[1.15,.8,1.2,0.,PI,2.37,.45,.9,.7*sin(age*1.7),.3][k]
		if index==46: yaw=.72*sin(age*2.)
	elif index>=20: yaw=1.2
	elif index>=10: yaw=.46
	actor.transform=Transform3D(Basis(Vector3.UP,yaw),Vector3(0,0,-1.15))
	actor.apply_pose(0,0.,0,dt)
	return "%02d / 70   %s\nКурки  Листать    A  Группа    Y  Назад"%[index+1,TITLES[index/10].split("|")[k]]

func pose(r,_life):
	var k:=index%10
	if index>=60:
		squat(r,k)
		return
	if index>=50:
		jump(r,k)
		return
	var hips:Vector3=r.rest_point("Hips")
	var q:=Quaternion.IDENTITY
	var torso:=Vector3(.012*sin(age*1.6),0,0)
	var run:=index>=40
	var gait:=index>=30
	var speed:float=([8.,10.,11.,9.,10.,8.,8.,8.,7.,6.] if run else [4.,4.6,6.,5.,5.,4.,4.,3.6,4.,4.])[k]
	var a:=age*speed
	var lean:=0.
	if gait:
		lean=[.13,.5,.29,.23,.22,.14,.24,.1,.16,-.13][k] if run else .034
		hips+=Vector3(-.047*sin(a),-.062-.032*cos(2*a),0)
		if index in [41,49]: hips.y-=.115
		torso+=Vector3(lean,.13*sin(a),.2*sin(age*2.) if index==46 else 0.)
	elif index>=20:
		q=Quaternion(Vector3.RIGHT,-PI/2 if k<4 else PI/2)*Quaternion(Vector3.UP,PI/2 if k in [4,5,6] else 0.)
		hips=Vector3(0,.158 if k in [4,5,6] else .125,.14 if k<4 else -.14)
		if k==9: torso.x=-.87
		if k==4: torso.z=-.47
	elif index>=10:
		hips=Vector3(0,.535 if k<4 else (.27 if k==9 else .126),0)
		torso.x+=[0.,-.08,.37,0.,-.39,.05,.24,.11,.08,0.][k]
	elif k==7:
		hips+=Vector3(0,-.145,-.094)
		torso.x+=.39
	elif k==8: hips.x=-.087
	elif k==9: torso.z=-.43
	var chest:=q*Quaternion.from_euler(torso)
	var head:=chest*Quaternion(Vector3.UP,-.84 if gait and k==5 else 0.)
	if index in [27,28]: head*=Quaternion(Vector3.UP,1.22)
	r.setup_body(hips,q,q.slerp(chest,.6),chest,head)
	for side in ["L","R"]:
		var s:=1. if side=="L" else -1.
		var foot:Vector3=r.rest_point(side+"Foot")
		var wrist:=Vector3(.25*s,.94,.058)
		var pole:=Vector3(.55*s,-1,-.38)
		var knee:=Vector3(.13*s,0,1)
		var rot:=Quaternion.IDENTITY
		var angle:=-.14
		if gait:
			var swing:=s*sin(a)
			var lift:=maxf(0.,s*cos(a))
			var stride:=.31 if run else .205
			if index==49: stride*=.64
			foot.z+=stride*swing
			foot.y+=lift*(.32 if run else .082)
			if index==47:
				foot.y+=.16*maxf(swing,0.)
				foot.z+=.09*maxf(swing,0.)
			if index==48: foot.x-=s*.17*lift
			if index==46: foot.x+=s*.125
			rot=Quaternion(Vector3.RIGHT,.58*lift-.19*swing)
			wrist=Vector3(.25*s,1.18-.17*swing if run else .96+.05*swing*swing,.22-.32*swing if run else .07-.23*swing)
			angle=-1.32 if run else -.41+.34*swing
			if index==39 and s>0: wrist=Vector3(.119,1.59,.07)
		elif index>=20:
			foot=Vector3(.12*s,-.82,0)
			wrist=Vector3(.235*s,.016,.04)
			if k==1 or k==2 and s>0 or k==5:
				foot=Vector3(.105*s,-.42,.02)
			if k==2 and s>0: foot=Vector3(.11,-.14,.42)
			if k==2: wrist=Vector3(.08+.085*s,.29,.35)
			if k==3: wrist=Vector3(.24*s,1.,.05)
			if k in [4,5,7,8,9]: wrist=Vector3(.165*s,.53,.18)
			if k==4 and s<0: wrist=Vector3(-.22,.22,.08)
			if k==6 and s>0:
				foot=Vector3(.13,-.14,-.26)
				wrist=foot
			if k==8: foot=Vector3(.13*s,-.42,-.41)
			if k==9: wrist=Vector3(.255*s,.175,.04)
			if k in [4,5,6] and s<0:
				wrist=Vector3(-.084,.57,.28)
				pole=Vector3(.04,-.2,1.)
			if k>=7:
				foot.z-=.065
				wrist.z=minf(wrist.z,.065)
				pole=Vector3(s,-.5,-.12)
			foot=hips+q*foot
			wrist=hips+q*wrist
			knee=q*knee
			pole=q*pole
			rot=q
		elif index>=10:
			foot=Vector3(.13*s,.098,.43 if k<4 else .82)
			knee=Vector3(.2*s,1,1)
			wrist=hips+Vector3(.15*s,.116,.24)
			angle=-1.35
			match k:
				1:
					if s>0:
						foot=Vector3(-.28,.233,.6)
						knee.x=-.14
				2: wrist=hips+Vector3(.057*s,.12,.52)
				4: wrist=Vector3(.29*s,.082,-.41)
				5:
					foot=Vector3(-.16*s,.098,.32+.05*s)
					knee=Vector3(s,.05,.1)
				6,8:
					if k==6 or s>0:
						foot.z=.39
						wrist=Vector3(.128*s,.42,.33)
				7:
					foot=Vector3(.42,.095,.16*s)
					knee=Vector3(0,.06,1)
				9:
					foot.z=-.08
					foot.y=.17
					knee=Vector3(.1*s,-.22,1)
					rot=Quaternion(Vector3.RIGHT,1.42)
		else:
			match k:
				1: wrist=Vector3(.175*s,1.035,.052)
				2: wrist=Vector3(-.145*s,1.25+.048*s,.158)
				3: wrist=Vector3(.042*s,.99,-.18)
				5:
					if s>0: wrist=Vector3(.78,1.39,.12)
				6: wrist=Vector3(.56*s,1.91,.06)
				7:
					foot.x+=.18*s
					wrist=Vector3(.302*s,.77,.267)
				8:
					if s>0:
						foot=Vector3(.075,.68,-.315)
						rot=Quaternion(Vector3.RIGHT,1.38)
						wrist=foot
				9:
					if s<0: wrist=Vector3(.37,1.84,.07)
					else: wrist=Vector3(.37,.935,0)
		if index in [4,13,36] and s>0:
			wrist=hips+Vector3(.42+.087*sin(6*age),.665,.16)
			angle=-2.96
		r.ankle_ik(side,foot,rot,knee,false)
		r.wrist_ik(side,wrist,pole,q*Quaternion(Vector3.RIGHT,angle))

func jump(r,k:int):
	var time:=fposmod(age,2.2)
	var u:=clampf((time-.48)/.48,0.,1.)
	var height:=4.905*.48*.48*u*(1.-u)
	var peak:=sin(PI*u)
	var push:=clampf((time-.32)/.16,0.,1.)
	var catch:=clampf((time-.96)/.16,0.,1.)
	var dip:=.188*(smoothstep(0.,.32,time)*(1.-push*push))
	dip+=.188*(2.*catch-catch*catch)*(1.-smoothstep(1.12,1.69,time))
	var shift:=smoothstep(0.,1.,u)-smoothstep(1.43,2.2,time)-.5
	var travel:=Vector3(-.66 if k==5 else 0.,0.,.72 if k==8 else 0.)*shift
	var hips:Vector3=r.rest_point("Hips")+travel+Vector3(0,height-dip,-.62*dip)
	var lean:=dip*2.3+(.51 if k in [3,8] else .07)*peak
	var body:=Quaternion(Vector3.RIGHT,lean)
	r.setup_body(hips,Quaternion.IDENTITY,body,body,Quaternion(Vector3.RIGHT,.23*lean))
	for side in ["L","R"]:
		var s:=1. if side=="L" else -1.
		var ankle:Vector3=r.rest_point(side+"Foot")+travel+Vector3.UP*height
		var foot:=Vector3(0,.045,-.055)
		var arm:=Vector3(.25*s,.92,.21)
		match k:
			0,9: arm=Vector3(.23*s,.02,1)
			2:
				foot=Vector3(.41*s,.154,0)
				arm=Vector3(.76*s,.72,.08)
			3:
				foot=Vector3(0,.53,.27)
				arm=Vector3(.12*s,-.62,.79)
			4:
				foot=Vector3(-.12,.31,-.36)
				if s>0: arm=Vector3(.51,-.5,.54)
			5:
				arm=Vector3(s,.05,.12)
				foot=Vector3(-.53,.29,.04) if s<0 else Vector3(.06,.44,-.16)
			6: arm=Vector3(s,0,.04)
			7:
				if s<0: foot=Vector3(0,.43,.32)
				else: arm=Vector3(.42,-.36,-.81)
			8:
				foot=Vector3(0,.48,.59)
				arm=Vector3(.15*s,-.36,-.84)
		var reach:=smoothstep(.29,.66,time)*(1.-smoothstep(.79,1.17,time))
		if k==9: reach=smoothstep(.79,1.1,time)*(1.-smoothstep(1.2,1.7,time))
		var rest:=Vector3(.23*s,-.92,-1.9*dip)
		var dir:=rest.slerp(arm,reach)
		r.ankle_ik(side,ankle+foot*peak,Quaternion(Vector3.RIGHT,.5*peak),Vector3(.11*s,0,1),false)
		r.arm_directions(side,dir,dir+Vector3(-.08*s,.12,.16))

func squat(r,k:int):
	var t:=fposmod(age,4.6)
	var u:=smoothstep(0.,1.8,t)*(1.-smoothstep(2.55,4.32,t))
	var width:float=[.139,.15,.166,.362,.44,.09,.125,.23,.071,.171][k]
	var depth:float=[.148,.359,.529,.373,.454,.486,.381,.37,.312,.268][k]
	var pitch:float=[.23,.44,.61,.19,.32,.77,.13,.32,.53,.72][k]
	var back:float=[.075,.198,.143,.092,.122,.153,.0,.18,.187,.196][k]
	var hips:Vector3=r.rest_point("Hips")+Vector3(0,-depth*u,-back*u)
	if k==4: hips.x=.329*u
	if k==5: hips.x=.084*smoothstep(0.,.33,u)
	if k in [3,4,6,7]:
		hips.y-=[.059,.103,0.,.083,.018][k-3]*(1.-u)
	var chest:=Quaternion(Vector3.RIGHT,pitch*u)
	r.setup_body(hips,Quaternion.IDENTITY,Quaternion.IDENTITY.slerp(chest,.74),chest,Quaternion(Vector3.RIGHT,.16*u))
	for side in ["L","R"]:
		var s:=1. if side=="L" else -1.
		var foot:Vector3=r.rest_point(side+"Foot")
		foot.x=s*width
		var out:=.64 if k in [3,4] else .16
		var rot:=Quaternion(Vector3.UP,s*out)
		if k==5 and s<0:
			foot.z+=.61*u
			foot.y+=.26*u
			rot=Quaternion(Vector3.RIGHT,-.82*u)
		if k==6:
			foot.z+=s*.34
			if s<0:
				rot=Quaternion(Vector3.RIGHT,1.03)
				var toe:Vector3=r.rest_point(side+"Toe")-r.rest_point(side+"Foot")
				foot+=toe-rot*toe
		r.ankle_ik(side,foot,rot,Vector3(s*out,0,1),false)
		var wrist:=hips+Vector3(.19*s,.42,.58)
		match k:
			0: wrist=hips+Vector3(.173*s,.112,.079)
			2: wrist=hips+Vector3(.119*s,.196,.42)
			3,6: wrist=hips+Vector3(.044*s,.345,.255)
			7: wrist=hips+Vector3(.474*s,.94,.17)
			8: wrist=hips+Vector3(-.134*s,.398,.23)
			9: wrist=hips+Vector3(.264*s,.183,-.297*u)
		r.wrist_ik(side,wrist,Vector3(s,-1,-.25),Quaternion(Vector3.RIGHT,-2.78 if k==7 else -1.46))
