extends SceneTree
const Routine=preload("res://BlancheRoutine.gd")
const Travel=preload("res://BlancheTravel.gd")

class Home extends "res://BlancheHome.gd":
	var reading_from:=-1
	func say(_c,event:String):
		last_event=event
	func start_reading(_c):
		reading_from=memory.page
	func move_to(_c,index:int,automatic:bool=false):
		assert(automatic)
		mode=index
		wait=3.

func _initialize():
	var r=Routine.new()
	assert(r.choose(4,false,.5,0)=="")
	assert(r.choose(0,true,.5,0)=="rest")
	assert(r.choose(0,false,-.5,0)=="rest")
	assert(r.choose(0,false,.5,2)=="book")
	assert(r.choose(0,false,.5,0,8)=="breakfast")
	assert(r.choose(0,false,.5,0,19)=="tea")
	r.last="tea"
	assert(r.choose(2,false,.5,0,19)=="clean")
	for house in 2:
		for place in 4:
			for key in Routine.PLACES:
				r.preview(key)
				assert(r.hint()!="")
				var dest:int=r.commit(place)
				if place!=dest:
					var walk=Travel.new(place,dest,house)
					assert(walk.duration>0.)
				assert(r.after_walk==(key if key in ["book","drink","tea","breakfast","clean"] else ""))
				r.cancel()
	var route=Travel.new(0,1,0)
	route.direct=false
	route.last_step=0
	route.frame=Transform3D.IDENTITY
	route.steps.assign([route.frame,route.frame.translated(Vector3(.3,0,0))])
	assert(route.speed_for(Vector3(.36,1.6,0))==0.)
	assert(route.speed_for(Vector3(-.36,1.6,0))==1.)
	assert(route.speed_for(Vector3(.36,4.,0))==1.)
	var h=Home.new()
	h.memory.enabled=false
	h.mode=0
	var c={"voice":{"talking":false}}
	var life={"touch":{"active":false},"reach_out":0.,"duration":0.,"asleep":false,"study":{"index":-1}}
	h.actor={"motion":{"life":life}}
	h.memory.page=2
	h.proposal="resume_book"
	h.input(c,3)
	assert(h.memory.page==2 and h.reading_from<0 and h.mode==0)
	for i in 32: assert(h.routine.choose(1,false,.5,2)!="book")
	h.proposal="resume_book"
	h.input(c,0)
	assert(h.mode==1 and h.routine.after_walk=="book")
	for i in 90: h.update_routine(c,life,.05)
	assert(h.reading_from==-1)
	h.wait=0.
	for i in 26: h.update_routine(c,life,.05)
	assert(h.reading_from==2 and h.routine.after_walk=="")
	h.routine.delay=0.
	h.update_routine(c,life,.05)
	assert(h.routine.action!="")
	h.input(c,3)
	assert(h.routine.action=="" and h.mode==1)
	h.routine.preview("drink")
	life.touch.active=true
	h.update_routine(c,life,.05)
	assert(h.routine.action=="")
	life.touch.active=false
	h.routine.preview("drink")
	h.senses.visible=false
	h.update_routine(c,life,.05)
	assert(h.routine.action=="")
	h.senses.visible=true
	h.routine.preview("drink")
	for i in 99: h.update_routine(c,life,.05)
	assert(h.mode==1)
	for i in 2: h.update_routine(c,life,.05)
	assert(h.mode==2 and h.routine.after_walk=="drink")
	h.wait=0.
	for i in 26: h.update_routine(c,life,.05)
	assert(h.props.stage=="sip" and h.props.brand==h.memory.drink)
	for n in [h.phone.display,h.phone.panel,h.phone.device,h.phone,h.caption,h.room,h.props,h.shade,h.room_breath,h.music,h]: n.free()
	print("ROUTINE_OK")
	quit()
