extends SceneTree
func _initialize():
 call_deferred("run")
func run():
 var scene=load("res://Review.tscn").instantiate()
 root.add_child(scene)
 for key in [KEY_LEFT,KEY_RIGHT,KEY_SPACE,KEY_S,KEY_SPACE,KEY_R,KEY_HOME]:
  var ev=InputEventKey.new()
  ev.pressed=true
  ev.keycode=key
  scene._unhandled_input(ev)
  print(scene.get_node("Info").text," ",scene.player.is_playing())
 assert(scene.index==0 and scene.player.speed_scale==0.25 and scene.player.is_playing())
 scene.player.speed_scale=1.0
 for i in 10:
  scene.player.advance(4)
  print(scene.player.current_animation)
  assert(scene.index==(i+1)%10)
 quit()
