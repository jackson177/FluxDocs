package com.flux.docs

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.Locale

internal data class DeviceFile(val path:String,val title:String,val type:String,val folder:String,val modified:Long,val size:Long)
internal fun deviceId(path:String)="device-"+UUID.nameUUIDFromBytes(path.toByteArray(Charsets.UTF_8))
internal fun docExtension(name:String):String?=name.substringAfterLast('.', "").lowercase(Locale.ROOT).takeIf{it=="pdf"||it=="epub"}
internal fun canIndexDevice(context:Context):Boolean=if(Build.VERSION.SDK_INT>=30)Environment.isExternalStorageManager()
    else ContextCompat.checkSelfPermission(context,Manifest.permission.READ_EXTERNAL_STORAGE)==PackageManager.PERMISSION_GRANTED

// Read-only traversal of shared volumes. No document contents are read during indexing.
internal suspend fun scanDevice(context:Context):List<DeviceFile> = withContext(Dispatchers.IO) {
    check(canIndexDevice(context)){"Storage access is required"}
    val roots=(listOf(Environment.getExternalStorageDirectory())+
        context.getExternalFilesDirs(null).mapNotNull { f ->
            val path=f?.absolutePath?:return@mapNotNull null
            val stop=path.indexOf("/Android/data/")
            if(stop<1)null else File(path.substring(0,stop))
        }).mapNotNull{runCatching{it.canonicalFile}.getOrNull()}.distinctBy{it.path}
    val seen=mutableSetOf<String>();val result=linkedMapOf<String,DeviceFile>()
    for(root in roots){
        val pending=java.util.ArrayDeque<File>();pending.add(root)
        val prefix=root.path.trimEnd('/')+"/"
        while(pending.isNotEmpty()){
            currentCoroutineContext().ensureActive()
            val dir=pending.removeLast()
            val canonical=runCatching{dir.canonicalFile}.getOrNull()?:continue
            if((canonical!=root&&!canonical.path.startsWith(prefix))||!seen.add(canonical.path))continue
            val files=runCatching{canonical.listFiles()}.getOrNull()?:continue
            for(f in files){
                if(f.name.startsWith("."))continue
                val path=runCatching{f.canonicalFile}.getOrNull()?:continue
                if(!path.path.startsWith(prefix))continue
                val relative=path.path.removePrefix(prefix)
                if(relative=="Android/data"||relative.startsWith("Android/data/")||
                    relative=="Android/obb"||relative.startsWith("Android/obb/"))continue
                if(f.isDirectory){pending.add(path);continue}
                val kind=docExtension(f.name)?:continue
                if(!path.isFile||!path.canRead())continue
                result[path.path]=DeviceFile(path.path,f.name.substringBeforeLast('.'),kind,
                    relative.substringBeforeLast('/',""),path.lastModified(),path.length())
            }
        }
    }
    result.values.toList()
}
