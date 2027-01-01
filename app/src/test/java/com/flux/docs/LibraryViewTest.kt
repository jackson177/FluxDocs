package com.flux.docs

import org.junit.Assert.*
import org.junit.Test

class LibraryViewTest {
    private val docs=listOf(
        Doc("b","zebra","pdf",created=5,externalSize=300,folder="Work",favorite=true),
        Doc("a","Alpha","epub",created=1,folder="Books",extracted=mapOf(0 to "Sapphire")),
        Doc("c","beta","pdf",created=9,folder="Work/Reports")
    )
    @Test fun stableSortAndSearch(){
        assertEquals(listOf("a","c","b"),sortDocuments(docs,LibrarySort.NAME_ASC){it.externalSize}.map{it.id})
        assertEquals(listOf("c","b","a"),sortDocuments(docs,LibrarySort.NEWEST){it.externalSize}.map{it.id})
        assertEquals("b",sortDocuments(docs,LibrarySort.SIZE){it.externalSize}.first().id)
        assertTrue(matchesDocument(docs[1],2,"sapphire"))
        assertFalse(matchesDocument(docs[1],1,"sapphire"))
        assertEquals(listOf("b"),docs.filter{matchesDocument(it,3,"")}.map{it.id})
        assertEquals(listOf("Work"),childFolders(docs,listOf("Imported")){listOf("Imported")+it.folder.split('/')}.filter{it.count==2}.map{it.name})
        assertEquals(listOf(FolderEntry("Reports",1)),childFolders(docs,listOf("Imported","Work")){listOf("Imported")+it.folder.split('/')})
    }
}
