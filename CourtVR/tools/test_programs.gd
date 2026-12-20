extends SceneTree
const History=preload("res://WeekHistory.gd")
func _initialize():
	call_deferred("run")
func run():
	var c=preload("res://Court.gd").new()
	var file="user://run_%d.cfg"%Time.get_ticks_usec()
	c.history=History.new(file)
	c.menu_tab=7
	c.menu_open=true
	c.live_coach=2
	c.menu_index=2
	root.add_child(c.breath_player)
	root.add_child(c.motion_audio)
	c.label=Label3D.new()
	c.add_child(c.label)
	c.trainer()
	c.coach_view(.016)
	c.select_menu()
	var total=0
	for d in range(15):
		c.menu_tab=5 if d<7 else 8 if d<14 else 6
		c.menu_index=d%7
		c.menu_open=true
		assert(preload("res://TrainingMenu.gd").plan_title(c.menu_items()[c.menu_index])==c.WorkoutSession.DAYS[d][0])
		c.select_menu()
		assert(c.session.day==d)
		for j in range(c.session.plan.size()):
			assert(c.session.paused)
			c.session.toggle()
			c.session.tick(4.1)
			c.workout_process(.016)
			assert(c.label.text.contains("ДОХ"))
			c.session.toggle()
			c.workout_process(.016)
			assert(c.breath_player.last_half==-1)
			c.session.toggle()
			var prev=c.session.exercise
			c.session.tick(10000.)
			c.history.log_exercise(c.session,prev,"Йога" if d==14 else "Ангелина")
			total+=1
			c.history=History.new(file)
			assert(c.history.results().size()==total)
		assert(c.history.total("plans")==d+1)
		assert(c.history.checkpoint(d)==0)
	c.menu_tab=9
	c.menu_index=0
	assert(c.history.last_day()==6 and c.menu_items().size()==total)
	c.move_tab(1)
	assert(c.menu_tab==12)
	c.move_tab(1)
	assert(c.menu_tab==7)
	c.move_tab(1)
	assert(c.menu_tab==11)
	c.menu_index=0
	c.select_menu()
	assert(not History.new(file).voice_on() and c.history.sound_on())
	c.select_menu()
	assert(History.new(file).voice_on())
	c.move_tab(1)
	assert(c.menu_tab==10)
	c.move_tab(1)
	assert(c.menu_tab==5)
	c.move_menu(-1)
	assert(c.menu_index==5)
	c.move_tab(1)
	assert(c.menu_tab==8)
	c.move_tab(-1)
	assert(c.menu_index==5)
	c.menu_tab=9
	c.menu_index=0
	c.select_menu()
	assert(not History.new(file).sound_on())
	c.session.choose(0)
	c.session.toggle()
	c.session.tick(10000.)
	assert(abs(c.session.last_work_seconds-108.)<.01)
	c.session.toggle()
	assert(c.session.total_finished==0)
	c.breath_player.silence()
	await create_timer(.45).timeout
	c.breath_player.free()
	c.motion_audio.free()
	c.free()
	DirAccess.remove_absolute(ProjectSettings.globalize_path(file))
	print("ALL_OK ",total)
	quit()
