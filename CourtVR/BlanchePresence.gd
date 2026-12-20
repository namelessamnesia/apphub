extends RefCounted
# Head orientation is a proxy, no eye tracking or microphone needed.
var distance:=1.
var stare:=0.
var turned:=0.
var floor_time:=0.
var cooldown:=0.
var startle:=0.
var retreat:=0.
var last:=[Vector3.INF,Vector3.INF]
var close:=false
var attention:=Vector3.INF
var held:=0.
var last_bump:=0.
var visible:=true

func tick(dt:float,head:Vector3,viewer:Vector3,forward:Vector3,palms:Array,friendly:bool,standing:bool,down:bool)->String:
	distance=head.distance_to(viewer)
	var alignment:=forward.dot(viewer.direction_to(head))
	visible=alignment>.34
	stare=stare+dt if alignment>.969 and distance<1.55 and not friendly else 0.
	turned=turned+dt if alignment<-.32 else 0.
	floor_time=floor_time+dt if down else 0.
	cooldown=maxf(0.,cooldown-dt)
	held-=dt
	if held<=0.: attention=Vector3.INF
	var fast:=false
	for i in range(2):
		var p:Vector3=palms[i]
		if p.is_finite() and last[i].is_finite():
			var speed:float=last[i].distance_to(p)/maxf(.003,dt)
			if speed>.19 and p.distance_to(head)<.68:
				attention=p
				held=.46
			if speed>1.24 and speed<6. and p.distance_to(head)<.27: fast=true
		last[i]=p
	startle=maxf(0.,startle-3.*dt)
	var entering:=not close and distance<.30 and not friendly
	if entering:
		close=true
		startle=1.
	if friendly or distance>.51: close=false
	retreat=move_toward(retreat,.16 if standing and close else 0.,dt*.53)
	if fast and not friendly: startle=1.
	if cooldown>0. or friendly: return ""
	var event:=""
	if entering: event="space"
	elif fast: event="wave"
	elif stare>8.7: event="stare"
	elif turned>9.: event="away"
	elif floor_time>5.2: event="floorlook"
	if event!="":
		cooldown=randf_range(22.,38.)
		stare=0.
		turned=0.
		floor_time=0.
	return event
