extends SceneTree
const Voice=preload("res://BlancheVoice.gd")
func _initialize():
	call_deferred("test")
func test():
	check_articulation()
	var v=Voice.new()
	root.add_child(v)
	var life=preload("res://BlancheLife.gd").new()
	life.seen=true
	var lines:=[]
	for i in 5:
		var phrase:String=v.line("knee_flirt",life,false)
		assert(phrase not in lines and life.flirt_time>0.)
		lines.append(phrase)
		assert(v.line("knee_flirt",life,false,true)==phrase)
		assert(v.dialogue.decks.knee_flirt.size()==4-i)
	assert(v.line("knee_flirt",life,false)!=lines.back())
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

func check_articulation():
	var pcm:=AudioStreamWAV.new()
	pcm.mix_rate=24000
	pcm.format=AudioStreamWAV.FORMAT_16_BITS
	var samples:=PackedByteArray()
	samples.resize(24000*2)
	for i in 24000:
		var frequency:=220. if i<8000 else 3900.
		var signal_value:=sin(TAU*frequency*i/24000.) if i<8000 or i>=16000 else 0.
		samples.encode_s16(i*2,roundi(signal_value*16700.))
	pcm.data=samples
	var curve:=Voice.envelope(pcm)
	assert(curve.size()==150)
	var low:=Voice.shape(curve,.16)
	var high:=Voice.shape(curve,.84)
	assert(low.x>high.x and low.y>high.y and high.z>low.z)
	assert(Voice.articulate(curve,.49,low,.05).length()<.15)
	assert(Voice.articulate(curve,.625,Vector3.ZERO,.05).x==0.)
	print("ARTICULATION_OK")
