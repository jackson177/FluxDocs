package com.flux.docs
import org.junit.Test
import org.junit.Assert.*
class GeometryTest {
    @Test fun acceptsConvexPage(){
        assertTrue(validQuad(listOf(.1f,.1f,.8f,.12f,.9f,.9f,.1f,.95f)))
        assertTrue(validQuad(listOf(0f,0f,1f,0f,1f,1f,0f,1f)))
    }
    @Test fun rejectsCrossedAndCollapsed(){
        assertFalse(validQuad(listOf(0f,0f,1f,1f,1f,0f,0f,1f)))
        assertFalse(validQuad(List(8){.5f}))
        assertFalse(validQuad(listOf(-1f,0f,1f,0f,1f,1f,0f,1f)))
    }
}
