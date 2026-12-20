extends RefCounted

const MAT="На ладонях|Дотянуться рукой|На предплечьях|Ладонь у виска|Собрать хвост|На пятках в профиль|Щека на руке|Боковое вытяжение|Прогиб лёжа|Отдых на локте"
const REST="На пятках вполоборота|Согнутое колено|Упор с поворотом корпуса|Обхват коленей|Выпад с опорой|Лёжа вполоборота|С опорой сзади|Волосы набок|На животе|Ладони под щекой"
const NEAR="Сидя рядом|На пятках боком|Вполоборота|На боку|С опорой на ладони"
const YAW=[-1.26,1.04,-1.14,-.48,.93,1.42,-.35,.24,-1.38,-.25,1.76,1.04,-1.72,1.05,-1.63,.32,1.21,.67,-1.64,-1.12]
const PARENT=[107,107,89,19,19,19,-3,-4,29,24,19,18,107,16,-3,24,16,17,27,27]

# Each entry specifies pelvis height, trunk inclination, twist and side bend.
const BODY=[
	Vector4(.418,1.76,.25,0),Vector4(.418,1.89,-.15,.06),Vector4(.371,2.08,-.18,0),
	Vector4(.253,.12,-.22,.89),Vector4(.265,.03,0,-.07),Vector4(.26,.04,-.39,0),
	Vector4(.432,.32,.22,.17),Vector4(.436,.07,0,1.27),Vector4(.162,.59,.12,0),
	Vector4(.214,0,0,0),Vector4(.263,.1,-.52,.02),Vector4(.13,-.71,-.21,0),
	Vector4(.418,1.76,.43,0),Vector4(.105,.17,-.24,0),Vector4(.432,.32,.51,0),
	Vector4(.214,0,0,0),Vector4(.13,-.68,-.09,0),Vector4(.253,.04,-.53,-.07),
	Vector4(.161,1.26,.38,0),Vector4(.161,1.46,.12,0)]
const LOOK=[-.0,-.2,-.25,-.14,0.,-.86,.14,.14,.12,0.,-.91,-.76,.76,-.93,.83,0.,-.84,-.83,.84,.67]

# Resolve the bend from the leg lengths and two contact heights. The knee
# is also the pole, so the IK solver chooses the forward fold on both sides.
static func kneel(r,side:String,x:float):
	var start:Vector3=r.point(side+"Thigh")
	var thigh:float=r.rest_point(side+"Thigh").distance_to(r.rest_point(side+"Shin"))
	var shin:float=r.rest_point(side+"Shin").distance_to(r.rest_point(side+"Foot"))
	var joint:=Vector3(x,.04,start.z)
	joint.z+=sqrt(maxf(0.,thigh*thigh-start.distance_squared_to(joint)))
	var foot:=Vector3(x,.114,joint.z)
	foot.z-=sqrt(maxf(0.,shin*shin-joint.distance_squared_to(foot)))
	r.ankle_ik(side,foot,Quaternion(Vector3.RIGHT,2.22),joint-start,false)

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
		var foot:=Vector3(.135*s,.113,-.082)
		var knee:=Vector3(.08*s,-.32,1)
		var shoe:=Quaternion(Vector3.RIGHT,2.22)
		var wrist:=Vector3(.142*s,hip.y-.039,.233)
		var pole:=Vector3(s,-1,-.4)
		var palm:=-1.32
		var hair:=false
		match k:
			0,1,2,12:
				wrist=Vector3(.18*s,.049,.437)
				if k==1 and s<0: wrist=Vector3(-.185,.059,.635+.034*sin(t*1.7))
				if k==2:
					wrist=Vector3(.041*s,.073,.613)
					pole=Vector3(s*.26,-1,-.49)
			3:
				foot.x+=.038
				wrist=Vector3(-.45,.067,.01) if s<0 else head+Vector3(.115,.032,.014)
				if s>0: hair=true
			4:
				wrist=head+Vector3(.083*s,.032+.023*s,-.114)
				pole=Vector3(s,-.18,.18)
				hair=true
			6,14:
				if s<0:
					foot=Vector3(-.18,.125,.465)
					shoe=Quaternion.IDENTITY
					knee=Vector3(-.1,1,1)
				wrist=Vector3(-.18+.081*s,.477,.412)
				if k==6 and s<0:
					wrist=head+Vector3(-.105,.032,.037)
					pole=Vector3(-.12,-1,.63)
					hair=true
			7:
				if s>0:
					foot=Vector3(.77,.118,.02)
					shoe=Quaternion(Vector3.BACK,1.16)
					knee=Vector3(1,0,1)
					wrist=head+Vector3(-.16,.125,.023)
					pole=Vector3(1,1,0)
					hair=true
				else:
					foot.z=-.384
					wrist=Vector3(-.49,.06,.02)
			8,18,19:
				foot=Vector3(.109*s,.113,-.807)
				knee=Vector3(.03*s,-1,0)
				wrist=Vector3(.228*s,.064,.29)
				if k!=8:
					wrist=Vector3(.123*s,.062,.699) if k==18 else head+Vector3(.055*s,-.115,.09)
					pole=Vector3(s,-1,-.08)
			9,15:
				var sign_side:=1. if k==9 else -1.
				foot=Vector3(-sign_side*.8,.158-.086*s*sign_side,.15 if s>0 else .055)
				knee=Vector3(0,0,1)
				shoe=pelvis
				if s*sign_side>0:
					wrist=Vector3(sign_side*.535,.09,.304)
					pole=Vector3(.24*sign_side,-1,.08)
				else: wrist=Vector3(-sign_side*.09,.33,.12)
			11,13,16:
				foot=Vector3(.136*s,.125,.425)
				shoe=Quaternion.IDENTITY
				knee=Vector3(.22*s,1,1)
				if k==13:
					wrist=Vector3(.107*s,.433+.023*s,.315)
					pole=Vector3(s,-.7,.2)
				elif k==11 and s<0:
					wrist=Vector3(-.136,.524,.33)
				else:
					if s>0:
						foot=Vector3(.163,.105,.798)
						shoe=Quaternion(Vector3.RIGHT,-1.14)
					wrist=Vector3(.226*s,.082,-.232)
			17:
				if s>0:
					wrist=head+Vector3(.118,.018,-.05)
					pole=Vector3(s,-.64,.2)
					hair=true
		if k in [0,1,2,3,4,5,10,12,17] or (k in [6,14] and s>0): kneel(r,side,foot.x)
		else: r.ankle_ik(side,foot,shoe,knee,false)
		var rotation:=Quaternion(Vector3.RIGHT,palm)
		if hair: rotation=Quaternion(Vector3.DOWN,Vector3(-.6*s,.75,.12).normalized())
		r.wrist_ik(side,wrist,pole,rotation)

# Spread axial rotation along the forearm without moving either endpoint.
static func align_hands(r):
	for side in ["L","R"]:
		var arm:String=side+"Forearm"
		var hand:String=side+"Hand"
		var fore:Quaternion=r.skeleton.get_bone_global_pose(r.bones[arm]).basis.get_rotation_quaternion()
		var palm:Quaternion=r.skeleton.get_bone_global_pose(r.bones[hand]).basis.get_rotation_quaternion()
		var weight:=smoothstep(1.05,1.36,fore.angle_to(palm))
		if weight<=0.: continue
		var axis:Vector3=(r.point(hand)-r.point(arm)).normalized()
		var delta:=palm*fore.inverse()
		if delta.w<0: delta=-delta
		var roll:=2.*atan2(axis.dot(Vector3(delta.x,delta.y,delta.z)),delta.w)
		fore=Quaternion(axis,weight*clampf(roll,-1.15,1.15))*fore
		r.world_rotation(arm,fore)
		r.world_rotation(hand,fore.slerp(palm,1.32/maxf(1.32,fore.angle_to(palm))))

# Anchor in the actor parent's coordinates once. Head turns must never drag the model.
var anchor:=Transform3D.IDENTITY
func capture(actor):
	var camera:Camera3D=actor.get_viewport().get_camera_3d()
	var view:=Transform3D(Basis.IDENTITY,Vector3(0,1.24,.76))
	if camera:
		view=camera.global_transform
		if actor.get_parent() is Node3D:
			view=actor.get_parent().global_transform.affine_inverse()*view
	var z:=view.basis.z
	anchor=Transform3D(Basis(Vector3.UP,atan2(z.x,z.z)),view.origin)

func frame(id:int)->Transform3D:
	var s:=1. if id<205 else -1.
	var yaw:float=[-.73,-1.18,-.93,0.,-.57][posmod(id,5)]*s
	var offset:=Vector3(.45*s,-anchor.origin.y,-.93)
	if id<0: yaw=-.42
	elif id%5==3: offset.x=.15*s
	return anchor*Transform3D(Basis(Vector3.UP,yaw),offset)

static func together(r,id:int,t:float):
	var k:=id%5
	var s:=1. if id<205 else -1.
	if k==3:
		pose(r,15 if s>0 else 9,t)
		return
	var hip:=Vector3(0,.254 if k==1 else (.105 if k==0 else .131),0)
	var lean:float=[.08,.05,-.51,0.,-.69][k]
	var chest:=Quaternion.from_euler(Vector3(lean+.009*sin(1.56*t),(.52 if k==2 else .21)*s,-.07*s))
	var head:=Quaternion.from_euler(Vector3(-.22,.51*s,.06*s))
	r.setup_body(hip,Quaternion.IDENTITY,Quaternion.IDENTITY.slerp(chest,.53),chest,chest*head)
	for side in ["L","R"]:
		var d:=1. if side=="L" else -1.
		var foot:=Vector3(.145*d,.125,.45+.05*d*s)
		var shoe:=Quaternion.IDENTITY
		var knee:=Vector3(.29*d,1,1)
		var wrist:=Vector3(.15*d,.406,.287)
		var pole:=Vector3(d,-1,-.28)
		if k==1:
			wrist=Vector3(.142*d,.217,.233)
		elif (k==2 and d*s<0) or k==4:
			wrist=Vector3(.212*d,.082,-.231)
			foot=Vector3(.17*d,.105,.798)
			shoe=Quaternion(Vector3.RIGHT,-1.14)
		if k==1: kneel(r,side,.135*d)
		else: r.ankle_ik(side,foot,shoe,knee,false)
		r.wrist_ik(side,wrist,pole,Quaternion(Vector3.RIGHT,-1.33))
