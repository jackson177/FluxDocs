package com.flux.docs

import org.junit.Assert.assertEquals
import org.junit.Test

class ScanSizeTest {
    @Test fun a4FitsPortraitAndLandscape() {
        assertEquals(ScanSize(595f,842f),scanSize(1000,1800,ScanPaper.A4))
        assertEquals(ScanSize(842f,595f),scanSize(1800,1000,ScanPaper.A4))
    }
    @Test fun originalKeepsAspectRatio() {
        val size=scanSize(1300,800,ScanPaper.ORIGINAL)
        assertEquals(842f,size.width,0.001f)
        assertEquals(1300f/800f,size.width/size.height,0.001f)
    }
}
