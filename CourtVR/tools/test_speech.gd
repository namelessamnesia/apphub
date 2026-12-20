extends SceneTree
const Voice=preload("res://BlancheVoice.gd")
func _initialize():
	call_deferred("test")
func test():
	var v=Voice.new()
	root.add_child(v)
	var life=preload("res://BlancheLife.gd").new()
	life.seen=true
	var count:=0
	for category in Voice.SIZES:
		for idx in range(Voice.SIZES[category]):
			var entry=Voice.CLIPS[category+str(idx)]
			var data:=Marshalls.base64_to_raw(entry[1])
			assert(absf(data.size()/150.-entry[0].get_length())<.035)
			var peak:=0.
			for k in range(data.size()/3):
				peak=maxf(peak,Voice.shape(data,k*.02).x)
			assert(peak>.32)
			count+=1
	v.speak("set",life,false)
	assert(not v.talking)
	v.speak("set",life,true)
	assert(life.speaking and v.talking)
	v.silence()
	assert(not life.speaking and life.speech==Vector3.ZERO and not v.playing)
	v.react("hug",life,false)
	assert(not v.talking)
	v.react("hug",life,true)
	assert(v.talking and (v.current=="idle1" or v.current.begins_with("hug")) and not v.kiss_after)
	v.silence()
	var session=preload("res://WorkoutSession.gd").new()
	session.choose(0)
	session.toggle()
	session.tick(40.01)
	assert(Voice.completion(0,0,session)=="set")
	assert(Voice.completion(1,0,session)=="")
	session.tick(999.)
	assert(Voice.completion(1,0,session)=="done")
	session.begin_day(0)
	session.next()
	assert(Voice.completion(0,0,session)=="")
	session.toggle()
	session.tick(999.)
	assert(Voice.completion(0,0,session)=="next")
	v.free()
	print("VOICE_OK ",count)
	quit()
