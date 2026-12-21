extends SceneTree
func _initialize():
 var doc=GLTFDocument.new()
 var state=GLTFState.new()
 var err=doc.append_from_file("res://Blanche.glb",state)
 assert(err==OK)
 var model=doc.generate_scene(state,120.0,false,false)
 var ps=PackedScene.new()
 err=ps.pack(model)
 assert(err==OK)
 err=ResourceSaver.save(ps,"res://BlancheMotion.scn")
 assert(err==OK)
 model.free()
 quit()
