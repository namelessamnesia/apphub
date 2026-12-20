extends RefCounted

const MAT="На ладонях|Дотянуться рукой|На предплечьях|Ладонь у виска|Собрать хвост|На пятках в профиль|Щека на руке|Боковое вытяжение|Прогиб лёжа|Отдых на локте"
const REST="На пятках вполоборота|Согнутое колено|Упор с поворотом корпуса|Через спинку стула|Выпад с опорой|Лёжа вполоборота|На краю скамьи|Волосы набок|На животе|Ладони под щекой"
const NEAR="Плечом к плечу|На коленях боком|Спиной к тебе|Головой на коленях|У плеча"
const YAW=[-1.26,.24,.45,.26,.06,1.42,-.35,.24,-1.38,-1.26,1.76,1.65,-1.72,1.86,-1.63,1.93,1.58,1.94,-1.64,-1.12]
const PARENT=[107,107,89,19,19,19,-3,-4,29,24,19,18,107,10,-3,24,10,17,27,27]

# Each entry specifies pelvis height, trunk inclination, twist and side bend.
const BODY=[
	Vector4(.45,1.86,.25,0),Vector4(.445,1.98,-.15,.06),Vector4(.36,2.08,-.18,0),
	Vector4(.253,.12,-.22,.89),Vector4(.265,.03,0,-.07),Vector4(.26,.04,-.39,0),
	Vector4(.496,.32,.22,.17),Vector4(.445,.07,0,1.37),Vector4(.147,.59,.12,0),
	Vector4(.161,0,0,0),Vector4(.263,.1,-.52,.02),Vector4(.13,-.69,-.5,0),
	Vector4(.45,1.86,.43,0),Vector4(.536,.25,-.51,0),Vector4(.495,.32,.51,0),
	Vector4(.158,0,0,0),Vector4(.535,-.32,-.52,0),Vector4(.143,.04,-.53,-.07),
	Vector4(.135,1.26,.38,0),Vector4(.145,1.46,.12,0)]
const LOOK=[-.0,-.2,-.25,-.14,0.,-.86,.14,.14,.12,0.,-.91,-.76,.76,-.93,.83,0.,-.84,-.83,.84,.67]

static func pose(r,k:int,t:float):
	var breath:=.009*sin(t*1.53)
	var b:Vector4=BODY[k]
	var hip:=Vector3(0,b.x,0)
	var pelvis:=Quaternion.IDENTITY
	var chest:=Quaternion.from_euler(Vector3(b.y+breath,b.z,b.w))
	var gaze:=Vector3(-.08,LOOK[k],.025*sin(t*.85))
	if k in [0,1,2,8,12,18,19]:
		pelvis=Quaternion(Vector3.RIGHT,1.48 if k in [8,18,19] else .92)
		gaze.x=-.61 if k!=19 else -.25
		if k==0: gaze=Vector3(-.35,.88,.14)
		if k in [12,18]: gaze=Vector3(-.29,.92,-.12)
	elif k in [9,15]:
		pelvis=Quaternion(Vector3.FORWARD,1.57 if k==9 else -1.57)
		chest=Quaternion(Vector3.FORWARD,(1.02+breath) if k==9 else -1.14)*Quaternion(Vector3.UP,.42 if k==9 else -.51)
		gaze=Vector3(-.24,.43 if k==9 else -.65,.21 if k==9 else -.22)
	elif k in [3,5,10,11,13,14,16,17]:
		pelvis=Quaternion(Vector3.UP,b.z*.23)
	if k in [0,1,2,12]: pelvis=Quaternion(Vector3.RIGHT,1.51)
	if k==7: pelvis=Quaternion(Vector3.BACK,.49)
	var neck:=chest*Quaternion.from_euler(gaze)
	r.setup_body(hip,pelvis,pelvis.slerp(chest,.56),chest,neck)
	var head:Vector3=r.point("Head")
	for side in ["L","R"]:
		var s:=1. if side=="L" else -1.
		var foot:=Vector3(.124*s,.17,-.09)
		var knee:=Vector3(.08*s,-.32,1)
		var shoe:=Quaternion(Vector3.RIGHT,1.42)
		var wrist:=Vector3(.142*s,hip.y+.048,.295)
		var pole:=Vector3(s,-1,-.4)
		var palm:=-1.32
		match k:
			0,1,2,12:
				foot.z=-.38 if k!=2 else -.235
				knee=Vector3(.12*s,-1,.58)
				wrist=Vector3(.18*s,.061,.437)
				if k==1 and s<0: wrist=Vector3(-.185,.059,.635+.034*sin(t*1.7))
				if k==2:
					wrist=Vector3(.041*s,.073,.613)
					pole=Vector3(s*.26,-1,-.49)
			3:
				foot.x+=.13
				wrist=Vector3(-.45,.067,.01) if s<0 else head+Vector3(.102,.045,0)
				if s>0: palm=-2.72
			4:
				wrist=head+Vector3(.075*s,.151,-.058)
				pole=Vector3(s,1,.1)
				palm=-2.88
			6,14:
				if s<0:
					foot=Vector3(-.18,.106,.465)
					shoe=Quaternion.IDENTITY
					knee=Vector3(-.1,1,1)
				else:
					foot.z=-.39
					knee=Vector3(.13,-1,.2)
				wrist=Vector3(-.18+.081*s,.573,.434)
				if k==6 and s<0:
					wrist=head+Vector3(-.105,.032,.037)
					pole=Vector3(-.12,-1,.63)
					palm=-2.95
			7:
				if s>0:
					foot=Vector3(.85,.114,.02)
					shoe=Quaternion(Vector3.BACK,-1.16)
					knee=Vector3(1,0,1)
					wrist=head+Vector3(-.22,.135,.023)
					pole=Vector3(1,1,0)
					palm=-2.8
				else:
					foot.z=-.384
					wrist=Vector3(-.49,.06,.02)
			8,18,19:
				foot=Vector3(.109*s,.17,-.834)
				knee=Vector3(.03*s,-1,0)
				wrist=Vector3(.228*s,.065,.29)
				if k!=8:
					wrist=Vector3(.086*s,.067,.8) if k==18 else head+Vector3(.055*s,-.115,.09)
					pole=Vector3(s,-1,-.08)
			9,15:
				var sign_side:=1. if k==9 else -1.
				foot=Vector3(-sign_side*.8,.179-.086*s*sign_side,.15 if s>0 else .055)
				knee=Vector3(0,0,1)
				shoe=pelvis
				if s*sign_side>0:
					wrist=Vector3(sign_side*.535,.069,.304)
					pole=Vector3(.24*sign_side,-1,.08)
				else: wrist=Vector3(-sign_side*.09,.33,.12)
			11,13,16:
				foot=Vector3(.136*s,.107,.43)
				shoe=Quaternion.IDENTITY
				knee=Vector3(.22*s,1,1)
				if k==11:
					if s>0: foot.z=.823
					wrist=Vector3(.249,.07,-.31) if s>0 else Vector3(-.136,.524,.33)
				if k==13:
					foot.x=.34*s
					wrist=Vector3(-.092*s,.936+.033*s,.264)
					pole=Vector3(s,-.2,1)
				if k==16: wrist=Vector3(.259*s,.495,-.221)
			17:
				foot=Vector3(.412,.116,.142*s)
				knee=Vector3(0,0,1)
				shoe=Quaternion(Vector3.FORWARD,1.28)
				wrist=head+Vector3(.061*s,.146,-.041)
				pole=Vector3(s,1,.12)
				palm=-2.74
		r.ankle_ik(side,foot,shoe,knee,false)
		r.wrist_ik(side,wrist,pole,Quaternion(Vector3.RIGHT,palm))

# Anchor in the actor parent's coordinates once. Head turns must never drag the model.
var anchor:=Transform3D.IDENTITY
var height:=.44
func capture(actor):
	var camera:Camera3D=actor.get_viewport().get_camera_3d()
	var view:=Transform3D(Basis.IDENTITY,Vector3(0,1.24,.76))
	if camera:
		view=camera.global_transform
		if actor.get_parent() is Node3D:
			view=actor.get_parent().global_transform.affine_inverse()*view
	var z:=view.basis.z
	anchor=Transform3D(Basis(Vector3.UP,atan2(z.x,z.z)),view.origin)
	height=clampf(view.origin.y-.76,.32,.94)
	anchor.origin.y=height-.44

func frame(id:int)->Transform3D:
	var k:=posmod(id,5)
	var s:=1. if id<205 else -1.
	var offset:=Vector3(.405*s,0,-.105)
	var yaw:=PI-.23*s
	if id<0:
		offset=Vector3(.44,-anchor.origin.y,-.63)
		yaw=PI-.42
	elif k==1:
		offset=Vector3(.095*s,0,-.34)
		yaw=1.63*s
	elif k==2:
		offset=Vector3(.105*s,0,-.37)
		yaw=PI-.12*s
	elif k==3:
		offset=Vector3(.63*s,0,-.32)
		yaw=PI
	elif k==4:
		offset=Vector3(.347*s,0,-.175)
		yaw=PI+.94*s
	return anchor*Transform3D(Basis(Vector3.UP,yaw),offset)

static func together(r,id:int,t:float):
	var k:=id%5
	var s:=1. if id<205 else -1.
	var wave:=.009*sin(1.56*t)
	var hip:=Vector3(0,.54 if k in [0,4] else .636,0)
	var chest:=Quaternion.from_euler(Vector3(-.05+wave,-.22*s,-.237*s))
	var head:=Quaternion.from_euler(Vector3(.13,-.35*s,-.14*s))
	var base:=Quaternion.IDENTITY
	match k:
		1:
			chest=Quaternion.from_euler(Vector3(.08+wave,-.48*s,.1*s))
			head=Quaternion.from_euler(Vector3(.04,-.82*s,.09*s))
		2:
			chest=Quaternion.from_euler(Vector3(-.18+wave,.25*s,.08*s))
			head=Quaternion.from_euler(Vector3(-.08,.53*s,.15*s))
		3:
			hip.y=.59
			base=Quaternion(Vector3.FORWARD,1.57*s)
			chest=Quaternion(Vector3.FORWARD,(1.44+wave)*s)*Quaternion(Vector3.UP,.21*s)
			head=Quaternion.from_euler(Vector3(-.25,.22*s,-.08*s))
		4:
			chest=Quaternion.from_euler(Vector3(.20+wave,.38*s,-.208*s))
			head=Quaternion.from_euler(Vector3(.18,.5*s,-.18*s))
	r.setup_body(hip,base,base.slerp(chest,.53),chest,chest*head)
	for side in ["L","R"]:
		var d:=1. if side=="L" else -1.
		var foot:=Vector3(.125*d,.106,.455)
		var knee:=Vector3(.15*d,1,1)
		var wrist:=hip+Vector3(.122*d,.078,.28)
		var pole:=Vector3(d,-1,-.28)
		if k==1 and d*s<0.: wrist=hip+Vector3(-.31*s,.374,-.15)
		if k==2: wrist=hip+Vector3(-.135*d,.17+.05*d,.165)
		if k==3:
			foot=hip+Vector3(-s*.745,-.081*d*s,.34)
			knee=Vector3(0,0,1)
			wrist=hip+Vector3(.447*s,.015+.055*d*s,.175)
			pole=Vector3(0,0,1)
		if k==4: wrist=hip+Vector3(.196*s,.276+.04*d,.232)
		r.ankle_ik(side,foot,base,knee,false)
		r.wrist_ik(side,wrist,pole,Quaternion(Vector3.RIGHT,-1.33))
