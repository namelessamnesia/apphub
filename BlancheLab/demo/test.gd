extends SceneTree
func _initialize():
 call_deferred("run")
func run():
 var model=load("res://BlancheMotion.scn").instantiate()
 root.add_child(model)
 var sk=model.find_children("*","Skeleton3D",true,false)[0]
 var ap=model.find_children("*","AnimationPlayer",true,false)[0]
 var info=JSON.parse_string(FileAccess.get_file_as_string("res://check.json"))
 print(sk.get_bone_count(),ap.get_animation_list())
 assert(sk.get_bone_count()==117 and ap.get_animation_list().size()==10)
 var file=FileAccess.open("res://check3",FileAccess.WRITE)
 for clip in info[1]:
  assert(ap.has_animation(clip))
  ap.play(clip)
  for i in 96:
   ap.seek(ap.current_animation_length*i/95.0,true)
   for key in info[0]:
    var id=sk.find_bone(key)
    assert(id>=0)
    var tr=sk.get_bone_global_pose(id)
    for v in [tr.basis.x,tr.basis.y,tr.basis.z,tr.origin]:
     file.store_float(v.x)
     file.store_float(v.y)
     file.store_float(v.z)
 file.close()
 quit()
