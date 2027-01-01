package com.flux.docs

import org.junit.Assert.*
import org.junit.Test

class PdfToolkitTest {
    @Test fun orderedRangesAndReverse(){
        assertEquals(listOf(2,0,1,4),parsePdfPages("3,1-2, 5",5))
        assertEquals(listOf(3,2,1,0),parsePdfPages("4-1",4))
        assertEquals(listOf(0,1,2),parsePdfPages("all",3))
    }
    @Test fun invalidRanges(){
        for(input in listOf("0","4","1,1","2-","1,,2","9999999999999","-3")){
            assertThrows(IllegalArgumentException::class.java){parsePdfPages(input,3)}
        }
    }
    @Test fun fullOrderOnly(){
        requireFullPageOrder(listOf(1,2,0),3)
        assertThrows(IllegalArgumentException::class.java){requireFullPageOrder(listOf(1,2),3)}
    }
    @Test fun splitIntoGroups(){
        assertEquals(listOf(listOf(0,1),listOf(2,3),listOf(4)),splitPdfPages(5,2))
        assertThrows(IllegalArgumentException::class.java){splitPdfPages(101,1)}
        assertThrows(IllegalArgumentException::class.java){splitPdfPages(5,5)}
    }
    @Test fun rotateMarks(){
        val marks=listOf(.25f,.75f,.5f,.25f)
        assertEquals(listOf(.25f,.25f,.75f,.5f),rotateMarkPoints(marks,90))
        assertEquals(listOf(.75f,.25f,.5f,.75f),rotateMarkPoints(marks,180))
        assertEquals(listOf(.75f,.75f,.25f,.5f),rotateMarkPoints(marks,270))
    }
    @Test fun markCoordinatesWithCropOffsetAndRotation(){
        assertEquals(35f to 170f,pdfMarkPoint(.25f,.25f,10f,20f,100f,200f,0))
        assertEquals(35f to 70f,pdfMarkPoint(.25f,.25f,10f,20f,100f,200f,90))
        assertEquals(85f to 70f,pdfMarkPoint(.25f,.25f,10f,20f,100f,200f,180))
        assertEquals(85f to 170f,pdfMarkPoint(.25f,.25f,10f,20f,100f,200f,270))
    }
}
