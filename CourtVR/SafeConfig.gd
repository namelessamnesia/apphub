extends RefCounted
# Keep the old user:// names so existing installations can upgrade in place.
static func restore(cfg:ConfigFile,path:String)->bool:
	for suffix in ["",".bak",".pending"]:
		var candidate:String=path+suffix
		if not FileAccess.file_exists(candidate): continue
		cfg.clear()
		if cfg.load(candidate)==OK and cfg.get_sections().size()>0: return true
	cfg.clear()
	return false

static func write(cfg:ConfigFile,path:String)->Error:
	var pending:=path+".pending"
	var result:=cfg.save(pending)
	if result!=OK: return result
	var check:=ConfigFile.new()
	if check.load(pending)!=OK or check.encode_to_text()!=cfg.encode_to_text(): return ERR_FILE_CORRUPT
	var full:=ProjectSettings.globalize_path(path)
	if FileAccess.file_exists(path):
		check.clear()
		if check.load(path)==OK and check.get_sections().size()>0:
			result=DirAccess.rename_absolute(full,full+".bak")
			if result!=OK: return result
	result=DirAccess.rename_absolute(full+".pending",full)
	if result!=OK and not FileAccess.file_exists(path) and FileAccess.file_exists(path+".bak"):
		DirAccess.copy_absolute(full+".bak",full)
	return result
