package com.flux.docs

import kotlin.math.floor
import kotlin.math.roundToInt

internal data class CarouselSlot(val start:Int,val width:Int,val span:Int)

/**
 * Interpolate between settled keylines, not between independently measured cards.
 * All widths share the same rounded boundary, so the sum is exactly the viewport
 * at every fractional swipe position, including the final card.
 */
internal fun carouselSlots(total:Int,position:Float,count:Int,peek:Int,gap:Int):List<CarouselSlot>{
    if(total<=0||count<=0)return emptyList()
    val p=position.coerceIn(0f,(count-1).toFloat())
    val from=floor(p).toInt()
    val to=(from+1).coerceAtMost(count-1)
    val t=p-from
    val small=peek.coerceIn(0,total/3)
    val spacing=gap.coerceIn(0,small)
    fun span(i:Int,page:Int)=when(i){
        page -> if(page==count-1)total else total-small
        page+1 -> small
        else -> 0
    }
    fun trailing(i:Int,page:Int)=if(i==page&&page<count-1)spacing else 0
    var cumulative=0.0
    var previous=0
    return List(count){i->
        cumulative += span(i,from).toDouble()*(1.0-t)+span(i,to).toDouble()*t
        val boundary=if(i==count-1)total else cumulative.roundToInt().coerceIn(previous,total)
        val width=boundary-previous
        val inset=(trailing(i,from)*(1f-t)+trailing(i,to)*t).roundToInt().coerceIn(0,width)
        val result=CarouselSlot(previous,width-inset,width)
        previous=boundary
        result
    }
}

internal fun carouselTarget(position:Float,velocityInCards:Float,count:Int):Int{
    if(count<=1)return 0
    // A small velocity projection adds momentum without jumping multiple cards.
    val projection=(velocityInCards*.12f).coerceIn(-.48f,.48f)
    return (position+projection).roundToInt().coerceIn(0,count-1)
}
