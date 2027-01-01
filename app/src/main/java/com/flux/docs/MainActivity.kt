package com.flux.docs

import android.os.Bundle
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.Manifest
import android.content.Intent
import android.net.Uri
import android.graphics.Bitmap
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import com.google.mlkit.vision.documentscanner.*
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID
import java.text.DateFormat
import java.util.Date
import kotlin.math.*

class MainActivity:ComponentActivity(){
    private var incoming by mutableStateOf<Uri?>(null)
    override fun onNewIntent(intent:Intent){super.onNewIntent(intent);if(intent.action==Intent.ACTION_VIEW)incoming=intent.data}
    override fun onCreate(state:Bundle?){
        super.onCreate(state);enableEdgeToEdge()
        if(state==null&&intent.action==Intent.ACTION_VIEW)incoming=intent.data
        val store=DocumentStore(this)
        setContent{
            var theme by remember{mutableIntStateOf(store.prefs.getInt("theme",0))}
            var dynamic by remember{mutableStateOf(store.prefs.getBoolean("dynamic",true))}
            var themedHeader by remember{mutableStateOf(store.prefs.getBoolean("themedHeaderIcon",false))}
            val toggleHeader:()->Unit={themedHeader=!themedHeader;store.prefs.edit().putBoolean("themedHeaderIcon",themedHeader).apply()}
            val dark=if(theme==0)isSystemInDarkTheme()else theme>=2
            val scheme=fluxPalette(this,dark,theme==3,dynamic)
            SideEffect{WindowCompat.getInsetsController(window,window.decorView).apply{isAppearanceLightStatusBars=!dark;isAppearanceLightNavigationBars=!dark}}
            MaterialTheme(colorScheme=scheme){
                Surface(Modifier.fillMaxSize(),color=scheme.surface){
                    CompositionLocalProvider(LocalThemedHeader provides themedHeader,LocalToggleHeader provides toggleHeader){
                        DocsApp(store,incoming,{incoming=null},theme,dynamic,
                            {theme=it;store.prefs.edit().putInt("theme",it).apply()},
                            {dynamic=it;store.prefs.edit().putBoolean("dynamic",it).apply()})
                    }
                }
            }
        }
    }
}
private val c @Composable get()=MaterialTheme.colorScheme
private val LocalThemedHeader=compositionLocalOf{false}
private val LocalToggleHeader=compositionLocalOf<()->Unit>{{}}
private val tabs=listOf("Home","Library","Scan","Menu")
private val normal=listOf(Icons.Outlined.Home,Icons.Outlined.FolderOpen,Icons.Outlined.DocumentScanner)
private val selected=listOf(Icons.Filled.Home,Icons.Filled.Folder,Icons.Filled.DocumentScanner)
@Composable private fun FluxDock(tab:Int,select:(Int)->Unit) {
    val haptic=LocalHapticFeedback.current
    val position by animateFloatAsState(tab.toFloat(),tween(280),label="Dock position")
    val pill=c.secondaryContainer
    Box(Modifier.fillMaxWidth().background(c.surfaceContainerLow).navigationBarsPadding()
        .height(FLUX_DOCK_HEIGHT_DP.dp).padding(top=FLUX_DOCK_TOP_DP.dp)){
        Canvas(Modifier.fillMaxWidth().height(32.dp)){
            val slot=size.width/tabs.size
            val cx=slot*(position+.5f)
            val x=if(layoutDirection==LayoutDirection.Rtl)size.width-cx else cx
            val w=minOf(slot,fluxPillWidth(position).dp.toPx())
            drawRoundRect(pill,Offset(x-w/2,0f),Size(w,size.height),CornerRadius(size.height/2))
        }
        Row(Modifier.fillMaxWidth().selectableGroup()){
            tabs.forEachIndexed{i,page->
                val density=LocalDensity.current
                var slot by remember{mutableFloatStateOf(0f)}
                val filled=fluxCoversTab(position,i,slot)
                val scale by animateFloatAsState(if(filled)1.06f else 1f,tween(150),label="Dock icon")
                Column(Modifier.weight(1f).onSizeChanged{slot=it.width/density.density}
                    .selectable(tab==i,role=Role.Tab,interactionSource=remember{androidx.compose.foundation.interaction.MutableInteractionSource()},indication=null){
                        if(tab!=i){haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove);select(i)}
                    },horizontalAlignment=Alignment.CenterHorizontally){
                    Box(Modifier.height(32.dp),contentAlignment=Alignment.Center){
                        val tint=if(filled)c.onSecondaryContainer else c.onSurfaceVariant
                        val mod=Modifier.size(24.dp).graphicsLayer{scaleX=scale;scaleY=scale}
                        if(i==3)Icon(painterResource(if(filled)R.drawable.flux_menu_selected else R.drawable.flux_menu),null,mod,tint)
                        else Icon(if(filled)selected[i]else normal[i],null,mod,tint)
                    }
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.height(22.dp),contentAlignment=Alignment.Center){
                        Text(page,fontSize=12.sp,lineHeight=14.4.sp,fontFamily=FontFamily.Default,fontWeight=FontWeight.Bold,letterSpacing=(-.42).sp,maxLines=1,overflow=TextOverflow.Ellipsis,color=if(filled)c.onSurface else c.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
private fun segment(i:Int,n:Int):RoundedCornerShape{
    val top=if(i==0)26.dp else 5.dp;val bottom=if(i==n-1)26.dp else 5.dp
    return RoundedCornerShape(top,top,bottom,bottom)
}
@Composable fun Section(title:String){Text(title,Modifier.padding(start=8.dp,top=16.dp,bottom=6.dp),fontSize=21.sp,fontWeight=FontWeight.ExtraBold)}
@Composable fun Hint(text:String){Text(text,color=c.onSurfaceVariant,fontSize=14.sp)}
@Composable private fun RowCard(i:Int,n:Int,title:String,sub:String="",icon:ImageVector,click:()->Unit,tail:@Composable ()->Unit={}){
    Surface(onClick=click,shape=segment(i,n),color=c.surfaceContainer){
        Row(Modifier.fillMaxWidth().padding(14.dp),verticalAlignment=Alignment.CenterVertically){
            Box(Modifier.size(44.dp).background(c.secondaryContainer,CircleShape),contentAlignment=Alignment.Center){
                Icon(icon,null,tint=c.onSecondaryContainer)
            }
            Column(Modifier.weight(1f).padding(horizontal=10.dp)){
                Text(title,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
                if(sub.isNotEmpty())Hint(sub)
            };tail()
        }
    }
}
@Composable fun Header(title:String,back:(()->Unit)?=null,tail:@Composable ()->Unit={}){
    Row(Modifier.fillMaxWidth().height(66.dp),verticalAlignment=Alignment.CenterVertically){
        if(back==null){
            val themed=LocalThemedHeader.current
            val toggle=LocalToggleHeader.current
            val haptic=LocalHapticFeedback.current
            // Flux Notes uses the standalone glyph in a 38 dp slot, not an
            // adaptive launcher mask. The dedicated vector has its own margins.
            Box(Modifier.size(38.dp).semantics{
                    contentDescription="Flux Docs icon";stateDescription=if(themed)"Themed" else "Original"
                }.clickable(interactionSource=remember{androidx.compose.foundation.interaction.MutableInteractionSource()},
                    indication=null,role=Role.Button){
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove);toggle()
                },contentAlignment=Alignment.Center){
                if(themed)Icon(painterResource(R.drawable.docs_header_mono),null,Modifier.size(38.dp),tint=c.primary)
                else Image(painterResource(R.drawable.docs_header_color),null,Modifier.size(38.dp))
            }
        }else FilledTonalIconButton(back){Icon(Icons.Filled.ChevronLeft,"Back")}
        Text(title,Modifier.weight(1f).padding(horizontal=8.dp),fontSize=25.sp,fontWeight=FontWeight.Black,letterSpacing=(-.6).sp,maxLines=1,overflow=TextOverflow.Ellipsis)
        tail()
    }
}
@Composable private fun Pills(labels:List<String>,selected:Int,click:(Int)->Unit){
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(c.surfaceContainerHigh).padding(4.dp)){
        labels.forEachIndexed{i,label->Box(Modifier.weight(1f).clip(CircleShape).background(if(i==selected)c.primary else Color.Transparent).clickable{click(i)}.heightIn(min=42.dp),contentAlignment=Alignment.Center){
            Text(label,fontSize=13.sp,fontWeight=FontWeight.Bold,color=if(i==selected)c.onPrimary else c.onSurface,maxLines=1)
        }}
    }
}
private fun Context.toast(message:String){Toast.makeText(this,message,Toast.LENGTH_LONG).show()}
private fun date(d:Doc)=DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(d.created))
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun DocsApp(store:DocumentStore,incoming:Uri?,consume:()->Unit,theme:Int,dynamic:Boolean,setTheme:(Int)->Unit,setDynamic:(Boolean)->Unit){
    val ctx=LocalContext.current;val scope=rememberCoroutineScope()
    var tab by rememberSaveable{mutableIntStateOf(0)}
    var query by rememberSaveable{mutableStateOf("")};var filter by rememberSaveable{mutableIntStateOf(0)}
    var sort by rememberSaveable{mutableStateOf(LibrarySort.NEWEST.name)}
    var folderMode by rememberSaveable{mutableStateOf(false)}
    var folderPath by rememberSaveable{mutableStateOf("")}
    val location=folderPath.split('/').filter{it.isNotBlank()}
    var toolkit by rememberSaveable{mutableStateOf(false)}
    var toolkitDoc by rememberSaveable{mutableStateOf<String?>(null)}
    var opened by rememberSaveable{mutableStateOf<String?>(null)}
    var options by remember{mutableStateOf<Doc?>(null)}
    var rename by remember{mutableStateOf<Doc?>(null)}
    var remove by remember{mutableStateOf<Doc?>(null)}
    var folder by remember{mutableStateOf<Doc?>(null)}
    var settings by rememberSaveable{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf<String?>(null)}
    var storageGranted by remember{mutableStateOf(canIndexDevice(ctx))}
    var storageBusy by remember{mutableStateOf(false)}
    var storagePrompt by rememberSaveable{mutableStateOf(false)}
    var officeInfo by remember{mutableStateOf(false)}
    var officeAddon by remember{mutableStateOf(officeStatus(ctx))}
    var lastStorageScan by remember{mutableLongStateOf(-1L)}
    var storageError by remember{mutableStateOf<String?>(null)}
    var storageJob by remember{mutableStateOf<Job?>(null)}
    fun refreshStorage(force:Boolean=false){
        storageGranted=canIndexDevice(ctx)
        if(!storageGranted){storageJob?.cancel();storageBusy=false;return}
        if(storageBusy||(!force&&lastStorageScan>=0&&SystemClock.elapsedRealtime()-lastStorageScan<5000))return
        storageBusy=true;storageError=null
        storageJob=scope.launch{
            try{
                val found=scanDevice(ctx)
                if(canIndexDevice(ctx))store.applyDeviceIndex(found)
                lastStorageScan=SystemClock.elapsedRealtime()
            }catch(e:CancellationException){throw e}catch(_:Exception){storageError="Couldn't refresh device documents. Try again."}
            finally{storageBusy=false}
        }
    }
    val legacyPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){refreshStorage(true)}
    val storageSettings=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){refreshStorage(true)}
    fun requestStorage(){
        if(canIndexDevice(ctx)){refreshStorage(true);return}
        if(Build.VERSION.SDK_INT>=30){
            val intent=Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,Uri.parse("package:"+ctx.packageName))
            runCatching{storageSettings.launch(intent)}.onFailure{
                runCatching{storageSettings.launch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))}
                    .onFailure{ctx.toast("Open Settings and grant Flux Docs all-files access.")}
            }
        }else legacyPermission.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
    LaunchedEffect(Unit){
        if(canIndexDevice(ctx))refreshStorage(true)
        else if(!store.prefs.getBoolean("device_prompt_shown",false)){
            storagePrompt=true;store.prefs.edit().putBoolean("device_prompt_shown",true).apply()
        }
    }
    DisposableEffect(ctx){
        val lifecycle=(ctx as? ComponentActivity)?.lifecycle
        val observer=androidx.lifecycle.LifecycleEventObserver{_,event->if(event==androidx.lifecycle.Lifecycle.Event.ON_RESUME){refreshStorage();officeAddon=officeStatus(ctx)}}
        lifecycle?.addObserver(observer)
        onDispose{lifecycle?.removeObserver(observer)}
    }
    LaunchedEffect(tab){if(tab==1&&canIndexDevice(ctx))refreshStorage()}
    val scans=remember{mutableStateListOf<ScanPage>()}
    var draft by remember{mutableStateOf(false)}
    var captureUri by rememberSaveable{mutableStateOf<String?>(null)}
    fun task(block:suspend ()->Unit){scope.launch{busy=true;try{block()}catch(e:CancellationException){throw e}catch(e:Exception){error=e.message?:"Something went wrong"}finally{busy=false}}}
    fun import(uri:Uri){task{val doc=store.import(uri);store.add(doc);opened=doc.id}}
    val filePicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){it?.let(::import)}
    val imagePicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()){uris->
        if(uris.isNotEmpty()){
            val remaining=(10-scans.size).coerceAtLeast(0)
            if(uris.size>remaining)ctx.toast("Only $remaining pages can be added; ${uris.size-remaining} not added. Save this scan before adding more.")
            task{val images=withContext(Dispatchers.IO){uris.take(remaining).map{decodePhoto(ctx,it)}};scans.addAll(images.map{ScanPage(it)});draft=scans.isNotEmpty()}
        }
    }
    val camera=rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()){ok->
        val uri=captureUri?.let(Uri::parse);captureUri=null
        if(ok&&uri!=null)task{val b=withContext(Dispatchers.IO){decodePhoto(ctx,uri)};if(scans.size<10)scans.add(ScanPage(b));draft=true}
    }
    fun fallbackCamera(){
        val file=File(ctx.cacheDir,"capture").apply{mkdirs()}.let{File(it,"${UUID.randomUUID()}.jpg")}
        val uri=FileProvider.getUriForFile(ctx,ctx.packageName+".files",file);captureUri=uri.toString()
        runCatching{camera.launch(uri)}.onFailure{ctx.toast("No camera app available");captureUri=null}
    }
    val scanner=rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()){result->
        if(result.resultCode==android.app.Activity.RESULT_OK){
            val pages=GmsDocumentScanningResult.fromActivityResultIntent(result.data)?.pages.orEmpty()
            task{val items=withContext(Dispatchers.IO){pages.take((10-scans.size).coerceAtLeast(0)).map{decodePhoto(ctx,it.imageUri)}};scans.addAll(items.map{ScanPage(it)});draft=scans.isNotEmpty()}
        }
    }
    fun startScanner(){
        if(scans.size>=10){ctx.toast("Save this scan before adding more pages");return}
        val activity=ctx as? android.app.Activity ?: return
        val options=GmsDocumentScannerOptions.Builder().setGalleryImportAllowed(true).setPageLimit(10-scans.size).setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL).build()
        busy=true
        GmsDocumentScanning.getClient(options).getStartScanIntent(activity).addOnSuccessListener{sender->
            busy=false;runCatching{scanner.launch(IntentSenderRequest.Builder(sender).build())}.onFailure{fallbackCamera()}
        }.addOnFailureListener{busy=false;ctx.toast("Smart scanner unavailable. Opening camera.");fallbackCamera()}
    }
    LaunchedEffect(incoming){incoming?.let{import(it);consume()}}
    val library=store.list.filter{it.externalPath==null||(storageGranted&&it.available)}
    val activeDoc=library.find{it.id==opened}
    if(toolkit){
        PdfToolkit(store,library,library.find{it.id==toolkitDoc},{toolkit=false;toolkitDoc=null},{d->toolkit=false;toolkitDoc=null;opened=d.id})
        return
    }
    if(activeDoc!=null){
        if(officeType(activeDoc.type))OfficeDocumentPanel(store,activeDoc,{opened=null},{opened=it.id})
        else Reader(store,activeDoc,{opened=null})
        return
    }
    if(draft){
        ScanEditor(scans,{draft=false}, {startScanner()}, {imagePicker.launch(arrayOf("image/*"))},busy,{name,options->
            task{val doc=store.scan(scans.map{it.current},name,options);store.add(doc);scans.clear();draft=false;opened=doc.id}
        })
        error?.let{FluxDialog(onDismissRequest={error=null},title={Text("Couldn't finish")},text={Text(it)},confirmButton={Button({error=null}){Text("OK")}})}
        return
    }
    BackHandler(tab!=0||settings){if(settings)settings=false else if(tab==1&&folderMode&&location.isNotEmpty())folderPath=location.dropLast(1).joinToString("/") else tab=0}
    val scroll=rememberLazyListState()
    LaunchedEffect(tab,settings,folderPath,folderMode){scroll.scrollToItem(0)}
    val visible=remember(library,query,filter,sort){
        sortDocuments(library.filter{matchesDocument(it,filter,query)},LibrarySort.valueOf(sort)){d->if(d.externalPath!=null)d.externalSize else store.file(d).length()}
    }
    val folders=remember(visible,folderPath){childFolders(visible,location,::libraryFolder)}
    val listing=if(folderMode&&query.isBlank())visible.filter{libraryFolder(it)==location} else visible
    Scaffold(containerColor=c.surface,contentColor=c.onSurface,bottomBar={FluxDock(tab){tab=it;settings=false}},
        floatingActionButton={if(tab<=1&&!settings){
            ScanFab(scroll.canScrollBackward,{startScanner()})
        }}){pad->
        Column(Modifier.fillMaxSize().padding(pad).padding(horizontal=14.dp)){
            Header(if(settings)"Preferences" else if(tab==0)"flux docs" else tabs[tab],if(settings)({settings=false})else null){
                if(tab<=1)FilledTonalIconButton({filePicker.launch(pickerMime)}){Icon(Icons.Filled.Add,"Import document")}
            }
            if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
            LazyColumn(Modifier.fillMaxSize(),state=scroll,verticalArrangement=Arrangement.spacedBy(3.dp),contentPadding=PaddingValues(bottom=if(tab<=1)100.dp else 18.dp)){
                if(tab==0){
                    val recentPdfs=library.filter{it.type=="pdf"}.take(6)
                    if(recentPdfs.isNotEmpty()){
                        item(key="pdf-carousel"){
                            Row(verticalAlignment=Alignment.CenterVertically){Section("Recent PDFs");Spacer(Modifier.weight(1f));TextButton({tab=1;filter=1;folderMode=false;folderPath=""}){Text("See all PDFs")}}
                            PdfHomeCarousel(store,recentPdfs){opened=it.id}
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                    item{
                        Surface(color=c.primaryContainer,shape=RoundedCornerShape(topStart=30.dp,topEnd=30.dp,bottomStart=6.dp,bottomEnd=6.dp)){
                            Column(Modifier.fillMaxWidth().padding(20.dp)){
                                Row(verticalAlignment=Alignment.CenterVertically){Icon(Icons.Filled.Description,null,tint=c.onPrimaryContainer,modifier=Modifier.size(36.dp));Spacer(Modifier.width(12.dp));Text("Your documents",fontSize=19.sp,fontWeight=FontWeight.Bold,color=c.onPrimaryContainer)}
                                Text(library.size.toString(),fontSize=42.sp,fontWeight=FontWeight.Black,color=c.onPrimaryContainer)
                                Text("Scan, read and organize in one place",color=c.onPrimaryContainer,fontSize=14.sp)
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(3.dp)){
                            HomeAction("Scan", "Camera",Icons.Filled.DocumentScanner,Modifier.weight(1f).fillMaxHeight(),true){startScanner()}
                            HomeAction("Import","PDF · EPUB · Office",Icons.Filled.FileOpen,Modifier.weight(1f).fillMaxHeight(),false){filePicker.launch(pickerMime)}
                        }
                    }
                    item{Spacer(Modifier.height(12.dp));StorageCard(storageGranted,storageBusy,library.count{it.externalPath!=null},storageError,
                        {if(storageGranted)refreshStorage(true)else storagePrompt=true})}
                    item{RowCard(0,1,"PDF toolkit","Merge, split and organize pages",Icons.Filled.Build,{toolkitDoc=null;toolkit=true}){Icon(Icons.Filled.ChevronRight,null)}}
                    item{Row(verticalAlignment=Alignment.CenterVertically){Section("Recent documents");Spacer(Modifier.weight(1f));TextButton({tab=1}){Text("See all")}}}
                    if(library.isEmpty())item{EmptyCard("Your library is empty","Scan or import a PDF, EPUB or Office file.")}
                    itemsIndexed(library.take(6),key={_,d->d.id}){i,d->DocRow(i,min(6,library.size),d,store,{opened=d.id},{options=d})}
                }
                if(tab==1){
                    item{OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),singleLine=true,shape=CircleShape,placeholder={Text("Search documents")},leadingIcon={Icon(Icons.Filled.Search,null)},trailingIcon={if(query.isNotBlank())IconButton({query=""}){Icon(Icons.Filled.Close,"Clear")}})
                        Spacer(Modifier.height(10.dp));Pills(listOf("All","PDF","EPUB","Starred","Office"),filter){filter=it};Spacer(Modifier.height(8.dp))
                        StorageCard(storageGranted,storageBusy,library.count{it.externalPath!=null},storageError,
                            {if(storageGranted)refreshStorage(true)else storagePrompt=true})
                        Spacer(Modifier.height(8.dp))
                        LibraryControls(LibrarySort.valueOf(sort),{sort=it.name},folderMode,{folderMode=it;folderPath=""})
                    }
                    if(folderMode&&query.isBlank()){
                        item{Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                            if(location.isNotEmpty())IconButton({folderPath=location.dropLast(1).joinToString("/")}){Icon(Icons.Filled.ArrowBack,"Parent folder")}
                            Text(if(location.isEmpty())"Folders" else location.joinToString(" / "),fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
                        }}
                        itemsIndexed(folders,key={_,f->"folder:"+f.name}){i,f->
                            RowCard(i,folders.size,f.name,"${f.count} documents",Icons.Filled.Folder,{folderPath=(location+f.name).joinToString("/")}){Icon(Icons.Filled.ChevronRight,null)}
                        }
                    }
                    if(listing.isEmpty()&&(!folderMode||query.isNotBlank()||folders.isEmpty()))item{EmptyCard("No documents found","Import a document or try another search.")}
                    itemsIndexed(listing,key={_,d->d.id}){i,d->DocRow(i,listing.size,d,store,{opened=d.id},{options=d})}
                }
                if(tab==2){
                    item{
                        Surface(onClick={startScanner()},shape=RoundedCornerShape(30.dp),color=c.primaryContainer){
                            Column(Modifier.fillMaxWidth().padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally){
                                Icon(Icons.Filled.DocumentScanner,null,Modifier.size(78.dp),tint=c.onPrimaryContainer)
                                Spacer(Modifier.height(12.dp));Text("Smart scan",fontSize=28.sp,fontWeight=FontWeight.Black,color=c.onPrimaryContainer)
                                Text("Auto-detect, crop and clean pages",color=c.onPrimaryContainer,fontSize=14.sp)
                                Spacer(Modifier.height(12.dp));Button({startScanner()}){Icon(Icons.Filled.CameraAlt,null);Spacer(Modifier.width(8.dp));Text("Open scanner")}
                            }
                        }
                    }
                    item{Section("More ways to scan")}
                    item{RowCard(0,2,"Import photos","Create a multi-page PDF from images",Icons.Filled.PhotoLibrary,{imagePicker.launch(arrayOf("image/*"))}){Icon(Icons.Filled.ChevronRight,null)}}
                    item{RowCard(1,2,"Camera","Use the system camera",Icons.Filled.CameraAlt,{fallbackCamera()}){Icon(Icons.Filled.ChevronRight,null)}}
                    if(scans.isNotEmpty())item{Button({draft=true},Modifier.fillMaxWidth()){Text("Resume scan · ${scans.size} pages")}}
                    item{Section("On-device tools");Hint("OCR, filters, perspective crop and PDF export work directly from your scan. Smart scan uses the Android document scanner when available.")}
                }
                if(tab==3&&!settings){
                    item{RowCard(0,5,"Preferences","Appearance and dynamic colors",Icons.Filled.Settings,{settings=true}){Icon(Icons.Filled.ChevronRight,null)}}
                    item{RowCard(1,5,"Starred documents","Quickly find favorites",Icons.Filled.Star,{tab=1;filter=3;folderMode=false;folderPath=""}){Icon(Icons.Filled.ChevronRight,null)}}
                    item{RowCard(2,5,"Import document","Add a PDF, EPUB or Office file",Icons.Filled.FileOpen,{filePicker.launch(pickerMime)}){Icon(Icons.Filled.ChevronRight,null)}}
                    item{RowCard(3,5,"Device library",if(storageGranted)"Refresh documents in shared storage" else "Find PDF, EPUB and Office files",Icons.Filled.FolderOpen,{if(storageGranted)refreshStorage(true)else storagePrompt=true}){Icon(Icons.Filled.ChevronRight,null)}}
                    item{RowCard(4,5,"PDF toolkit","Merge, split, compress, reorder and more",Icons.Filled.Build,{toolkitDoc=null;toolkit=true}){Icon(Icons.Filled.ChevronRight,null)}}
                    item{Section("About");Surface(shape=RoundedCornerShape(26.dp),color=c.surfaceContainer){Column(Modifier.fillMaxWidth().padding(18.dp)){Text("Flux Docs",fontSize=21.sp,fontWeight=FontWeight.Black);Hint("Version 1.2.0 · Private, on-device documents")}}}
                }
                if(tab==3&&settings){
                    item{Section("Appearance")}
                    item{Pills(listOf("System","Light","Dark","OLED"),theme,setTheme)}
                    item{RowCard(0,2,"Dynamic colors","Match your wallpaper",Icons.Filled.Palette,{setDynamic(!dynamic)}){Switch(dynamic,setDynamic)}}
                    item{
                        val themed=LocalThemedHeader.current
                        val toggle=LocalToggleHeader.current
                        RowCard(1,2,"Themed top icon","Use your wallpaper colors for the Flux Docs header",Icons.Filled.ColorLens,toggle){
                            Switch(themed,{if(it!=themed)toggle()})
                        }
                    }
                    item{Section("Device library");StorageCard(storageGranted,storageBusy,library.count{it.externalPath!=null},storageError,{if(storageGranted)refreshStorage(true)else storagePrompt=true})}
                    item{RowCard(0,1,"Restore hidden documents","Show excluded device files again",Icons.Filled.Restore,{store.restoreHidden();refreshStorage(true)})}
                    item{Section("Office editor");RowCard(0,1,"Optional Office add-on",if(officeAddon==OfficeAddonStatus.TRUSTED)"Installed · offline editing" else "Download full offline Office editor separately",Icons.Filled.Description,{officeAddon=officeStatus(ctx);officeInfo=true}){Icon(Icons.Filled.ChevronRight,null)}}
                    item{Section("Privacy");EmptyCard("Documents stay on your device","Device discovery indexes file names only. Your originals are never copied or deleted by the library.")}
                }
            }
        }
    }
    options?.let{d->FluxActionSheet(onDismissRequest={options=null}){
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=20.dp).padding(bottom=24.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
            Section(d.title)
            val labels=listOf(if(d.favorite)"Remove star" else "Star document",if(d.externalPath!=null)"Rename in library" else "Rename",if(d.externalPath!=null)"Set library folder label" else "Move to folder","Share original",if(d.externalPath!=null)"Hide from library" else "Delete") + if(d.type=="pdf")listOf("PDF toolkit")else emptyList()
            val icons=listOf(Icons.Filled.Star,Icons.Filled.Edit,Icons.Filled.Folder,Icons.Filled.Share,Icons.Filled.Delete)+if(d.type=="pdf")listOf(Icons.Filled.Build)else emptyList()
            labels.forEachIndexed{i,s->RowCard(i,labels.size,s,icon=icons[i],click={options=null;when(i){0->store.update(d.copy(favorite=!d.favorite));1->rename=d;2->folder=d;3->runCatching{store.share(d)}.onFailure{error=it.message};4->remove=d;5->{toolkitDoc=d.id;toolkit=true}}})}
            Spacer(Modifier.height(24.dp))
        }
    }}
    rename?.let{d->NameDialog("Rename document",d.title,{rename=null}){value->store.update(d.copy(title=value));rename=null}}
    folder?.let{d->NameDialog("Folder name",d.folder,{folder=null},allowEmpty=true){value->store.update(d.copy(folder=value));folder=null}}
    remove?.let{d->FluxDialog(onDismissRequest={remove=null},title={Text(if(d.externalPath!=null)"Hide document?"else"Delete document?")},text={Text(if(d.externalPath!=null)"Hide ${d.title} from the library? The file on your device will not be changed." else "Delete ${d.title} from Flux Docs? The original imported file is not changed.")},confirmButton={Button({store.remove(d);remove=null},colors=ButtonDefaults.buttonColors(containerColor=c.errorContainer,contentColor=c.onErrorContainer)){Text(if(d.externalPath!=null)"Hide"else"Delete")}},dismissButton={TextButton({remove=null}){Text("Cancel")}})}
    if(storagePrompt)FluxDialog(onDismissRequest={storagePrompt=false},title={Text("Find documents on this device")},text={Text("Allow storage access to automatically discover PDFs, EPUBs and supported Office documents in shared storage, including Downloads. Flux Docs indexes their names and opens originals without making another copy. Private app folders are not accessible.")},confirmButton={Button({storagePrompt=false;requestStorage()}){Text("Allow access")}},dismissButton={TextButton({storagePrompt=false}){Text("Not now")}})
    if(officeInfo)OfficeAddonInfo({officeInfo=false},officeAddon)
    error?.let{FluxDialog(onDismissRequest={error=null},title={Text("Couldn't finish")},text={Text(it)},confirmButton={Button({error=null}){Text("OK")}})}
}
@Composable private fun ScanFab(compact:Boolean,open:()->Unit){
    val progress by animateFloatAsState(if(compact)0f else 1f,tween(210,easing=FastOutSlowInEasing),label="Scan button width")
    val density=LocalDensity.current
    val measurer=rememberTextMeasurer()
    val label="Scan document"
    val style=TextStyle(fontSize=15.sp,fontWeight=FontWeight.ExtraBold,fontFamily=FontFamily.Default)
    // Use actual font metrics, including OEM fonts and accessibility font scale.
    val measured=with(density){
        measurer.measure(AnnotatedString(label),style=style,softWrap=false,maxLines=1).size.width.toDp()
    }+2.dp
    val shape=RoundedCornerShape(16.dp)
    val haptic=LocalHapticFeedback.current
    BoxWithConstraints(Modifier.height(56.dp),contentAlignment=Alignment.CenterEnd){
        val labelWidth=measured.coerceAtMost((maxWidth-66.dp).coerceAtLeast(0.dp))
        val expandedWidth=56.dp+10.dp+labelWidth
        Box(Modifier.width(expandedWidth).fillMaxHeight(),contentAlignment=Alignment.CenterEnd){
            Box(Modifier.width(56.dp+(10.dp+labelWidth)*progress).fillMaxHeight()
                .shadow(2.dp,shape).clip(shape).background(c.primary).semantics(mergeDescendants=true){
                    contentDescription=label
                    stateDescription=if(compact)"Collapsed" else "Expanded"
                }.clickable(role=Role.Button){haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove);open()},
                contentAlignment=Alignment.Center){
                // Actual measured label width animates within one centered group.
                // Icon and text have equal left/right insets at rest, without offsets.
                Row(Modifier.fillMaxSize().padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.Center){
                    Icon(Icons.Filled.DocumentScanner,null,Modifier.size(24.dp),tint=c.onPrimary)
                    Spacer(Modifier.width(10.dp*progress))
                    if(progress>0f)Box(Modifier.width(labelWidth*progress).clipToBounds(),
                        contentAlignment=Alignment.CenterStart){
                        Text(label,Modifier.wrapContentWidth(Alignment.Start,unbounded=true).width(labelWidth)
                            .graphicsLayer{alpha=((progress-.18f)/.82f).coerceIn(0f,1f)}.clearAndSetSemantics{},
                            color=c.onPrimary,style=style,maxLines=1,softWrap=false,overflow=TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable private fun HomeAction(title:String,sub:String,icon:ImageVector,modifier:Modifier,leading:Boolean,click:()->Unit){
    // The outer corners are rounded; the paired lower center corners stay
    // near-square, following the connected Flux card group.
    val shape=RoundedCornerShape(topStart=5.dp,topEnd=5.dp,bottomStart=if(leading)26.dp else 5.dp,bottomEnd=if(leading)5.dp else 26.dp)
    Surface(onClick=click,modifier=modifier,shape=shape,color=c.surfaceContainer){
        Column(Modifier.padding(17.dp)){Icon(icon,null,tint=c.primary,modifier=Modifier.size(29.dp));Spacer(Modifier.height(8.dp));Text(title,fontWeight=FontWeight.ExtraBold,fontSize=20.sp);Hint(sub)}
    }
}
@Composable private fun EmptyCard(title:String,sub:String){
    Surface(shape=RoundedCornerShape(26.dp),color=c.surfaceContainer){Column(Modifier.fillMaxWidth().padding(20.dp)){Text(title,fontWeight=FontWeight.Bold,fontSize=18.sp);Spacer(Modifier.height(4.dp));Hint(sub)}}
}
@Composable private fun DocRow(i:Int,n:Int,d:Doc,store:DocumentStore,open:()->Unit,options:()->Unit){
    Surface(onClick=open,shape=segment(i,n),color=c.surfaceContainer){
        Row(Modifier.fillMaxWidth().padding(14.dp),verticalAlignment=Alignment.CenterVertically){
            DocumentThumbnail(store,d)
            Column(Modifier.weight(1f).padding(horizontal=10.dp)){
                Text(d.title,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
                Hint("${d.type.uppercase()} · ${if(d.externalPath!=null)"Device" else "Imported"} · ${date(d)}"+if(d.folder.isNotBlank())" · ${d.folder}"else "")
            }
            if(d.favorite)Icon(Icons.Filled.Star,null,Modifier.size(18.dp),tint=c.primary)
            IconButton(options){Icon(Icons.Filled.MoreVert,"Document options")}
        }
    }
}
@Composable fun NameDialog(title:String,initial:String,cancel:()->Unit,allowEmpty:Boolean=false,done:(String)->Unit){
    var name by remember{mutableStateOf(initial)}
    FluxDialog(onDismissRequest=cancel,title={Text(title)},text={OutlinedTextField(name,{name=it},singleLine=true,label={Text("Name")},shape=RoundedCornerShape(20.dp))},confirmButton={Button({done(name.trim())},enabled=allowEmpty||name.isNotBlank()){Text("Save")}},dismissButton={TextButton(cancel){Text("Cancel")}})
}

@Composable private fun StorageCard(granted:Boolean,busy:Boolean,count:Int,error:String?,onClick:()->Unit){
    Surface(onClick=onClick,shape=RoundedCornerShape(26.dp),color=c.surfaceContainer,enabled=!busy){
        Row(Modifier.fillMaxWidth().padding(14.dp),verticalAlignment=Alignment.CenterVertically){
            Box(Modifier.size(44.dp).background(c.secondaryContainer,CircleShape),contentAlignment=Alignment.Center){Icon(Icons.Filled.FolderOpen,null,tint=c.onSecondaryContainer)}
            Column(Modifier.weight(1f).padding(horizontal=10.dp)){
                Text(if(granted)"Device library"else"Find device documents",fontWeight=FontWeight.Bold)
                Hint(error?:if(granted)if(busy)"Searching shared storage…"else "$count on-device documents · tap to refresh" else "Allow access once to find PDF, EPUB and Office files")
            }
            if(busy)CircularProgressIndicator(Modifier.size(24.dp),strokeWidth=2.dp)
            else Icon(if(granted)Icons.Filled.Refresh else Icons.Filled.ChevronRight,if(granted)"Refresh device library"else"Allow device access")
        }
    }
}
