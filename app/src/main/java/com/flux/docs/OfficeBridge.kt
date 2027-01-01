package com.flux.docs

import android.app.Activity
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.zip.ZipFile

internal val officeMime=linkedMapOf(
    "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    "doc" to "application/msword",
    "xls" to "application/vnd.ms-excel",
    "ppt" to "application/vnd.ms-powerpoint",
    "odt" to "application/vnd.oasis.opendocument.text",
    "ods" to "application/vnd.oasis.opendocument.spreadsheet",
    "odp" to "application/vnd.oasis.opendocument.presentation"
)
internal val documentMime=linkedMapOf("pdf" to "application/pdf","epub" to "application/epub+zip")+officeMime
internal val pickerMime get()=documentMime.values.toTypedArray()
internal fun mimeForDoc(type:String)=documentMime[type]?:"application/octet-stream"
internal fun officeType(type:String)=type in officeMime
internal fun officeAddonPackage(context:Context)=if(context.packageName.endsWith(".preview"))"com.flux.docs.office.preview" else "com.flux.docs.office"

internal enum class OfficeAddonStatus { NOT_INSTALLED, TRUSTED, WRONG_SIGNATURE, INCOMPATIBLE }

internal fun officeStatus(context:Context):OfficeAddonStatus{
    val packageName=officeAddonPackage(context)
    return try{
        @Suppress("DEPRECATION") val info=context.packageManager.getPackageInfo(packageName,0)
        if(context.packageManager.checkSignatures(context.packageName,packageName)!=PackageManager.SIGNATURE_MATCH)
            OfficeAddonStatus.WRONG_SIGNATURE
        else {
            @Suppress("DEPRECATION") val version=info.versionCode
            if(version<10 || !runCatching{context.packageManager.getActivityInfo(ComponentName(packageName,"org.libreoffice.androidlib.FluxOfficeActivity"),0)}.isSuccess)
                OfficeAddonStatus.INCOMPATIBLE else OfficeAddonStatus.TRUSTED
        }
    }catch(_:PackageManager.NameNotFoundException){OfficeAddonStatus.NOT_INSTALLED}
}

internal fun launchOffice(context:Context,store:DocumentStore,doc:Doc,palette:ColorScheme){
    require(officeType(doc.type)&&doc.externalPath==null){"Choose an editable library copy first"}
    check(officeStatus(context)==OfficeAddonStatus.TRUSTED){"Install the matching signed Office add-on first"}
    val file=store.file(doc)
    check(file.isFile&&file.canRead()&&file.canWrite()){"Document copy is not available"}
    val uri=FileProvider.getUriForFile(context,context.packageName+".files",file,doc.title+"."+doc.type)
    val intent=Intent(Intent.ACTION_EDIT).setComponent(ComponentName(officeAddonPackage(context),"org.libreoffice.androidlib.FluxOfficeActivity"))
        .setDataAndType(uri,mimeForDoc(doc.type))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
    if(context !is Activity)intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    intent.putExtra("fluxTitle",doc.title.take(160))
    intent.putExtra("fluxDirectEdit",true)
    intent.putExtra("fluxDark",palette.surface.luminance()<0.5f)
    intent.putExtra("fluxSurface",palette.surface.toArgb())
    intent.putExtra("fluxContainer",palette.surfaceContainer.toArgb())
    intent.putExtra("fluxContainerHigh",palette.surfaceContainerHigh.toArgb())
    intent.putExtra("fluxOnSurface",palette.onSurface.toArgb())
    intent.putExtra("fluxOnMuted",palette.onSurfaceVariant.toArgb())
    intent.putExtra("fluxPrimary",palette.primary.toArgb())
    intent.putExtra("fluxOnPrimary",palette.onPrimary.toArgb())
    intent.putExtra("fluxPrimaryContainer",palette.primaryContainer.toArgb())
    intent.putExtra("fluxOnPrimaryContainer",palette.onPrimaryContainer.toArgb())
    intent.putExtra("fluxOutline",palette.outlineVariant.toArgb())
    intent.clipData=ClipData.newUri(context.contentResolver,doc.title,uri)
    context.startActivity(intent)
}

internal suspend fun editableOfficeCopy(store:DocumentStore,doc:Doc):Doc=withContext(Dispatchers.IO){
    require(officeType(doc.type))
    val result=Doc(UUID.randomUUID().toString(),doc.title+" (editable copy)",doc.type,folder=doc.folder)
    val target=store.file(result)
    try{
        store.file(doc).inputStream().use{input->target.outputStream().use{output->input.copyBounded(output)}}
        require(target.length()>0){"Empty Office document"}
        result
    }catch(e:Throwable){target.delete();throw e}
}

// This is a prototype module entry point. No public add-on release is claimed.
@Composable internal fun OfficeAddonInfo(close:()->Unit,status:OfficeAddonStatus){
    val ctx=LocalContext.current
    val debug=ctx.packageName.endsWith(".preview")
    val arm64=android.os.Build.SUPPORTED_ABIS.contains("arm64-v8a")
    val title=when(status){
        OfficeAddonStatus.NOT_INSTALLED->"Optional Office editor"
        OfficeAddonStatus.TRUSTED->"Office editor installed"
        OfficeAddonStatus.WRONG_SIGNATURE->"Untrusted Office add-on"
        OfficeAddonStatus.INCOMPATIBLE->"Office add-on needs updating"
    }
    FluxDialog(onDismissRequest=close,title={Text(title)},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("Powered by Collabora Office / LibreOffice. Full document, spreadsheet and presentation editing uses a separate on-device engine.")
            Hint("The base app remains small. The add-on is much larger and needs a one-time Android installation. No account or server is needed for local editing.")
            if(status==OfficeAddonStatus.WRONG_SIGNATURE)Hint("The installed package does not have the same signing certificate as Flux Docs. It will not receive any files.")
            if(debug&&status!=OfficeAddonStatus.TRUSTED)Hint("Development build: install the matching debug Office add-on.")
            if(!debug&&!arm64&&status!=OfficeAddonStatus.TRUSTED)Hint("The optional Office editor currently supports ARM64 Android devices. Scanning and reading remain available on this device.")
        }
    },confirmButton={
        if(status==OfficeAddonStatus.TRUSTED||debug||!arm64)Button(close){Text("Close")}
        else Button({
            // Explicit user action opens Android's normal browser / installation flow.
            val url="https://github.com/jackson177/FluxDocs/releases/download/v1.2.0/FluxDocs-Office-1.2.0-arm64-v8a.apk"
            ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)))
            close()
        }){Text("Get Office add-on")}
    },dismissButton={if(status!=OfficeAddonStatus.TRUSTED&&!debug&&arm64)TextButton(close){Text("Cancel")}})
}

@Composable internal fun OfficeDocumentPanel(store:DocumentStore,doc:Doc,back:()->Unit,onOpenedCopy:(Doc)->Unit){
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    val palette=MaterialTheme.colorScheme
    var addon by remember{mutableStateOf(officeStatus(ctx))}
    var info by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf<String?>(null)}
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mimeForDoc(doc.type))){uri->
        if(uri!=null)scope.launch{
            busy=true
            try{
                store.export(doc,uri,flatten=false)
                Toast.makeText(ctx,"Document saved",Toast.LENGTH_SHORT).show()
            }catch(e:CancellationException){throw e}catch(e:Exception){error=e.message?:"Couldn't save document"}
            finally{busy=false}
        }
    }
    DisposableEffect(ctx){
        val lifecycle=(ctx as? androidx.activity.ComponentActivity)?.lifecycle
        val observer=androidx.lifecycle.LifecycleEventObserver{_,event->
            if(event==androidx.lifecycle.Lifecycle.Event.ON_RESUME)addon=officeStatus(ctx)
        }
        lifecycle?.addObserver(observer)
        onDispose{lifecycle?.removeObserver(observer)}
    }
    BackHandler{if(!busy)back()}
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal=14.dp)){
        Header(doc.title,back)
        Spacer(Modifier.height(12.dp))
        Surface(shape=RoundedCornerShape(30.dp),color=MaterialTheme.colorScheme.primaryContainer){
            Column(Modifier.fillMaxWidth().padding(22.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                Icon(officeIcon(doc.type),null,Modifier.size(48.dp),tint=MaterialTheme.colorScheme.onPrimaryContainer)
                Text(doc.title,fontSize=21.sp,fontWeight=FontWeight.ExtraBold)
                Hint(doc.type.uppercase()+" · "+if(doc.externalPath==null)"Flux Docs copy"else"Device file")
                if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
                Button({
                    if(addon!=OfficeAddonStatus.TRUSTED){info=true;return@Button}
                    scope.launch{
                        busy=true
                        try{
                            val toEdit=if(doc.externalPath==null)doc else editableOfficeCopy(store,doc).also{copy->
                                try{store.add(copy)}catch(e:Exception){store.file(copy).delete();throw e}
                                onOpenedCopy(copy)
                            }
                            launchOffice(ctx,store,toEdit,palette)
                        }catch(e:CancellationException){throw e}catch(e:Exception){error=e.message?:"Couldn't open Office editor"}finally{busy=false}
                    }
                },enabled=!busy,modifier=Modifier.fillMaxWidth()){
                    Text(if(addon!=OfficeAddonStatus.TRUSTED)"Get Office editor" else if(doc.externalPath==null)"Open Office editor"else"Edit a copy")
                }
                Hint(if(doc.externalPath==null)"Changes are saved to this private library copy." else "An editable copy will be made. The original device file is unchanged.")
            }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton({export.launch(doc.title+"."+doc.type)},Modifier.fillMaxWidth(),enabled=!busy){
            Icon(Icons.Filled.SaveAlt,null);Spacer(Modifier.width(8.dp));Text("Save a copy")
        }
        OutlinedButton({runCatching{store.share(doc)}.onFailure{error=it.message}},Modifier.fillMaxWidth(),enabled=!busy){
            Icon(Icons.Filled.Share,null);Spacer(Modifier.width(8.dp));Text("Share document")
        }
    }
    if(info)OfficeAddonInfo({info=false},addon)
    error?.let{FluxDialog(onDismissRequest={error=null},title={Text("Office editor unavailable")},text={Text(it)},confirmButton={Button({error=null}){Text("OK")}})}
}

private fun officeIcon(type:String)=when(type){
    "xlsx","xls","ods"->Icons.Filled.TableChart
    "pptx","ppt","odp"->Icons.Filled.Slideshow
    else->Icons.Filled.Description
}
