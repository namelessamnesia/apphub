extends RefCounted

# Target angles are in head-local radians. Both eyes share a fixation.
var focus:=Vector2.ZERO
var fixation:=Vector2.ZERO
var next_fixation:=.38
var start:=Vector2.ZERO
var end:=Vector2.ZERO
var elapsed:=1.
var duration:=.06
var head_delay:=0.
var convergence:=0.
var glance_in:=3.5
var away:=0.
var glance:=Vector2.ZERO
var page:=0.
var blink_due:=false
var rng:=RandomNumberGenerator.new()

func _init():
	rng.randomize()

func read_line(dt:float)->Vector2:
	page=fposmod(page+dt,2.8)
	var word:=floorf(page/.28)
	return Vector2(-.094+.021*word,-.29-.012*floorf(word/4.))

func sample(aim:Vector2,depth:float,dt:float,contact:bool,working:bool,speaking:bool,asleep:bool)->Vector2:
	blink_due=false
	head_delay=maxf(0.,head_delay-dt)
	convergence=lerpf(convergence,clampf(.031/maxf(.25,depth)-.009,0.,.044),1.-exp(-dt*9.))
	if asleep:
		focus=focus.lerp(Vector2.ZERO,1.-exp(-dt*8.))
		elapsed=duration
		fixation=Vector2.ZERO
		return focus
	if contact:
		next_fixation-=dt
		glance_in-=dt
		away=maxf(0.,away-dt)
		if next_fixation<=0.:
			# Alternate the listener's eyes and occasionally look at the mouth.
			var mouth:=not speaking and not working and rng.randf()<.17
			var side:float=-1. if fixation.x>0. else 1.
			fixation=Vector2(0.,-.061) if mouth else Vector2(side*.029,rng.randf_range(-.004,.004))
			next_fixation=rng.randf_range(.32,.86) if mouth else rng.randf_range(.48,1.43)
		if glance_in<=0. and not working:
			glance_in=rng.randf_range(3.7,8.9)
			away=rng.randf_range(.24,.61)
			glance=Vector2(.118 if rng.randf()<.5 else -.118,rng.randf_range(-.065,.048))
		aim+=fixation/maxf(.76,depth)
		if away>0. and not working: aim+=glance*(.49 if speaking else 1.)
	else:
		away=0.
		fixation=Vector2.ZERO
		next_fixation=.28
	# Small continuous displacements use pursuit. For a jump in target,
	# finish the short ballistic motion before making a corrective movement.
	if elapsed>=duration:
		var distance:=focus.distance_to(aim)
		if distance>.022:
			start=focus
			end=aim
			duration=clampf(.034+.153*distance,.038,.101)
			elapsed=0.
			if distance>.078: head_delay=.072
			blink_due=distance>.23 and rng.randf()<.39
		else:
			focus=focus.lerp(aim,1.-exp(-dt*29.))
	if elapsed<duration:
		elapsed+=dt
		focus=start.lerp(end,smoothstep(0.,duration,elapsed))
	return focus
