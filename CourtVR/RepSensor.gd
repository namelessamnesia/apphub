extends RefCounted
# Local head displacement only. This cannot assess form or depth of a squat.
var baseline:=0.
var previous:=0.
var stable:=0.
var holding:=0.
var armed:=false
var elapsed:=0.
var cadence:=0.
var status:=""

func clear():
	baseline=0.
	stable=0.
	holding=0.
	armed=false
	elapsed=0.
	cadence=0.
	status=""

func sample(y:float,dt:float,squat:bool)->bool:
	if not is_finite(y) or y<.5 or y>2.5 or dt>.12 or dt<=0.:
		clear()
		status="Нет трекинга"
		return false
	if baseline==0. or absf(previous-y)>.13:
		clear()
		baseline=y
		previous=y
	previous=y
	if stable<.6:
		status="Встань ровно"
		if absf(y-baseline)>.017: stable=0.
		baseline=lerpf(baseline,y,.18)
		stable+=dt
		return false
	elapsed+=dt
	var travel:=(baseline-y) if squat else (y-baseline)
	var threshold:=.18 if squat else .038
	if not armed:
		if absf(travel)<.012: baseline=lerpf(baseline,y,minf(dt,.05))
		holding=holding+dt if travel>threshold else 0.
		if holding>=.1:
			armed=true
			holding=0.
		status="Счёт по шлему"
		return false
	status="Вернись в стойку"
	holding=holding+dt if absf(travel)<threshold*.38 else 0.
	if holding<.1: return false
	armed=false
	holding=0.
	var interval:=elapsed
	elapsed=0.
	if interval<.65 or interval>15.: return false
	cadence=interval if cadence==0. else lerpf(cadence,interval,.4)
	return true
