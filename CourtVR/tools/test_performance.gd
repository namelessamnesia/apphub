extends SceneTree

func _initialize():
	var perf=preload("res://QuestPerformance.gd").new()
	perf.balanced=true
	assert(not perf.adapt(55.,5))
	assert(not perf.adapt(72.,0))
	assert(not perf.adapt(69.,0))
	assert(perf.adapt(71.,3) and perf.boosted)
	for i in 11: assert(not perf.adapt(72.,0))
	assert(perf.adapt(72.,0) and not perf.boosted)
	perf.balanced=false
	for i in 5: assert(not perf.adapt(45.,12))
	perf.record_window(0,1.,72,0)
	perf.record_window(1,1.,60,3)
	assert("72.0" in perf.summary(0) and "60.0" in perf.summary(1))
	perf.balanced=true
	assert(perf.summary(0)=="")
	print("PERFORMANCE_OK")
	quit()
