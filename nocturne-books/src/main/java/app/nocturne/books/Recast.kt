package app.nocturne.books

/** Refresh a v0.13 chapter without reflow. A single old line with several speakers
 * cannot be split without breaking highlight offsets, so keep its existing role. */
internal object Recast {
    private fun plain(s:String)=s.filterNot { it.isWhitespace() }

    fun chapter(uri:String,lines:List<String>):String {
        if("&rev=14" in uri) return uri
        val clock=ReadingClock.read(uri)
        require(lines.size==clock.lengths.size)
        val joins=uri.substringAfter("&j=","").substringBefore('&').padEnd(lines.size,'0')
        val roles=uri.substringAfter("&r=","").substringBefore('&').take(lines.size).padEnd(lines.size,'n').toCharArray()
        val people=MutableList(lines.size){""}
        val ranges=mutableListOf<IntRange>()
        var from=0
        for(i in 1..lines.size) if(i==lines.size || joins[i]!='1') {
            ranges+=from until i
            from=i
        }
        val scene=Scene()
        fun paragraph(range:IntRange)=range.joinToString(" "){lines[it]}.replace('\u2029',' ')
        for((ix,range) in ranges.withIndex()) {
            val text=paragraph(range)
            val parts=scene.read(text,ranges.getOrNull(ix+1)?.let {paragraph(it)}.orEmpty())
            var end=0
            var row=range.first
            var rowStart=0
            for(part in parts) {
                val start=end
                end+=plain(part.text).length
                while(row<=range.last) {
                    val rowEnd=rowStart+plain(lines[row]).length
                    if(rowEnd>end) break
                    if(rowStart>=start && part.role!='n') {
                        roles[row]=part.role
                        people[row]=part.person
                    }
                    rowStart=rowEnd
                    row++
                }
            }
        }
        val manual=if("&o=" in uri)"&o="+uri.substringAfter("&o=") else ""
        return uri.substringBefore('&')+"&r="+String(roles)+"&j="+joins+"&rev=14"+RoleEdits.names(people)+manual
    }
}
