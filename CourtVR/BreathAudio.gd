extends AudioStreamPlayer

const INHALE = [preload("res://assets/inhale0.ogg"),preload("res://assets/inhale1.ogg"),preload("res://assets/inhale2.ogg")]
const EXHALE = [preload("res://assets/exhale0.ogg"),preload("res://assets/exhale1.ogg"),preload("res://assets/exhale2.ogg")]
var last_half := -1
var variant := 0

func silence():
	if playing: stop()
	last_half=-1

func follow(phase: float, period: float, coach: int, quiet:bool=false,wind:float=0.):
	volume_db=((-21. if phase<.5 else -18.)-(10.-7.*clampf(wind,0.,1.) if quiet else 0.))
	var half := int(phase>=.5)
	if half==last_half: return
	last_half=half
	if half==0: variant=(variant+1)%3
	stream=(INHALE if half==0 else EXHALE)[variant]
	pitch_scale=clampf(4./period,.82,1.35)*[1.,.96,1.04,.98][coach]
	var offset := fposmod(phase,.5)*period*pitch_scale
	if offset<stream.get_length(): play(offset)
