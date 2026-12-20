extends RefCounted
const PUSH="Верхняя точка|Опускание|Нижняя точка|На коленях · верх|На коленях · низ|Широкая постановка|Алмаз|Одна нога|Спайдермен|Уголок"
const PLANK="На предплечьях|На коленях|Боковая на предплечье|Звезда|Обратная планка|Касание плеча|Супермен|Колено к груди|Смена опоры|Длинный рычаг"
const BASE=[7,7,7,6,6,7,42,7,7,45,8,6,20,22,9,7,7,7,7,7]
static func frame(r,k:int,t:float):
	var wave:=.5-.5*cos(TAU*t/4.)
	var side:=int(t/4.)%2
	var s:=1. if side==0 else -1.
	var key:="L" if side==0 else "R"
	var leg:="R" if side==0 else "L"
	var phase:=t/4.
	match k:
		0,3,11,15,16,17: phase=0.
		1: phase=.25
		2,4: phase=.5
		13: phase=.5
		19: phase=.16
	if k in [12,13]: side=0
	r.animate_extra(BASE[k],fposmod(phase,1.),side)
	if k in [5,19]:
		for sign_side in [-1.,1.]:
			var hand:="L" if sign_side>0 else "R"
			var at:=Vector3(sign_side*(.295 if k==5 else .17),.038,.205 if k==5 else .37)
			r.targets.erase(hand+"Hand")
			r.wrist_ik(hand,at,Vector3(sign_side*.76,0,-1),Quaternion(Vector3.RIGHT,-PI/2.))
	if k in [7,8,16,17]:
		var end:=Vector3(-.123*s,.230,-.99)
		var pole:=Vector3(0,-1.,.2)
		if k==8 or k==17:
			end+=Vector3(-.16*s,.115,.41)*wave
			pole=Vector3(-s*(1.65 if k==8 else .24),-.47,.85)
		else: end+=Vector3(0,.32,.115)*wave
		r.toe_targets.erase(leg+"Toe")
		r.ankle_ik(leg,end,Quaternion(Vector3.RIGHT,1.16),pole,false)
	if k in [15,16]:
		var start:Vector3=r.point(key+"Hand")
		var reach:Vector3=r.point(leg+"UpperArm")+Vector3(0,-.05,.01) if k==15 else r.point(key+"UpperArm")+Vector3(0,.01,.52)
		var at:=start.lerp(reach,wave)+Vector3(.07*s,.09,0.)*sin(PI*wave)
		r.targets.erase(key+"Hand")
		r.wrist_ik(key,at,Vector3(.64*s,-.1,-1.),Quaternion(Vector3.RIGHT,-PI/2.+.8*wave))
	if k==14:
		r.targets.clear()
		r.toe_targets.clear()
		var q:=Quaternion(Vector3.RIGHT,-1.32)
		r.setup_body(Vector3(0,.35,0),q,q,q,Quaternion(Vector3.RIGHT,-1.12))
		for a in [-1.,1.]:
			var limb:="L" if a>0 else "R"
			r.ankle_ik(limb,Vector3(a*.12,.117,.763),Quaternion(Vector3.RIGHT,-1.28),Vector3(0,1,0),false)
			r.wrist_ik(limb,Vector3(a*.19,.076,-.454),Vector3(a*.42,.05,-1.),Quaternion(Vector3.RIGHT,-PI/2.))
	if k==18:
		# Shift from hands to forearms one arm at a time.
		r.animate_extra(7,.16*wave,0)
		for a in [-1.,1.]:
			var limb:="L" if a>0 else "R"
			var w:=smoothstep(0.,.7,wave) if a>0 else smoothstep(.3,1.,wave)
			r.targets.erase(limb+"Hand")
			r.wrist_ik(limb,Vector3(a*.214,.038,.205+.255*w),Vector3(a*.22,-w,-1.),Quaternion(Vector3.RIGHT,-PI/2.))
