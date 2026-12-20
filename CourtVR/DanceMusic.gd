extends AudioStreamPlayer
# A two-bar loop at 150 BPM. A normal phrase lasts exactly eight beats.
var move:=-1
var hits:=0
var last_beat:=-1
var direction:=0
var center:=0.
var score:=0

func begin():
	if stream: return
	var data:=PackedByteArray()
	var rate:=16000
	data.resize(51200*2)
	for i in 51200:
		var b:=i/6400
		var t:=float(i%6400)/rate
		var hz:float=[220.,329.63,440.,392.,293.66,329.63,261.63,246.94][b]
		var chord:float=[110.,98.,73.42,82.41][b/2]
		var tone:=sin(TAU*hz*t)+.24*sin(TAU*hz*2.*t)
		var signal_value:=.26*tone*exp(-8.*t)+.22*sin(TAU*chord*t)*exp(-5.*t)
		if b%2==0: signal_value+=.32*sin(TAU*(49.*t+1.6*(1.-exp(-45.*t))))*exp(-20.*t)
		else: signal_value+=.12*sin(2048.*t)*sin(7141.*t)*exp(-28.*t)
		data.encode_s16(i*2,int(signal_value*30000.*minf(1.,minf(t,.4-t)*300.)))
	var wav:=AudioStreamWAV.new()
	wav.mix_rate=rate
	wav.format=AudioStreamWAV.FORMAT_16_BITS
	wav.data=data
	wav.loop_mode=AudioStreamWAV.LOOP_FORWARD
	wav.loop_end=51200
	stream=wav
	volume_db=-14.

func follow(study,x:float,enabled:bool)->String:
	if not enabled or study.routine<0 or not study.settled():
		if playing: stop()
		move=-1
		return ""
	if move!=study.index:
		begin()
		move=study.index
		if study.part==0: score=0
		center=x
		last_beat=-1
		direction=0
		play(fposmod(study.age,3.2))
	var audio_time:=get_playback_position()+AudioServer.get_time_since_last_mix()-AudioServer.get_output_latency()
	var clock:float=study.age
	if playing and audio_time>=0.:
		# Unwrap the two-bar loop near the current animation time.
		var drift:=wrapf(audio_time-study.age,-1.6,1.6)
		if absf(drift)<.15: clock=maxf(0.,study.age+drift)
	var beat:=floori(clock/.8)
	var side:=1 if beat%2==0 else -1
	if (x-center)*side>.055 and direction!=side and last_beat<beat:
		score+=1
		last_beat=beat
		direction=side
	return "\nВ ритме · "+("вправо" if side>0 else "влево")+"  ·  "+str(score)
