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
	print("PERFORMANCE_OK")
	quit()
