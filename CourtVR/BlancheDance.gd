extends RefCounted

# Joint targets follow the ten Blanche dance references in archive order.
const FIRST=110
const LEAP=115
const TITLES="Диско|Балетный поворот|Чарльстон|Хип-хоп|Фламенко|Гран-жете|Сальса|Шаг на пятку|Джазовый мах|Поп-шаг"

# Two short phrases. Each move ends on a full cycle, including the landing.
const SETS=[[0,7,2,3,9],[4,6,1,8,5]]
static func length(k:int)->float:
	match k:
		1: return 2.6
		5: return 2.2
	return 3.2

static func yaw(k:int,t:float)->float:
	if k==1: return TAU*smoothstep(.18,2.18,fposmod(t,2.6))
	return [.04,0.,-.35,.05,-.27,.03,.24,.04,.04,-.12][k]

static func pose(r,k:int,t:float):
	var beat:=sin(TAU*t/1.6)
	var accent:=.5-.5*cos(TAU*t/1.6)
	var hips:Vector3=r.rest_point("Hips")
	var tilt:=Vector3(0,.09*beat,.045*beat)
	var shift:=Vector3(0,-.045-.032*accent,0)
	var time:=fposmod(t,2.2)
	var air:=clampf((time-.48)/.48,0.,1.)
	var split:=sin(PI*air)
	if air==1.: split=0.
	match k:
		0: shift.x=.052*beat
		1: shift=Vector3(0,-.016,-r.rest_point("RFoot").z)
		2:
			shift.x=.12
			tilt.x=.22
		3:
			shift=Vector3(.09*beat,-.276-.08*accent,-.105)
			tilt=Vector3(.29,-.4+.23*beat,.13)
		4: tilt.y=.45+.17*beat
		5:
			var push:=clampf((time-.32)/.16,0.,1.)
			var land:=clampf((time-.96)/.16,0.,1.)
			var dip:=.18*(smoothstep(0.,.32,time)*(1.-push*push)+(2.*land-land*land)*(1.-smoothstep(1.12,1.69,time)))
			shift=Vector3(0,4.905*.48*.48*air*(1.-air)-dip,-.5*dip)
			tilt=Vector3(.13*split+2.*dip,0,0)
		6: shift.x=.04*beat
		7: shift.x=-.115
		8:
			shift.x=-.12
			tilt.z=.19+.15*accent
		9: shift.x=.12
	var chest:=Quaternion.from_euler(tilt)
	r.setup_body(hips+shift,Quaternion.IDENTITY,Quaternion.IDENTITY.slerp(chest,.55),chest,Quaternion.from_euler(tilt*.33))
	for side in ["L","R"]:
		var s:=1. if side=="L" else -1.
		var foot:Vector3=r.rest_point(side+"Foot")
		var arm:=Vector3(s,0,.12)
		var fore:=arm
		var pitch:=0.
		var pole:=Vector3(.2*s,0,1)
		var planted:=true
		match k:
			0:
				foot.x+=.12*s
				arm=Vector3(.72,-.76,-.2) if s>0 else Vector3(-.55,1,.1)
				fore=Vector3(-.76,-.42,.62) if s>0 else Vector3(-.4,1,.18)
			1:
				arm=Vector3(.58*s,1,.19)
				foot.x-=r.rest_point("RFoot").x
				foot.z-=r.rest_point("RFoot").z
				fore=Vector3(-.84*s,.68,.12)
				if s>0:
					foot+=Vector3(-.17,.43,.1)
					pole=Vector3(1,0,.35)
					pitch=.89
					planted=false
			2:
				arm=Vector3(.61*s,-.73,-.49*s)
				fore=Vector3(.15*s,.78,.58)
				if s<0:
					foot+=Vector3(-.22,.14+.24*accent,.27+.24*accent)
					pitch=-.32
					planted=false
			3:
				foot.x+=.235*s
				pole.x=.94*s
				arm=Vector3(s,-.25,.46)
				fore=Vector3(-1,.24,.56) if s>0 else Vector3(.18,1,.38)
			4:
				foot+=Vector3(-.085*s,0,.11*s)
				arm=Vector3(.46,1,.14) if s>0 else Vector3(-.53,-.13,.85)
				fore=Vector3(-.82,.61,.24) if s>0 else Vector3(.89,.13,.64)
			5:
				foot+=Vector3(.746*s*sin(1.07*split),.776*(1.-cos(1.07*split)),.05*s*split)+Vector3.UP*maxf(shift.y,0.)
				pitch=.77*split
				planted=split<.001
				arm=Vector3(s,-.85+.96*split,.13)
				fore=arm
			6:
				foot+=Vector3(-.186*s,0,.171*s)
				arm=Vector3(1,.04,.19) if s>0 else Vector3(-.6,-.26,.74)
				fore=arm if s>0 else Vector3(.92,.28,.43)
			7:
				arm=Vector3(.76*s,-.7,.23)
				fore=Vector3(.9*s,-.48,.46)
				if s>0:
					foot+=Vector3(.19,.06+.035*accent,.32)
					pitch=-.47
					planted=false
			8:
				arm=Vector3(.68*s,1,.13)
				fore=arm
				if s>0:
					foot+=Vector3(.43+.31*accent,.32+.81*accent,.15)
					pole=Vector3(.25,.5,1)
					pitch=.52
					planted=false
			9:
				arm=Vector3(s,.13,.17)
				fore=Vector3(-.64*s,1,.47)
				if s<0:
					foot+=Vector3(-.19,.45+.09*accent,-.32)
					pitch=.68
					planted=false
		r.ankle_ik(side,foot,Quaternion(Vector3.RIGHT,pitch),pole,planted)
		r.arm_directions(side,arm,fore)
