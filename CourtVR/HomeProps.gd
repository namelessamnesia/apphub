extends Node3D

var item:Node3D
var stage:=""
var age:=0.
var carrier:=-1
var brand:=""
var drift:=Vector3.ZERO
var floor_y:=.08
var handoff:=Vector3.ZERO

func clear():
	if is_instance_valid(item): item.free()
	item=null
	stage=""
	age=0.
	carrier=-1
	drift=Vector3.ZERO

func soda(name_tag:String,give:bool):
	clear()
	brand=name_tag
	item=(preload("res://assets/home/Pepsi.glb") if brand=="Pepsi" else preload("res://assets/home/Coca-Cola.glb")).instantiate()
	add_child(item)
	stage="offer" if give else "sip"

func book(c):
	clear()
	item=Node3D.new()
	add_child(item)
	stage="book"
	for s in [-1.,1.]:
		var page:=Node3D.new()
		item.add_child(page)
		page.rotation.y=-s*.29
		c.block(page,"80452e",s*.073,0,0,.148,.203,.015)
		c.block(page,"fceaca",s*.072,.001,.012,.14,.193,.018)
		for row in range(10):
			c.block(page,"735843",s*.072,.065-row*.013,.022,.105 if row%4!=3 else .079,.0018,.001)

func animate(rig,dt:float,points:Array,closed:Array,viewer:Vector3)->String:
	if stage=="": return ""
	age+=dt
	var sk:Skeleton3D=rig.skeleton
	var t:=smoothstep(0.,.76,age)
	var head:Transform3D=sk.get_bone_global_pose(rig.bones.Head)
	var chin:=head*Vector3(0,.025,.105)
	var center:Vector3=rig.point("Chest")
	var grip:=center+Vector3(-.185,-.074,.25)
	var tilt:=0.
	if stage=="fall":
		drift.y-=9.81*dt
		item.global_position+=drift*dt
		item.rotate_z(dt*drift.x*3.)
		if item.global_position.y<=floor_y:
			item.global_position.y=floor_y
			item.rotation.z=PI*.5
			stage="down"
			return "drop"
		return ""
	if stage=="down":
		for i in range(2):
			if closed[i] and points[i].is_finite() and sk.to_global(points[i]).distance_to(item.global_position)<.14:
				stage="carried"
				carrier=i
				item.rotation=Vector3.ZERO
				drift=Vector3.ZERO
				return "pickup"
		return ""
	if stage=="carried":
		if not points[carrier].is_finite() or not closed[carrier]:
			stage="fall"
			if not points[carrier].is_finite(): drift=Vector3.ZERO
			floor_y=-.105 if rig.motion.life.home_pose in [1,2] else .04
			return "released"
		var next:=sk.to_global(points[carrier])
		drift=drift.lerp(((next-item.global_position)/maxf(.005,dt)).limit_length(3.2),.28)
		item.global_position=next
		return ""
	if stage=="book":
		var pos:=center+Vector3(0,-.014,.323)
		item.global_transform=sk.global_transform*Transform3D(Basis(Vector3.RIGHT,-.51)*Basis(Vector3.UP,PI),pos)
		for key in ["L","R"]:
			var s:=1. if key=="L" else -1.
			var at:=pos+Vector3(s*.139,-.054,-.046)
			rig.wrist_ik(key,rig.point(key+"Hand").lerp(at,t),Vector3(.58*s,-1,-.4),Quaternion(Vector3.RIGHT,-1.62))
		return ""
	if stage=="sip":
		var amount:=smoothstep(.73,1.81,age)*(1.-smoothstep(3.04,4.20,age))
		tilt=-amount*.96
		grip=grip.lerp(chin-Basis(Vector3.RIGHT,tilt)*Vector3(0,.067,-.018),amount)
		if age>4.4:
			clear()
			return "sip"
	elif stage=="offer":
		var shoulder:Vector3=rig.point("RUpperArm")
		var reach:Vector3=viewer+Vector3(-.12,-.31,-.135)-shoulder
		grip=grip.lerp(shoulder+reach.limit_length(.424),smoothstep(.5,1.48,age))
		if age>10.:
			clear()
			return "timeout"
	var start:Vector3=rig.point("RHand")
	var goal:=grip+Vector3(-.042,-.044,-.018)
	rig.wrist_ik("R",start.lerp(goal,t),Vector3(-.66,-1,-.36),Quaternion(Vector3.RIGHT,-1.71+tilt))
	handoff=rig.point("RHand")+Vector3(.042,.044,.018)
	item.global_transform=sk.global_transform*Transform3D(Basis(Vector3.RIGHT,tilt),handoff)
	if stage=="offer" and age>.74:
		for i in range(2):
			if points[i].distance_to(handoff)<.135 and closed[i]:
				carrier=i
				stage="carried"
				age=0.
				return "take"
	return ""

