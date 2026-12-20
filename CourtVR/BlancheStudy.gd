extends RefCounted

# Keep the order of the reference sheets. All targets are in skeleton space.
const Dance=preload("res://BlancheDance.gd")
const Mat=preload("res://MatReferences.gd")
const Portraits=preload("res://BlanchePortraits.gd")
const Relax=preload("res://BlancheRelax.gd")
var nearby:=Relax.new()
var backrest:MeshInstance3D
var cushion:MeshInstance3D
const TITLES=[
	"Стоя|Руки на поясе|Руки скрещены|Руки за спиной|Привет|В сторону|Победа|Готовность|Бедро|Наклон",
	"Сидя|Нога на ногу|Вперёд|Привет сидя|С опорой сзади|По-турецки|Обнять колени|Ноги вбок|Одно колено|На пятках",
	"На спине|Колени согнуты|Колено к груди|Потянуться|На локте|Сон|Растяжка бедра|На животе|Стопы вверх|Кобра",
	"С пятки|Перенос веса|Бодрый шаг|Навстречу|Отход|Оглядка|Привет на ходу|Прогулка|Поворот|Поправить волосы",
	"Трусцой|Старт|Спринт|Набегание|Ускорение от меня|Оглядка на бегу|Смена направления|Высокое колено|Скрестный шаг|Торможение",
	"Отталкивание|Вверх|Звезда|Группировка|Победный прыжок|Вбок|С поворотом|Колено вверх|В длину|Приземление",
	"Четверть приседа|До параллели|Глубокий присед|Сумо|Казачий присед|Пистолет|Разножка|Руки вверх|Узкая стойка|Перед прыжком",
	"Приветственный наклон|Восстановление|Наклон от таза|Складка|Ладонь к колену|Наклон с захватом|Мельница|К прямой ноге|Ласточка|Прогиб",
	"Плечо|Трицепс|Передняя поверхность бедра|Икра|Низкий выпад|Бабочка|Скручивание сидя|Колено к груди|Сфинкс|Поза ребёнка",
	"Дерево|Воин I|Воин II|Орёл|Танцор|Собака мордой вниз|Боковая планка на ладони|Мост|Лодка|Поза сидя",
	"С колен|Отжимание|Узкий упор|Планка на предплечьях|Боковая планка|Опускание таза|Рука и нога|Кошка и корова|Мёртвый жук|Ягодичный мост",
	Dance.TITLES,Mat.PUSH,Mat.PLANK,Portraits.FLIRT,Portraits.GESTURES,Portraits.CASUAL,Portraits.REST,Relax.MAT,Relax.REST,Relax.NEAR+"|"+Relax.NEAR]
const MAT=[6,7,42,8,20,21,25,17,15,9]
var index:=-1
var age:=0.
var origin:=Transform3D.IDENTITY
var bench:MeshInstance3D

const Transfer=preload("res://BlancheTransfer.gd")
var transfer:=Transfer.new()
var requested:=-1
var leaving:=false
var landing:=false

var routine:=-1
var part:=0
var away:=0.

func start_dance(actor,choice:int):
	select(actor,Dance.FIRST+int(Dance.SETS[choice][0]))
	routine=choice
	part=0
	away=0.

func observe(actor,eye:Vector3,forward:Vector3,dt:float):
	if routine<0: return
	# Use world space so a pirouette cannot be mistaken for a distracted viewer.
	var chest:Vector3=actor.skeleton.to_global(actor.point("Chest"))
	var delta:=chest-eye
	var home:Vector3=actor.get_parent().to_global(origin.origin) if actor.get_parent() is Node3D else origin.origin
	var near:=Vector2(delta.x,delta.z).length()<.62 or Vector2(eye.x-home.x,eye.z-home.z).length()<.48
	if forward.dot(delta.normalized())<.35: away+=dt
	else: away=0.
	if near or away>=2.5: close(actor)

func advance_dance(actor):
	if routine<0 or not settled() or age<Dance.length(index-Dance.FIRST): return
	part+=1
	if part==Dance.SETS[routine].size():
		close(actor)
	else:
		index=Dance.FIRST+int(Dance.SETS[routine][part])
		requested=index

func select(actor,id:int):
	routine=-1
	if index<0:
		origin=actor.transform
		transfer=Transfer.new()
		bench=MeshInstance3D.new()
		var box:=BoxMesh.new()
		box.size=Vector3(.78,.44,.4)
		bench.mesh=box
		bench.visible=false
		actor.add_child(bench)
		backrest=MeshInstance3D.new()
		var back:=BoxMesh.new()
		back.size=Vector3(.45,.48,.046)
		backrest.mesh=back
		backrest.visible=false
		bench.add_child(backrest)
		cushion=MeshInstance3D.new()
		var pad:=BoxMesh.new()
		pad.size=Vector3(1.,1.,.64)
		var fabric:=StandardMaterial3D.new()
		fabric.albedo_color=Color("76675e")
		fabric.roughness=.94
		pad.material=fabric
		cushion.mesh=pad
		cushion.hide()
		actor.add_child(cushion)
		actor.motion.life.touch.reset()
	leaving=false
	if id>=200 and id<210:
		if index<200: nearby.capture(actor)
		index=id
	else: index=posmod(id,200)
	requested=index

func close(_actor):
	routine=-1
	leaving=true
	requested=Transfer.ROOM

func settled()->bool:
	return not transfer.moving() and transfer.current==requested

func yaw_for(id:int,seconds:float)->float:
	var k:=id%10
	var yaw:=0.
	if id>=200: return 0.
	if id>=180: return Relax.YAW[id-180]
	if id>=140: return Portraits.YAW[id-140]
	if id in range(110,120): return Dance.yaw(k,seconds)
	if id>=90:
		yaw=[.14,-1.18,.07,.11,1.25,1.24,.08,1.3,.96,.1][k] if id<100 else 1.18
	elif id>=70:
		yaw=[.32,0.,1.25,-1.2,.03,.12,0.,-.52,-1.4,1.13,.3,-.2,.68,1.13,1.24,.03,-.28,-1.32,1.27,1.22][id-70]
	elif id>=60:
		yaw=[.58,-1.38,.37,0.,0.,1.33,-1.13,.35,-.67,1.37][k]
	elif id>=50:
		yaw=[1.25,0.,0.,-.65,0.,.14,0.,-1.2,1.23,.52][k]
		if k==6: yaw+=PI*smoothstep(.46,.98,fposmod(seconds,2.2))+PI*smoothstep(1.43,2.19,fposmod(seconds,2.2))
	elif id>=30:
		yaw=[1.15,.8,1.2,0.,PI,2.37,.45,.9,.7*sin(seconds*1.7),.3][k]
		if id==46: yaw=.72*sin(seconds*2.)
	elif id>=20: yaw=1.2
	elif id>=10: yaw=.46
	return yaw

func placement(id:int)->Transform3D:
	if id>=200 or id==Transfer.APPROACH: return nearby.frame(id)
	return Transfer.frame(id,yaw_for(id,age),origin)

func tick(actor,dt:float)->String:
	var life=actor.motion.life
	advance_dance(actor)
	var current:=transfer.current
	if (current in range(50,60) or current==Dance.LEAP) and not transfer.moving():
		var local:=fposmod(age,2.2)
		landing=local>.31 and local<1.18
	else: landing=false
	if not settled() and not transfer.moving() and not landing:
		var dest:=Transfer.route(current,requested)
		age=0.
		transfer.prepare(actor,dest,placement(dest),dest!=requested)
	if transfer.moving():
		transfer.advance(actor,dt)
		life.asleep=false
	else:
		age+=dt
		actor.transform=placement(current)
		life.asleep=current==25
	if settled() and index in range(140,180) and life.flirt_time<=0. and not life.speaking:
		var expression:int=Portraits.FACE[index-140]
		if life.face_cues.current!=expression: life.face_cues.begin("portrait_"+str(expression),life)
		life.duration=maxf(life.duration,.16)
	bench.visible=transfer.seat>.001
	if bench.visible:
		var seat_id:=displayed()
		var fixed:Transform3D=actor.transform if Transfer.chair(seat_id) and Transfer.chair(current) else Transfer.frame(10,.46,origin)
		backrest.visible=seat_id==193
		backrest.position=Vector3(0,.46,.256)
		bench.transform=actor.transform.affine_inverse()*fixed
		bench.position.y=.22*transfer.seat
		bench.position.z-=.015
		bench.scale.y=transfer.seat
	var exercise:=exercise_id()
	if exercise>=0:
		var reverse:=.5 if exercise in [9,15,25] else 0.
		actor.motion.breath_phase=fposmod(age/breath_period()+reverse,1.)
	else: actor.motion.breath_phase=-1.
	actor.apply_pose(0,0.,0,dt)
	cushion.visible=current>=200 or transfer.next>=200
	if cushion.visible:
		var weight:=smoothstep(0.,1.,transfer.progress()) if transfer.moving() else 1.
		var size:=lerpf(float(current>=200),float(transfer.next>=200),weight)
		# Route side changes in front of the viewer instead of through their head.
		var local:Vector3=nearby.anchor.affine_inverse()*(actor.transform*actor.point("Head"))
		if absf(local.x)<.32:
			var gap:=sqrt(maxf(0.,.25*.25-local.x*local.x-pow(local.y-1.2,2)))
			if gap>0. and local.z> -gap: actor.position-=nearby.anchor.basis.z*(gap+local.z)
		var wide:=lerpf(float(current in [203,208]),float(transfer.next in [203,208]),weight)
		var side:=lerpf(1. if current<205 else -1.,1. if transfer.next<205 else -1.,weight)
		var seat:=nearby.anchor
		seat.origin+=seat.basis*Vector3(.48*wide*side,0,-.16)
		seat.origin.y=nearby.height*.5*size
		seat.basis=seat.basis.scaled_local(Vector3(1.32+.97*wide,maxf(.001,nearby.height*size),1.))
		cushion.transform=actor.transform.affine_inverse()*seat
	if transfer.moving() and transfer.progress()>=1.: transfer.arrive()
	if leaving and settled():
		bench.queue_free()
		cushion.queue_free()
		index=-1
		leaving=false
		return ""
	var title:String=TITLES[index/10].split("|")[index%10]
	if index>=140: title=["Флирт","Жесты и эмоции","Повседневные позы","Отдых","На ковре","С опорой","Рядом"][index/10-14]+" · "+title
	var prefix:="Переход  " if not settled() else ""
	if leaving: return "Возвращаюсь"
	if routine>=0:
		return "Танец  %d / %d   %s\nY  Закончить"%[part+1,Dance.SETS[routine].size(),title]
	if index>=200:
		return "%s%s · %s\nКурки  Поза    A  Сторона    Y  Назад"%[prefix,title,"справа" if index<205 else "слева"]
	return "%s%02d / 200   %s\nКурки  Листать    A  Группа    L3 / S  Рядом    R3 / D  Танец    Y  Назад"%[prefix,index+1,title]

func displayed()->int:
	return transfer.next if transfer.moving() else transfer.current

func exercise_id()->int:
	if index<0 or transfer.moving(): return -1
	if index>=140: return -1
	if index>=120: return Mat.BASE[index-120]
	if index in range(100,Dance.FIRST): return MAT[index-100]
	return int({95:40,96:20,97:9,98:23,99:89}.get(index,-1))

func breath_period()->float:
	if index<0 or transfer.moving(): return 4.4
	if index>=120: return 4.
	if index in range(100,Dance.FIRST): return 5. if exercise_id() in [17,25,15] else 4.
	return 6. if index>=90 else 4.4

func on_floor()->bool:
	return Transfer.low(transfer.current) or Transfer.low(transfer.next)

func pose(r,life):
	# Intermediate poses are stationary. Reuse their joint targets until
	# the last frame, when the normal pose solver takes over again.
	if transfer.moving() and not transfer.target.is_empty() and transfer.progress()<1.:
		transfer.blend(r)
		return
	var id:=displayed()
	if id==Transfer.ROOM:
		life.posture.pose(r,life,0.)
	elif id in [Transfer.TURN_MAT,Transfer.TURN_CHAIR,Transfer.APPROACH]:
		sample_pose(r,0)
	elif id<0:
		transfer.waypoint(r,id)
	else:
		sample_pose(r,id)
		# Keep the head at the same end of the mat through a back-to-front roll.
		if id in [167,169,171,173,177,179] or (id in range(120,140) and id not in [132,133,134]) or id in range(24,30) or id in [88,95,100,101,102,103,106,107]:
			var flip:=Quaternion(Vector3.UP,PI)
			var hips:Vector3=r.point("Hips")
			var basis:Basis=r.skeleton.get_bone_global_pose(r.bones.Hips).basis
			r.skeleton.set_bone_pose_position(r.bones.Hips,flip*hips)
			r.world_rotation("Hips",flip*basis.get_rotation_quaternion())
	if transfer.moving(): transfer.blend(r)

func sample_pose(r,id:int):
	var k:=id%10
	if id>=200:
		Relax.together(r,id,age)
		return
	if id>=180:
		Relax.pose(r,id-180,age)
		for side in ["L","R"]:
			Transfer.clear_floor(r,side+"Thigh",side+"Shin",.054)
			Transfer.clear_floor(r,side+"Shin",side+"Foot",.09)
			Transfer.clear_floor(r,side+"Foot",side+"Toe",.019)
			Transfer.clear_floor(r,side+"UpperArm",side+"Forearm",.033)
			Transfer.clear_floor(r,side+"Forearm",side+"Hand",.038)
		return
	if id>=140:
		Portraits.pose(r,self,id-140,age)
		return
	if id>=120:
		Mat.frame(r,id-120,age)
		return
	if id>=Dance.FIRST:
		Dance.pose(r,k,age)
		return
	if id>=100:
		var exercise:int=MAT[k]
		var period:=5. if exercise in [17,25,15] else 4.
		var pass_id:=floori(age/period)
		var phase:=fposmod(age/period,1.)
		r.animate_extra(exercise,phase,pass_id%2 if exercise in [25,15] else 0)
		return
	if id>=90:
		yoga(r,id)
		return
	if id>=70:
		match id:
			80: r.animate_extra(14,age/5.,0)
			82: standing_quad(r)
			89: r.animate_extra(84,age/5.,0)
			_: mobility(r,id)
		return
	if id>=60:
		squat(r,k)
		return
	if id>=50:
		jump(r,k)
		return
	var hips:Vector3=r.rest_point("Hips")
	var q:=Quaternion.IDENTITY
	var torso:=Vector3(.012*sin(age*1.6),0,0)
	var run:=id>=40
	var gait:=id>=30
	var speed:float=([8.,10.,11.,9.,10.,8.,8.,8.,7.,6.] if run else [4.,4.6,6.,5.,5.,4.,4.,3.6,4.,4.])[k]
	var a:=age*speed
	var lean:=0.
	if gait:
		lean=[.13,.5,.29,.23,.22,.14,.24,.1,.16,-.13][k] if run else .034
		hips+=Vector3(-.047*sin(a),-.062-.032*cos(2*a),0)
		if id in [41,49]: hips.y-=.115
		torso+=Vector3(lean,.13*sin(a),.2*sin(age*2.) if id==46 else 0.)
	elif id>=20:
		q=Quaternion(Vector3.RIGHT,-PI/2 if k<4 else PI/2)*Quaternion(Vector3.UP,PI/2 if k in [4,5,6] else 0.)
		hips=Vector3(0,.158 if k in [4,5,6] else .125,.14 if k<4 else -.14)
		if k==9: torso.x=-.87
		if k==4: torso.z=-.47
	elif id>=10:
		hips=Vector3(0,.535 if k<4 else (.27 if k==9 else .126),0)
		torso.x+=[0.,-.08,.37,0.,-.39,.05,.24,.11,.08,0.][k]
	elif k==7:
		hips+=Vector3(0,-.145,-.094)
		torso.x+=.39
	elif k==8: hips.x=-.087
	elif k==9: torso.z=-.43
	var chest:=q*Quaternion.from_euler(torso)
	var head:=chest*Quaternion(Vector3.UP,-.84 if gait and k==5 else 0.)
	if id in [27,28]: head*=Quaternion(Vector3.UP,1.22)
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
			if id==49: stride*=.64
			foot.z+=stride*swing
			foot.y+=lift*(.32 if run else .082)
			if id==47:
				foot.y+=.16*maxf(swing,0.)
				foot.z+=.09*maxf(swing,0.)
			if id==48: foot.x-=s*.17*lift
			if id==46: foot.x+=s*.125
			rot=Quaternion(Vector3.RIGHT,.58*lift-.19*swing)
			wrist=Vector3(.25*s,1.18-.17*swing if run else .96+.05*swing*swing,.22-.32*swing if run else .07-.23*swing)
			angle=-1.32 if run else -.41+.34*swing
			if id==39 and s>0: wrist=Vector3(.119,1.59,.07)
		elif id>=20:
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
		elif id>=10:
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
		if id in [4,13,36] and s>0:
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

func standing_quad(r):
	var hips:Vector3=r.rest_point("Hips")+Vector3(-.083,-.018,0.)
	var q:=Quaternion.IDENTITY
	r.setup_body(hips,q,q,q,q)
	r.ankle_ik("R",r.rest_point("RFoot"),q,Vector3(-.1,0,1))
	r.ankle_ik("L",Vector3(.064,.704,-.31),Quaternion(Vector3.RIGHT,1.68),Vector3(.14,0,1),false)
	r.wrist_ik("L",r.point("LFoot"),Vector3(.67,-1,-.5),Quaternion(Vector3.RIGHT,.61))
	r.arm_directions("R",Vector3(-.47,.04,1),Vector3(-.22,0,1))

func mobility(r,id:int):
	# Ease into a hold, keeping the planted contacts in skeleton space.
	var t:=fposmod(age,6.4)
	var u:=smoothstep(0.,1.69,t)*(1.-smoothstep(4.64,6.35,t))
	var breath:=.012*sin(age*TAU/4.4)
	var hips:Vector3=r.rest_point("Hips")
	var pitch:=breath
	var roll:=0.
	var twist:=0.
	var q:=Quaternion.IDENTITY
	var width:=.12
	match id:
		70: pitch+=.45*u
		71:
			width=.28
			pitch+=.93*u
			hips+=Vector3(0,-.04-.136*u,-.128*u)
		72,73:
			pitch+=(1.22 if id==72 else 2.37)*u
			hips+=Vector3(0,-.037*u,-.146*u)
		74,75:
			roll=(.48 if id==74 else -.55)*u
			if id==74:
				width=.224
				hips.y-=.015
		76:
			width=.403
			hips.y-=.085
			pitch+=.92*u
			roll=.61*u
			twist=-.74*u
		77:
			pitch+=1.16*u
			hips+=Vector3(.077,-.142,-.029)
		78:
			pitch+=1.52*u
			hips+=Vector3(.096,-.016,0.)
		79: pitch-=.49*u
		83:
			hips+=Vector3(0,-.162,.08*u)
			pitch+=.16*u
		84:
			hips=Vector3(0,.449,0.)
		85: hips=Vector3(0,.133,-.11)
		86:
			hips=Vector3(0,.137,-.24)
			twist=.86*u
		87:
			hips=Vector3(0,.132,0)
			q=Quaternion(Vector3.RIGHT,-PI/2)
		88:
			hips=Vector3(0,.136,-.143)
			q=Quaternion(Vector3.RIGHT,PI/2)
			pitch=-.57-.063*u
	var chest:=q*Quaternion.from_euler(Vector3(pitch,twist,roll))
	var neck:=chest
	if id in [70,71,72,77,88]: neck*=Quaternion(Vector3.RIGHT,-.45*pitch if id!=88 else -.48)
	if id==86: neck*=Quaternion(Vector3.UP,.42*u)
	r.setup_body(hips,q,q.slerp(chest,.68),chest,neck)
	for side in ["L","R"]:
		var s:=1. if side=="L" else -1.
		var foot:Vector3=r.rest_point(side+"Foot")
		foot.x=width*s
		var rot:=q
		var knee:=Vector3(.14*s,0,1)
		var shoulder:Vector3=r.point(side+"UpperArm")
		var wrist:=shoulder+Vector3(.057*s,-.55,.07)
		var pole:=Vector3(.58*s,-1,-.29)
		var angle:=-.21
		match id:
			70,72: wrist=hips+Vector3(.055*s,.055,-.146)
			71: wrist=wrist.lerp(Vector3(.27*s,.49,.206),u)
			73: wrist=shoulder+Vector3(.04*s,-.61,0)
			74:
				if s>0: wrist=hips+Vector3(.17,.127,.04)
			75:
				wrist=shoulder+chest*Vector3(-s*.21,.56,.06)
				angle=-2.86
			76:
				wrist=shoulder+Vector3(.03*s,.61*s,.02)
				angle=-PI if s>0 else 0.
			77:
				foot.z=.36 if s<0 else -.136
				if s<0:
					rot=Quaternion(Vector3.RIGHT,-.39)
					foot.y+=.04
				wrist=wrist.lerp(Vector3(-.124+.066*s,.243,.314),u)
			78:
				wrist=shoulder+chest*Vector3(.03*s,.57,.064)
				angle=-1.65
				if s<0:
					foot=hips+Vector3(-.095,-.785*cos(pitch),-.786*sin(pitch))
					rot=Quaternion(Vector3.RIGHT,pitch)
					knee=chest*Vector3(0,0,1)
			79: wrist=hips+Vector3(.136*s,.104,-.12)
			81:
				wrist=r.point("Head")+Vector3(.025*s,-.085 if s>0 else .055,-.105)
				pole=Vector3(s*.46,1,.014)
			83:
				foot.z=s*.377
				wrist=hips+Vector3(.166*s,.082,.036)
			84:
				foot.z=.424 if s>0 else -.61
				if s<0:
					knee=Vector3(0,-1,0)
					rot=Quaternion(Vector3.RIGHT,1.78)
					foot.y=.172
				wrist=shoulder+Vector3(.04*s,.61,.034)
				angle=-3.
			85:
				foot=Vector3(.075*s,.106,.312)
				knee=Vector3(s,.18,.075)
				wrist=foot+Vector3(.018*s,.07,.018)
				angle=-1.04
			86:
				foot=Vector3(-.163 if s>0 else -.12,.102,.189 if s>0 else .54)
				knee=Vector3(.1,1,1)
				wrist=Vector3(.306,.076,-.44) if s>0 else Vector3(-.058,.46,.042)
			87:
				foot=Vector3(.117*s,.103,-.786)
				knee=Vector3(.06*s,1,0)
				if s>0: foot=foot.lerp(Vector3(.103,.572,-.134),.75+.25*u)
				wrist=Vector3(.088+.063*s,.409,-.014)
				pole=Vector3(s,.35,0)
			88:
				foot=Vector3(.124*s,.164,-.936)
				knee=Vector3(0,-1,0)
				wrist=Vector3(.186*s,.07,.52)
				pole=Vector3(.18*s,-1,-.64)
				angle=-1.5
		r.ankle_ik(side,foot,rot,knee,false)
		r.wrist_ik(side,wrist,pole,Quaternion(Vector3.RIGHT,angle))

func yoga(r,id:int):
	var cycle:=fposmod(age/6.,1.)
	var inhale:=-cos(TAU*cycle)
	match id:
		95:
			r.animate_extra(40,cycle,0)
			return
		97:
			r.animate_extra(9,.43+.039*inhale,0)
			return
		99:
			r.seated_yoga(89,cycle)
			return
	var hips:Vector3=r.rest_point("Hips")
	var q:=Quaternion.IDENTITY
	var chest:=Quaternion(Vector3.RIGHT,.013*inhale)
	var head:=Quaternion.IDENTITY
	match id:
		90,93,94:
			hips+=Vector3(-.098+.004*sin(2.2*age),-.126 if id==93 else -.018,0)
			if id==94:
				chest=Quaternion(Vector3.RIGHT,.86+.024*inhale)
				head=Quaternion(Vector3.RIGHT,.32)
		91,92:
			hips+=Vector3(.154 if id==92 else 0.,-.317,.115 if id==91 else 0.)
			if id==92: head=Quaternion(Vector3.UP,1.13)
		96:
			q=Quaternion(Vector3.BACK,1.12)
			chest=q
			head=q
			hips=Vector3(0,.462,0)
		98:
			hips=Vector3(0,.151,-.05)
			q=Quaternion(Vector3.RIGHT,-.75)
			chest=Quaternion(Vector3.RIGHT,-.72+.012*inhale)
			head=Quaternion(Vector3.RIGHT,-.31)
	r.setup_body(hips,q,q.slerp(chest,.62),chest,head)
	for side in ["L","R"]:
		var s:=1. if side=="L" else -1.
		var foot:Vector3=r.rest_point(side+"Foot")
		var knee:=Vector3(.12*s,0,1)
		var rot:=Quaternion.IDENTITY
		var shoulder:Vector3=r.point(side+"UpperArm")
		var hand:=shoulder+Vector3(0,.58,0)
		var pole:=Vector3(s,-1,-.28)
		var angle:=-2.96
		match id:
			90:
				if s>0:
					foot=Vector3(-.046,.587,.027)
					knee=Vector3(1,.13,.32)
					rot=Quaternion.from_euler(Vector3(.68,-1.25,.34))
				hand=Vector3(.038*s,1.31,.212)
			91:
				foot.z=.535*s
				if s<0: rot=Quaternion(Vector3.UP,-.77)
				hand.x-=.08*s
			92:
				foot.x=.536*s
				if s>0:
					rot=Quaternion(Vector3.UP,PI*.5)
					knee=Vector3(1,0,.07)
				hand=shoulder+Vector3(.57*s,0,0)
				angle=-1.52
			93:
				if s>0:
					foot=Vector3(-.193,.286,-.078)
					knee=Vector3(-.27,.12,1)
				hand=Vector3(-s*.037,1.41,.29)
				pole=Vector3(-s*.11,-.96,.26)
			94:
				if s>0:
					foot=Vector3(.108,1.064,-.532)
					rot=Quaternion(Vector3.RIGHT,2.05)
					knee=Vector3(.12,-1,-.52)
					hand=foot
					angle=1.1
				else:
					hand=shoulder+Vector3(-.071,.09,.583)
					angle=-1.58
			96:
				foot=Vector3(.71,.097 if s<0 else .207,0)
				knee=Vector3(0,0,1)
				rot=q
				if s<0:
					hand=Vector3(-.432,.066,0)
					angle=-1.57
			98:
				foot=Vector3(.113*s,.604,.583)
				knee=Vector3(.09*s,1,.2)
				rot=Quaternion(Vector3.RIGHT,-.46)
				hand=shoulder+Vector3(.012*s,0,.571)
				angle=-1.55
		r.ankle_ik(side,foot,rot,knee,false)
		if id==94 and s>0: hand=r.point(side+"Foot")
		r.wrist_ik(side,hand,pole,Quaternion(Vector3.RIGHT,angle))
