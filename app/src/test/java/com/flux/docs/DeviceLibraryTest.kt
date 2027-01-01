package com.flux.docs
import org.junit.Assert.*
import org.junit.Test
class DeviceLibraryTest {
    @Test fun supportedFormatsIgnoreCase(){
        assertEquals("pdf",docExtension("Invoice.PDF"))
        assertEquals("epub",docExtension("Book.ePuB"))
        assertNull(docExtension("other.jpg"))
        assertNull(docExtension("pdf"))
    }
    @Test fun identitiesAreStableAndPathSpecific(){
        assertEquals(deviceId("/storage/emulated/0/Download/a.pdf"),deviceId("/storage/emulated/0/Download/a.pdf"))
        assertNotEquals(deviceId("/storage/emulated/0/Download/a.pdf"),deviceId("/storage/emulated/0/Documents/a.pdf"))
    }
}
