extends RefCounted
# Animation controls, not physiological measurements. Each channel follows
# the same named regions as the skin shader: thigh, calf, upper arm.
var left:=Vector3.ZERO
var right:=Vector3.ZERO
var wind:=0.
var warmth:=0.
var cycle:=0.
var period:=4.4

static func fatigue(load:Vector3,prior:Vector3,dt:float)->Vector3:
	var result:=prior
	for i in 3:
		var force:=smoothstep(.13,.94,load[i])
		var seconds:=lerpf(14.,29.,force) if force>prior[i] else 18.
		result[i]=lerpf(prior[i],force,1.-exp(-dt/seconds))
	return result

func tick(dt:float,phase:float,l:Vector3,r:Vector3,intensity:float,calm:bool):
	var active:=phase>=0.
	var working:=active and not calm
	left=fatigue(l if working else Vector3.ZERO,left,dt)
	right=fatigue(r if working else Vector3.ZERO,right,dt)
	var peak:=maxf(left[left.max_axis_index()],right[right.max_axis_index()])
	var demand:=clampf(.14+intensity*.76+peak*.32,0.,1.) if working else 0.
	wind=lerpf(wind,demand,1.-exp(-dt/(6. if working else 10.)))
	warmth=lerpf(warmth,wind,1.-exp(-dt/(19. if working else 37.)))
	period=lerpf(4.4,2.54,wind)
	cycle=fposmod(phase if active else cycle+dt/period,1.)

func contract(load:Vector3,local:Vector3,clock:float)->Vector3:
	# Keep support joints still. Only the normal displacement masks change.
	var pulse:=.074+.048*sin(clock*39.)+.024*sin(clock*53.)
	return (load+load*local*pulse).clamp(Vector3.ZERO,Vector3.ONE)
