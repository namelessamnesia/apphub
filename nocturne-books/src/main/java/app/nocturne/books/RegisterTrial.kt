package app.nocturne.books

/** Optional synthesis controls only. No changes to the pack or other delivery settings. */
internal data class RegisterTrial(val key:String,val pitch:Float,val expression:Float) {
    fun applyTo(value:Delivery)=value.copy(pitch=pitch,expression=expression)
    companion object {
        fun forSlot(pack:FamilyPack?,i:Int):RegisterTrial? {
            if(pack==null || i !in 0..2)return null
            return when(Triple(i,pack.names.getOrNull(i),pack.defaults.getOrNull(i))) {
                Triple(0,"Чонишвили",1) -> RegisterTrial("upperNarrator",1.15f,.10f)
                Triple(1,"Терновский",0) -> RegisterTrial("lowerNarrator",.89f,.08f)
                Triple(2,"Кузнецов",0) -> RegisterTrial("middleNarrator",.92f,.10f)
                else -> null
            }
        }
    }
}
