package com.flux.docs

import org.junit.Assert.*
import org.junit.Test

class CarouselGeometryTest {
    @Test fun settledKeylinesAndFinalPage(){
        val first=carouselSlots(400,0f,6,60,9)
        assertEquals(CarouselSlot(0,331,340),first[0])
        assertEquals(CarouselSlot(340,60,60),first[1])
        val last=carouselSlots(400,5f,6,60,9)
        assertEquals(CarouselSlot(0,400,400),last[5])
    }
    @Test fun everyFractionalPositionFillsExactlyAndIsContinuous(){
        for(width in listOf(101,332,372,417,901))for(count in 1..6){
            var previous:List<CarouselSlot>?=null
            for(step in 0..((count-1)*100)){
                val now=carouselSlots(width,step/100f,count,60,9)
                assertEquals(width,now.sumOf{it.span})
                assertEquals(0,now.first().start)
                now.forEachIndexed{i,slot->
                    assertTrue(slot.width in 0..slot.span)
                    if(i>0)assertEquals(now[i-1].start+now[i-1].span,slot.start)
                    // Each .01 card step moves at most 1% of viewport + rounding.
                    previous?.let{old->assertTrue(kotlin.math.abs(old[i].width-slot.width)<=width*.01f+3)}
                }
                previous=now
            }
        }
    }
    @Test fun projectedTargetDoesNotJumpUnexpectedly(){
        assertEquals(1,carouselTarget(.56f,0f,5))
        assertEquals(1,carouselTarget(.25f,4f,5))
        assertEquals(0,carouselTarget(.2f,-8f,5))
        assertEquals(4,carouselTarget(4f,50f,5))
        assertEquals(0,carouselTarget(0f,-50f,5))
    }
}
