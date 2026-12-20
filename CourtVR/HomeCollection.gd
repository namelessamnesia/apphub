extends RefCounted
const ITEMS=[
	["sport-clothes","Спортивный комплект"],
	["sport-cloth-women","Форма для зала"],
	["swimsuit01","Купальник"],
	["3-tops","Три топа"],
	["off-shoulder-top","Открытые плечи"],
	["parental-advisory-top","Топ с принтом"],
	["top05","Топ 05"],
	["top06","Топ 06"],
	["skirt07","Юбка 07"],
	["jeans-skirt","Джинсовая юбка"],
	["woman-mini-skirt","Мини и футболка"],
	["casual-clothes-crop-top-and-skirt","Кроп-топ и юбка"],
	["bodysuit-and-skirt","Боди и юбка"],
	["simple-neat","Simple Neat"],
	["black-mini-dress","Чёрное мини"],
	["brown-dress-and-skirt","Платье и юбка"],
	["brown-winter-coat","Зимнее пальто"],
	["leopard-dress-and-fur-coat","Леопардовое платье и шуба"],
	["black-lace-lingerie","Чёрное кружево"],
	["lingerie-underwearbra","Бельё · комплект"],
	["lingerie01","Бельё 01"],
	["choker02","Кожаный чокер"],
	["choker03","Жемчуг"],
	["gold-spike-choker","Золотые шипы"],
	["yoga-mats-psx","Коврик"],
	["dumbbells","Гантели · набор"],
	["dumbbells_2","Гантель"],
	["yoga","Йога"]
]
var index:=0
var model:Node3D
var rotating:=true

func show_item(cam:Camera3D,step:int):
	close()
	index=posmod(index+step,ITEMS.size())
	var scene:=load("res://assets/collection/"+ITEMS[index][0]+".glb") as PackedScene
	if scene==null: return
	model=scene.instantiate()
	cam.add_child(model)
	model.position=Vector3(0,.01,-.83)
	model.scale=Vector3.ONE*.43
	model.rotation.x=.55 if index in [21,22,23,24,25] else .1
	for mesh in model.find_children("*","MeshInstance3D",true,false):
		mesh.cast_shadow=GeometryInstance3D.SHADOW_CASTING_SETTING_OFF

func tick(dt:float)->String:
	if rotating: model.rotation.y+=dt*.54
	return "%d / %d   ‹ %s ›\nКурки  Листать    A  %s    Y  Назад"%[index+1,ITEMS.size(),ITEMS[index][1],"Пауза" if rotating else "Вращать"]

func close():
	if is_instance_valid(model): model.free()
	model=null
