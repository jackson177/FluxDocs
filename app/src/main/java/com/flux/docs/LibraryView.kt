package com.flux.docs

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

internal enum class LibrarySort(val label:String) {
    NEWEST("Newest"), OLDEST("Oldest"), NAME_ASC("Name A–Z"), NAME_DESC("Name Z–A"), SIZE("Largest")
}
internal fun matchesDocument(doc:Doc,filter:Int,query:String):Boolean =
    (filter==0||(filter==1&&doc.type=="pdf")||(filter==2&&doc.type=="epub")||(filter==3&&doc.favorite)||(filter==4&&officeType(doc.type))) &&
    (query.isBlank()||doc.title.contains(query.trim(),true)||doc.folder.contains(query.trim(),true)||
        doc.extracted.values.any{it.contains(query.trim(),true)})
internal fun sortDocuments(docs:List<Doc>,sort:LibrarySort,length:(Doc)->Long):List<Doc>{
    val tie=compareBy<Doc>{it.title.lowercase(Locale.ROOT)}.thenBy{it.id}
    return when(sort){
        LibrarySort.NEWEST->docs.sortedWith(compareByDescending<Doc>{it.created}.then(tie))
        LibrarySort.OLDEST->docs.sortedWith(compareBy<Doc>{it.created}.then(tie))
        LibrarySort.NAME_ASC->docs.sortedWith(tie)
        LibrarySort.NAME_DESC->docs.sortedWith(compareByDescending<Doc>{it.title.lowercase(Locale.ROOT)}.thenBy{it.id})
        LibrarySort.SIZE->docs.map{it to length(it)}.sortedWith(compareByDescending<Pair<Doc,Long>>{it.second}.thenBy{it.first.title.lowercase(Locale.ROOT)}.thenBy{it.first.id}).map{it.first}
    }
}
internal fun libraryFolder(doc:Doc):List<String> {
    val path=doc.externalPath
    if(path==null)return listOf("Imported")+doc.folder.split('/').filter{it.isNotBlank()&&it!="."&&it!=".."}
    val parent=File(path).parentFile?.path.orEmpty()
    val primary=android.os.Environment.getExternalStorageDirectory().path
    val alias="/storage/emulated/0"
    val root=when{
        parent==primary||parent.startsWith("$primary/")->primary
        parent==alias||parent.startsWith("$alias/")->alias
        parent.startsWith("/storage/")->parent.removePrefix("/storage/").substringBefore('/').let{"/storage/$it"}
        else->""
    }
    val volume=if(root==primary||root==alias)"Device storage" else if(root.isNotEmpty())"Storage · "+root.substringAfterLast('/') else "Device storage"
    val relative=parent.removePrefix(root).trim('/')
    return listOf(volume)+relative.split('/').filter{it.isNotBlank()}
}
internal data class FolderEntry(val name:String,val count:Int)
internal fun childFolders(docs:List<Doc>,location:List<String>,path:(Doc)->List<String>):List<FolderEntry> =
    docs.map(path).filter{it.size>location.size&&it.take(location.size)==location}
        .groupingBy{it[location.size]}.eachCount().map{FolderEntry(it.key,it.value)}
        .sortedBy{it.name.lowercase(Locale.ROOT)}

@Composable internal fun LibraryControls(sort:LibrarySort,changeSort:(LibrarySort)->Unit,folders:Boolean,changeFolders:(Boolean)->Unit){
    var showSort by remember{mutableStateOf(false)}
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){
        FilledTonalButton({changeFolders(!folders)},modifier=Modifier.weight(1f)){
            Icon(if(folders)Icons.Filled.Folder else Icons.Filled.ViewList,null,Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp));Text(if(folders)"Folders" else "All files")
        }
        Box{
            FilledTonalButton({showSort=true}){Icon(Icons.Filled.Sort,null,Modifier.size(18.dp));Spacer(Modifier.width(6.dp));Text(sort.label)}
            FluxMenu(showSort,{showSort=false}){
                LibrarySort.entries.forEach{value->
                    FluxMenuItem(text={Text(value.label)},onClick={changeSort(value);showSort=false},trailingIcon={if(value==sort)Icon(Icons.Filled.Check,null)})
                }
            }
        }
    }
}
private val pdfThumbs=object:LruCache<String,Bitmap>(8*1024*1024){
    override fun sizeOf(key:String,value:Bitmap)=value.allocationByteCount
}
private val thumbSlots=Semaphore(2)
@Composable internal fun DocumentThumbnail(store:DocumentStore,doc:Doc){
    val file=store.file(doc)
    val key=doc.id+":"+doc.externalModified+":"+doc.externalSize
    val thumbnail by produceState<Bitmap?>(pdfThumbs.get(key),key,doc.type){
        value=pdfThumbs.get(key)
        if(doc.type=="pdf"&&value==null) value=withContext(Dispatchers.IO){
            thumbSlots.withPermit{
                pdfThumbs.get(key)?:runCatching{renderPdf(file,0,216)}.getOrNull()?.also{pdfThumbs.put(key,it)}
            }
        }
    }
    val b=thumbnail
    Box(Modifier.width(44.dp).height(58.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.secondaryContainer),contentAlignment=Alignment.Center){
        if(b!=null) Image(b.asImageBitmap(),null,Modifier.fillMaxSize().padding(2.dp),contentScale=ContentScale.Fit)
        else Icon(when(doc.type){"pdf"->Icons.Filled.PictureAsPdf;"epub"->Icons.Filled.MenuBook;"xlsx","xls","ods"->Icons.Filled.TableChart;"pptx","ppt","odp"->Icons.Filled.Slideshow;else->Icons.Filled.Description},null,tint=MaterialTheme.colorScheme.onSecondaryContainer)
    }
}
