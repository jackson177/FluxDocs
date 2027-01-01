package com.flux.docs

import org.junit.Test
import org.junit.Assert.*

class DockMetricsTest {
    @Test fun weatherPillGeometryAndIconSelection() {
        assertEquals(74,FLUX_DOCK_HEIGHT_DP)
        assertEquals(11,FLUX_DOCK_TOP_DP)
        for(i in 0..3) assertEquals(64f,fluxPillWidth(i.toFloat()),.001f)
        assertEquals(80f,fluxPillWidth(1.5f),.001f)
        assertTrue(fluxCoversTab(2f,2,100f))
        assertFalse(fluxCoversTab(2f,1,100f))
        assertFalse(fluxCoversTab(1.5f,1,100f))
        assertFalse(fluxCoversTab(1.5f,2,100f))
        assertTrue(fluxCoversTab(1.2f,1,100f))
    }
}
