package com.flux.docs

import android.content.Context
import android.content.ClipboardManager
import android.content.ClipData
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import android.util.LruCache
import java.io.File
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collect
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import kotlin.math.*
private val rc @Composable get()=MaterialTheme.colorScheme
private fun copyReaderText(ctx:Context,text:String){(ctx.getSystemService(Context.CLIPBOARD_SERVICE)as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Extracted text",text));Toast.makeText(ctx,"Copied",Toast.LENGTH_SHORT).show()}
private data class ReaderAction(
    val label:String,val icon:ImageVector,val click:()->Unit,
    val active:Boolean=false,val enabled:Boolean=true
)
private val ReaderActionStyle=TextStyle(fontSize=13.sp,fontWeight=FontWeight.Bold)
@Composable private fun ReaderPill(action:ReaderAction,modifier:Modifier){
    FilledTonalButton(
        onClick=action.click,modifier=modifier.heightIn(min=48.dp),enabled=action.enabled,
        shape=CircleShape,
        contentPadding=PaddingValues(horizontal=8.dp,vertical=8.dp),
        colors=ButtonDefaults.filledTonalButtonColors(
            containerColor=if(action.active)rc.primary else rc.secondaryContainer,
            contentColor=if(action.active)rc.onPrimary else rc.onSecondaryContainer)
    ){
        Icon(action.icon,null,Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text(action.label,style=ReaderActionStyle,textAlign=TextAlign.Center)
    }
}
@Composable private fun ReaderActionGrid(actions:List<ReaderAction>){
    val measurer=rememberTextMeasurer()
    val density=LocalDensity.current
    // The measured value handles Android's nonlinear accessibility font scaling.
    // Three pills fit only when the widest full label, icon and padding fit every cell.
    val widest=actions.maxOfOrNull { action->
        with(density){measurer.measure(AnnotatedString(action.label),style=ReaderActionStyle,
            maxLines=1,softWrap=false).size.width.toDp()}
    }?:0.dp
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top=4.dp)){
        val columns=if(maxWidth>=(widest+40.dp)*3+8.dp)3 else 2
        Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
            actions.chunked(columns).forEach { row->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp),
                    verticalAlignment=Alignment.CenterVertically){
                    row.forEach { action->ReaderPill(action,Modifier.weight(1f)) }
                    repeat(columns-row.size){Spacer(Modifier.weight(1f))}
                }
            }
        }
    }
}

@Composable private fun ReaderFooter(page:Int,count:Int,pdf:Boolean,continuous:Boolean,zoom:Float,
    pageGo:(Int)->Unit,setLayout:(Boolean)->Unit,setZoom:(Float)->Unit){
    val pageLabel="${if(count==0)0 else page+1} / $count"
    val zoomLabel="${(zoom*100).roundToInt()}%"
    val pageStyle=TextStyle(fontSize=14.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center)
    val zoomStyle=TextStyle(fontSize=12.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center)
    val measurer=rememberTextMeasurer()
    val density=LocalDensity.current
    val pageWidth=with(density){measurer.measure(AnnotatedString(pageLabel),style=pageStyle,
        softWrap=false,maxLines=1).size.width.toDp()}
    val zoomWidth=with(density){measurer.measure(AnnotatedString(zoomLabel),style=zoomStyle,
        softWrap=false,maxLines=1).size.width.toDp()}
    val pageControls:@Composable ()->Unit={
        Surface(color=rc.surfaceContainerHigh,shape=CircleShape){
            Row(verticalAlignment=Alignment.CenterVertically){
                IconButton({pageGo(page-1)},enabled=page>0){Icon(Icons.Filled.ChevronLeft,"Previous page")}
                Text(pageLabel,style=pageStyle)
                IconButton({pageGo(page+1)},enabled=page<count-1){Icon(Icons.Filled.ChevronRight,"Next page")}
            }
        }
    }
    val layoutControl:@Composable ()->Unit={
        FilledTonalIconButton({setLayout(!continuous)},enabled=count>0){
            Icon(if(continuous)Icons.Filled.ViewDay else Icons.Filled.ViewCarousel,
                if(continuous)"Continuous vertical scrolling" else "Horizontal swipe paging")
        }
    }
    val zoomControls:@Composable ()->Unit={
        Surface(color=rc.surfaceContainerHigh,shape=CircleShape){
            Row(verticalAlignment=Alignment.CenterVertically){
                IconButton({setZoom((zoom-.25f).coerceAtLeast(1f))}){Icon(Icons.Filled.Remove,"Zoom out")}
                Text(zoomLabel,style=zoomStyle)
                IconButton({setZoom((zoom+.25f).coerceAtMost(if(pdf)4f else 2.5f))}){Icon(Icons.Filled.Add,"Zoom in")}
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top=4.dp)){
        // Five 48 dp touch targets and both measured counters must actually fit.
        if(maxWidth>=240.dp+pageWidth+zoomWidth+8.dp){
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,
                verticalAlignment=Alignment.CenterVertically){
                pageControls();layoutControl();zoomControls()
            }
        }else{
            Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(2.dp),
                horizontalAlignment=Alignment.CenterHorizontally){
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center,
                    verticalAlignment=Alignment.CenterVertically){
                    pageControls()
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp,Alignment.CenterHorizontally),
                    verticalAlignment=Alignment.CenterVertically){
                    layoutControl();zoomControls()
                }
            }
        }
    }
}

// The reader's result lists use the same connected, rounded surface vocabulary
// as the rest of Flux, and keep text / trailing delete targets independently usable.
@Composable private fun ReaderResultRow(label:String,icon:ImageVector,onClick:()->Unit,
    tail:@Composable ()->Unit={}){
    Surface(color=rc.surfaceContainerHighest,shape=RoundedCornerShape(18.dp)){
        Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){
            Row(Modifier.weight(1f).clickable(onClick=onClick).padding(horizontal=12.dp,vertical=12.dp),
                horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=Alignment.CenterVertically){
                Icon(icon,null,Modifier.size(20.dp),tint=rc.onSurfaceVariant)
                Text(label,Modifier.weight(1f),fontWeight=FontWeight.Medium)
            }
            tail()
        }
    }
}
@Composable private fun ReaderTextResult(text:String,close:()->Unit){
    val ctx=LocalContext.current
    FluxDialog(onDismissRequest=close,title={Text("Extracted text")},text={Box(Modifier.heightIn(max=360.dp).verticalScroll(rememberScrollState())){SelectionContainer{Text(text.ifBlank{"No readable text found. English and Arabic recognition are supported."})}}},
        confirmButton={Button({copyReaderText(ctx,text)},enabled=text.isNotBlank()){Text("Copy")}},dismissButton={FilledTonalButton(close){Text("Close")}})
}
@Composable fun Reader(store:DocumentStore,doc:Doc,back:()->Unit){
    val scope=rememberCoroutineScope()
    val pdf=doc.type=="pdf"
    val file=store.file(doc)
    var page by rememberSaveable(doc.id){mutableIntStateOf(doc.position)}
    var count by remember(doc.id){mutableIntStateOf(0)}
    var chapters by remember(doc.id){mutableStateOf<List<Chapter>>(emptyList())}
    var dimensions by remember(doc.id){mutableStateOf<List<Float>>(emptyList())}
    var error by remember{mutableStateOf<String?>(null)}
    var load by remember{mutableStateOf(true)}
    var busy by remember{mutableStateOf(false)}
    var mode by rememberSaveable{mutableStateOf("")}
    var zoom by rememberSaveable(doc.id){mutableFloatStateOf(1f)}
    val layoutKey=if(pdf)"pdf_continuous" else "epub_continuous"
    var continuous by rememberSaveable(doc.id){mutableStateOf(store.prefs.getBoolean(layoutKey,false))}
    var jump by remember{mutableIntStateOf(0)}
    var targetPage by remember{mutableIntStateOf(doc.position)}
    val pageCache=remember(doc.id,file.lastModified()){ReaderBitmapCache()}
    fun setLayout(vertical:Boolean){
        continuous=vertical;store.prefs.edit().putBoolean(layoutKey,vertical).apply()
        targetPage=page;jump++
    }
    var night by rememberSaveable{mutableStateOf(false)}
    var showText by remember{mutableStateOf<String?>(null)}
    var note by remember{mutableStateOf(false)}
    var more by remember{mutableStateOf(false)}
    var bookmarks by remember{mutableStateOf(false)}
    var search by remember{mutableStateOf(false)}
    var query by remember{mutableStateOf("")}
    var hits by remember{mutableStateOf<List<Pair<Int,String>>>(emptyList())}
    var searchProgress by remember{mutableStateOf("")}
    var searchJob by remember{mutableStateOf<Job?>(null)}
    var exportMarked by remember{mutableStateOf(false)}
    val currentDoc=rememberUpdatedState(doc)
    fun update(transform:(Doc)->Doc){val current=store.list.find{it.id==doc.id}?:return;store.update(transform(current))}
    fun task(block:suspend ()->Unit){scope.launch{busy=true;try{block()}catch(e:CancellationException){throw e}catch(e:Exception){error=e.message?:"Couldn't complete operation"}finally{busy=false}}}
    val exportPdf=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")){uri->if(uri!=null)task{store.export(currentDoc.value,uri,exportMarked)}}
    val exportEpub=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/epub+zip")){uri->if(uri!=null)task{store.export(currentDoc.value,uri,false)}}
    fun pageGo(n:Int){
        page=n.coerceIn(0,max(0,count-1));mode="";targetPage=page;jump++
        update{it.copy(position=page)}
    }
    fun pageSeen(n:Int){if(n!=page&&n in 0 until count){page=n;update{it.copy(position=n)}}}
    LaunchedEffect(doc.id){
        try{
            if(pdf){
                dimensions=withContext(Dispatchers.IO){withPdf(file){renderer->
                    List(renderer.pageCount){index->renderer.openPage(index).use{p->
                        (p.width.toFloat()/p.height.coerceAtLeast(1)).coerceIn(.05f,20f)
                    }}
                }}
                count=dimensions.size
            }
            else{chapters=withContext(Dispatchers.IO){epubChapters(file)};count=chapters.size}
            require(count>0){"Document contains no pages"};page=page.coerceIn(0,count-1)
        }catch(e:CancellationException){throw e}catch(e:Exception){error=e.message?:"Can't open document"}
        targetPage=page;load=false
    }
    BackHandler{if(mode.isNotBlank())mode="" else back()}
    fun extract(){
        val index=page;task{
            val text=if(pdf)currentDoc.value.extracted[index]?:extractPage(store.context,file,index) else chapters[index].text
            if(pdf)update{it.copy(extracted=it.extracted+(index to text))}
            showText=text
        }
    }
    fun runSearch(){
        if(query.isBlank())return
        searchJob?.cancel();hits=emptyList();val term=query.trim()
        searchJob=scope.launch{
            try{
                for(i in 0 until count){
                    searchProgress="Searching ${i+1} / $count"
                    val text=if(pdf)store.list.find{it.id==doc.id}?.extracted?.get(i)?:extractPage(store.context,file,i).also{value->update{it.copy(extracted=it.extracted+(i to value))}} else chapters[i].text
                    val at=text.indexOf(term,ignoreCase=true)
                    if(at>=0)hits=hits+(i to text.substring(max(0,at-35),min(text.length,at+term.length+100)).replace("\n"," "))
                }
                searchProgress=if(hits.isEmpty())"No matches"else "${hits.size} matching ${if(pdf)"pages"else"chapters"}"
            }catch(e:CancellationException){throw e}catch(e:Exception){searchProgress=e.message?:"Search failed"}
        }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal=14.dp)){
        Header(doc.title,back){
            FilledTonalIconButton({update{it.copy(bookmarks=if(page in it.bookmarks)it.bookmarks-page else it.bookmarks+page)}},enabled=count>0){Icon(if(page in doc.bookmarks)Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,"Bookmark page")}
            Box{
                FilledTonalIconButton({more=true}){Icon(Icons.Filled.MoreVert,"Reader menu")}
                FluxMenu(more,{more=false}){
                    FluxMenuItem(text={Text("Search text")},onClick={more=false;search=true},leadingIcon={Icon(Icons.Filled.Search,null)})
                    FluxMenuItem(text={Text("Bookmarks and notes")},onClick={more=false;bookmarks=true},leadingIcon={Icon(Icons.Filled.Bookmarks,null)})
                    FluxMenuItem(text={Text("Export original")},leadingIcon={Icon(Icons.Filled.Download,null)},onClick={more=false;exportMarked=false;if(pdf)exportPdf.launch(doc.title+".pdf")else exportEpub.launch(doc.title+".epub")})
                    if(pdf)FluxMenuItem(text={Text("Export annotated PDF")},leadingIcon={Icon(Icons.Filled.Edit,null)},onClick={more=false;exportMarked=true;exportPdf.launch(doc.title+" annotated.pdf")})
                    FluxMenuItem(text={Text("Share original")},leadingIcon={Icon(Icons.Filled.Share,null)},onClick={more=false;runCatching{store.share(doc)}.onFailure{error=it.message}})
                    FluxMenuItem(text={Text(if(continuous)"Horizontal swipe paging" else "Continuous vertical scrolling")},onClick={more=false;setLayout(!continuous)},leadingIcon={Icon(if(continuous)Icons.Filled.ViewCarousel else Icons.Filled.ViewDay,null)})
                    FluxMenuItem(text={Text(if(night)"Normal pages"else"Dark reading mode")},leadingIcon={Icon(if(night)Icons.Filled.LightMode else Icons.Filled.DarkMode,null)},onClick={more=false;night=!night})
                }
            }
        }
        if(load||busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(rc.surfaceContainerLow),contentAlignment=Alignment.Center){
            if(count>0){
                ReaderPages(pdf,continuous,count,page,targetPage,jump,mode,zoom,{zoom=it},
                    file,dimensions,chapters,night,pageCache,doc.marks,
                    {pageSeen(it)},{mark->update{it.copy(marks=it.marks+mark)}},
                    {error=it})
            }else if(load)CircularProgressIndicator()
        }
        ReaderActionGrid(buildList {
            add(ReaderAction("Search",Icons.Filled.Search,{search=true},enabled=count>0))
            add(ReaderAction("OCR / Text",Icons.Filled.TextFields,{extract()},enabled=count>0&&!busy))
            add(ReaderAction("Note",Icons.Filled.NoteAdd,{note=true},enabled=count>0))
            if(pdf){
                add(ReaderAction("Highlight",Icons.Filled.BorderColor,{mode=if(mode=="highlight")""else"highlight"},active=mode=="highlight",enabled=count>0))
                add(ReaderAction("Sign",Icons.Filled.Draw,{mode=if(mode=="sign")""else"sign"},active=mode=="sign",enabled=count>0))
                add(ReaderAction("Undo",Icons.Filled.Undo,{update{d->val last=d.marks.indexOfLast{it.page==page&&it.kind!="note"};d.copy(marks=d.marks.filterIndexed{i,_->i!=last})}},enabled=doc.marks.any{it.page==page&&it.kind!="note"}))
            }
        })
        if(mode.isNotEmpty())Hint(if(mode=="sign")"Draw your signature on the page. Export annotated PDF to keep it."else "Drag on the page to highlight. Tap Highlight again to exit.")
        ReaderFooter(page,count,pdf,continuous,zoom,{pageGo(it)},{setLayout(it)},{zoom=it})
        if(count>1)Slider(page.toFloat(),{if(it.roundToInt()!=page)pageGo(it.roundToInt())},valueRange=0f..(count-1).toFloat(),modifier=Modifier.fillMaxWidth().height(28.dp))
    }
    if(note){
        var value by remember{mutableStateOf("")}
        FluxDialog(onDismissRequest={note=false},title={Text("Page note")},text={OutlinedTextField(value,{value=it},label={Text("Note")},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(18.dp))},confirmButton={Button({update{it.copy(marks=it.marks+Mark(page,"note",emptyList(),value.trim()))};note=false},enabled=value.isNotBlank()){Text("Save")}},dismissButton={FilledTonalButton({note=false}){Text("Cancel")}})
    }
    if(bookmarks)FluxDialog(onDismissRequest={bookmarks=false},title={Text("Bookmarks and notes")},text={
        Column(Modifier.heightIn(max=380.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(4.dp)){
            if(doc.bookmarks.isEmpty()&&doc.marks.none{it.kind=="note"})Hint("No bookmarks or notes yet.")
            doc.bookmarks.sorted().forEach{p->ReaderResultRow("Bookmark · ${p+1}",Icons.Filled.Bookmark,{pageGo(p);bookmarks=false})}
            doc.marks.filter{it.kind=="note"}.forEach{m->ReaderResultRow("${m.page+1} · ${m.note}",Icons.Filled.Note,{pageGo(m.page);bookmarks=false}){IconButton({update{d->d.copy(marks=d.marks-m)}}){Icon(Icons.Filled.Delete,"Delete note")}}}
        }
    },confirmButton={FilledTonalButton({bookmarks=false}){Text("Close")}})
    if(search)FluxDialog(onDismissRequest={searchJob?.cancel();search=false},title={Text("Search document")},text={
        Column{
            OutlinedTextField(query,{query=it},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(18.dp),singleLine=true,label={Text("Find text")},trailingIcon={IconButton({runSearch()}){Icon(Icons.Filled.Search,"Run search")}})
            Button({runSearch()},enabled=query.isNotBlank(),modifier=Modifier.fillMaxWidth()){Text("Search")}
            Hint(searchProgress);Column(Modifier.heightIn(max=300.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(4.dp)){
                hits.forEach{(p,excerpt)->ReaderResultRow("${p+1} · $excerpt",Icons.Filled.Description,{searchJob?.cancel();pageGo(p);search=false})}
            }
        }
    },confirmButton={FilledTonalButton({searchJob?.cancel();search=false}){Text("Close")}})
    showText?.let{ReaderTextResult(it){showText=null}}
    error?.let{FluxDialog(onDismissRequest={error=null},title={Text("Couldn't read document")},text={Text(it)},confirmButton={FilledTonalButton({error=null}){Text("OK")}})}
}

// Page render cache is scoped to one open document. It retains only a bounded number
// of decoded bitmaps; continuous mode composes/renders only the visible pages.
private class ReaderBitmapCache {
    private val pages=object:LruCache<Pair<Int,Int>,Bitmap>(32*1024*1024){
        override fun sizeOf(key:Pair<Int,Int>,value:Bitmap)=value.allocationByteCount
    }
    suspend fun get(file:File,index:Int,resolution:Int):Bitmap=withContext(Dispatchers.IO){
        val key=index to resolution
        pages.get(key)?:renderPdf(file,index,resolution).also{pages.put(key,it)}
    }
}

@Composable
private fun ReaderPages(pdf:Boolean,continuous:Boolean,count:Int,page:Int,targetPage:Int,jump:Int,
                        mode:String,zoom:Float,onZoom:(Float)->Unit,file:File,dimensions:List<Float>,
                        chapters:List<Chapter>,night:Boolean,cache:ReaderBitmapCache,marks:List<Mark>,
                        onPage:(Int)->Unit,onMark:(Mark)->Unit,onError:(String)->Unit){
    val seen=rememberUpdatedState(onPage)
    val marker=rememberUpdatedState(onMark)
    val errors=rememberUpdatedState(onError)
    val byPage=remember(marks){marks.filter{it.kind!="note"}.groupBy{it.page}}
    if(continuous){
        val state=rememberLazyListState(page.coerceIn(0,count-1))
        LaunchedEffect(state,jump){
            state.scrollToItem(targetPage.coerceIn(0,count-1))
            snapshotFlow{
                // Prefer the page with most visible area. A partial preview of the
                // following page must not unexpectedly change the bookmark target.
                val info=state.layoutInfo
                info.visibleItemsInfo.maxByOrNull {
                    min(it.offset+it.size,info.viewportEndOffset)-max(it.offset,info.viewportStartOffset)
                }?.index?:state.firstVisibleItemIndex
            }.distinctUntilChanged().collect{seen.value(it)}
        }
        BoxWithConstraints(Modifier.fillMaxSize()){
            val viewport=maxHeight
            LazyColumn(Modifier.fillMaxSize(),state=state,
                userScrollEnabled=mode.isBlank(),
                verticalArrangement=Arrangement.spacedBy(8.dp),
                contentPadding=PaddingValues(bottom=if(pdf)viewport*.35f else 0.dp)){
                items(count,key={it}){index->
                    if(pdf)PdfPageBlock(file,index,dimensions[index],zoom,onZoom,night,
                        mode,byPage[index].orEmpty(),cache,{marker.value(it)},{errors.value(it)})
                    else EpubChapterBlock(chapters[index],zoom,onZoom,night,Modifier.heightIn(min=viewport))
                }
            }
        }
    }else{
        val state=rememberPagerState(page.coerceIn(0,count-1)){count}
        LaunchedEffect(state,jump){
            state.scrollToPage(targetPage.coerceIn(0,count-1))
            snapshotFlow{state.settledPage}.distinctUntilChanged().collect{seen.value(it)}
        }
        HorizontalPager(state=state,modifier=Modifier.fillMaxSize(),
            verticalAlignment=Alignment.Top,userScrollEnabled=mode.isBlank(),
            pageSpacing=8.dp){index->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState(),enabled=mode.isBlank())){
                if(pdf)PdfPageBlock(file,index,dimensions[index],zoom,onZoom,night,
                    mode,byPage[index].orEmpty(),cache,{marker.value(it)},{errors.value(it)})
                else EpubChapterBlock(chapters[index],zoom,onZoom,night)
            }
        }
    }
}

// Handles multi-touch before the parent scrolling gesture receives motion, while
// allowing normal single-finger paging/vertical scroll when the document is fitted.
// At a zoomed page's horizontal edge, an outward swipe is left to the pager.
private fun Modifier.readerTouch(
    enabled:Boolean,zoom:State<Float>,maximum:Float,
    onTransform:State<(Float,Offset,Offset)->Unit>,
    onPan:State<(Float)->Boolean>,onDouble:State<(Offset)->Unit>
):Modifier {
    if(!enabled)return this
    return this.pointerInput(maximum){
        awaitEachGesture{
            awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Initial)
            var multi=false
            var drag=false
            var ignoreHorizontal=false
            var accumulation=Offset.Zero
            do{
                val event=awaitPointerEvent(PointerEventPass.Initial)
                val fingers=event.changes.count{it.pressed && it.previousPressed}
                if(fingers>=2){
                    multi=true
                    val factor=event.calculateZoom().takeIf{it.isFinite() && it>0f}?:1f
                    val pivot=event.calculateCentroid(useCurrent=false)
                    val pan=event.calculatePan()
                    val target=(zoom.value*factor).coerceIn(1f,maximum)
                    onTransform.value(target,pivot,pan)
                    event.changes.forEach{it.consume()}
                }else if(multi){
                    // Prevent lifting one finger after a pinch from becoming a page swipe.
                    event.changes.forEach{it.consume()}
                }else if(fingers==1 && !ignoreHorizontal && zoom.value>1.01f){
                    val change=event.changes.first{it.pressed && it.previousPressed}
                    val delta=change.position-change.previousPosition
                    accumulation+=delta
                    if(!drag && abs(accumulation.y)>viewConfiguration.touchSlop && abs(accumulation.y)>abs(accumulation.x)){
                        ignoreHorizontal=true
                    }
                    if(drag || (!ignoreHorizontal && abs(accumulation.x)>viewConfiguration.touchSlop && abs(accumulation.x)>abs(accumulation.y))){
                        if(onPan.value(if(drag)delta.x else accumulation.x)){
                            change.consume();drag=true
                        }else if(!drag){
                            // Already at the edge. Parent pager receives the swipe.
                            ignoreHorizontal=true
                        }else{
                            change.consume()
                        }
                    }
                }
            }while(event.changes.any{it.pressed})
        }
    }.pointerInput(maximum){
        detectTapGestures(onDoubleTap={onDouble.value(it)})
    }
}

@Composable
private fun PdfPageBlock(file:File,index:Int,ratio:Float,zoom:Float,onZoom:(Float)->Unit,
                         night:Boolean,mode:String,marks:List<Mark>,cache:ReaderBitmapCache,
                         onMark:(Mark)->Unit,onError:(String)->Unit){
    val zoomNow=rememberUpdatedState(zoom)
    val setZoom=rememberUpdatedState(onZoom)
    val markNow=rememberUpdatedState(onMark)
    val errorNow=rememberUpdatedState(onError)
    var bitmap by remember(file,index){mutableStateOf<Bitmap?>(null)}
    var stroke by remember(index,mode){mutableStateOf<List<Float>>(emptyList())}
    var panX by remember(index){mutableFloatStateOf(0f)}
    val resolution=when{zoom>=2.5f->3000;zoom>=1.65f->2400;else->1800}
    // Keep the previous rendering visible while a sharper render loads after a pinch.
    LaunchedEffect(file,index,resolution){
        try{
            if(bitmap!=null)delay(180)
            bitmap=cache.get(file,index,resolution)
        }catch(e:CancellationException){throw e}catch(e:Exception){errorNow.value(e.message?:"Can't render page ${index+1}")}
    }
    BoxWithConstraints(Modifier.fillMaxWidth()){
        val width=maxWidth
        val widthPx=with(androidx.compose.ui.platform.LocalDensity.current){width.toPx()}
        val onTransform=rememberUpdatedState<(Float,Offset,Offset)->Unit>{target,pivot,pan->
            val scale=target/zoomNow.value
            val bound=widthPx*(target-1f)/2f
            panX=(panX*scale+(widthPx/2f-pivot.x)*(scale-1f)+pan.x).coerceIn(-bound,bound)
            setZoom.value(target)
        }
        val onPan=rememberUpdatedState<(Float)->Boolean>{dx->
            val bound=widthPx*(zoomNow.value-1f)/2f
            val next=(panX+dx).coerceIn(-bound,bound)
            val moved=abs(next-panX)>.05f
            panX=next;moved
        }
        val onDouble=rememberUpdatedState<(Offset)->Unit>{tap->
            val target=if(zoomNow.value>1.01f)1f else 2f
            onTransform.value(target,tap,Offset.Zero)
        }
        LaunchedEffect(widthPx,zoom){
            val bound=widthPx*(zoom-1f)/2f
            panX=panX.coerceIn(-bound,bound)
        }
        val height=(width*zoom/ratio)
        Box(Modifier.fillMaxWidth().height(height).clipToBounds()
            .readerTouch(mode.isBlank(),zoomNow,4f,onTransform,onPan,onDouble),
            contentAlignment=Alignment.TopCenter){
            Box(Modifier.requiredWidth(width*zoom).fillMaxHeight().absoluteOffset{IntOffset(panX.roundToInt(),0)}
                .background(if(night)Color.Black else Color.White)){
                val b=bitmap
                if(b!=null){
                    val invert=if(night)ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
                        -1f,0f,0f,0f,255f,0f,-1f,0f,0f,255f,0f,0f,-1f,0f,255f,0f,0f,0f,1f,0f)))else null
                    Image(b.asImageBitmap(),"PDF page ${index+1}",Modifier.fillMaxSize(),
                        contentScale=ContentScale.FillBounds,colorFilter=invert)
                }else CircularProgressIndicator(Modifier.align(Alignment.Center))
                val pointer=if(mode.isNotBlank())Modifier.pointerInput(index,mode){
                    var points=mutableListOf<Float>()
                    detectDragGestures(onDragStart={p->
                        points=mutableListOf((p.x/size.width).coerceIn(0f,1f),(p.y/size.height).coerceIn(0f,1f))
                        stroke=points.toList()
                    },onDrag={change,_->
                        change.consume()
                        points.add((change.position.x/size.width).coerceIn(0f,1f))
                        points.add((change.position.y/size.height).coerceIn(0f,1f))
                        stroke=points.toList()
                    },onDragEnd={
                        if(points.size>=4)markNow.value(Mark(index,mode,points.toList()))
                        stroke=emptyList()
                    },onDragCancel={stroke=emptyList()})
                }else Modifier
                Canvas(Modifier.fillMaxSize().then(pointer)){
                    val all=marks+(if(stroke.size>=4)listOf(Mark(index,mode,stroke))else emptyList())
                    for(m in all){
                        if(m.points.size<4)continue
                        val path=Path().apply{
                            moveTo(m.points[0]*size.width,m.points[1]*size.height)
                            for(j in 2 until m.points.size step 2)lineTo(m.points[j]*size.width,m.points[j+1]*size.height)
                        }
                        drawPath(path,if(m.kind=="highlight")Color(0x64FFD600)else Color(0xff1e3f89),
                            style=Stroke(if(m.kind=="highlight")size.width*.022f else size.width*.004f,cap=StrokeCap.Round,join=StrokeJoin.Round))
                    }
                }
            }
        }
    }
}

@Composable
private fun EpubChapterBlock(chapter:Chapter,zoom:Float,onZoom:(Float)->Unit,night:Boolean,modifier:Modifier=Modifier){
    val zoomNow=rememberUpdatedState(zoom)
    val setZoom=rememberUpdatedState(onZoom)
    val transform=rememberUpdatedState<(Float,Offset,Offset)->Unit>{target,_,_->setZoom.value(target)}
    val pan=rememberUpdatedState<(Float)->Boolean>{false}
    val doubleTap=rememberUpdatedState<(Offset)->Unit>{setZoom.value(if(zoomNow.value>1.01f)1f else 1.6f)}
    Column(modifier.fillMaxWidth().background(if(night)Color(0xff151619)else rc.surfaceContainer)
        .readerTouch(true,zoomNow,2.5f,transform,pan,doubleTap).padding(18.dp)){
        Text(chapter.title,fontSize=(23*zoom).sp,fontWeight=FontWeight.ExtraBold,color=if(night)Color.White else rc.onSurface)
        Spacer(Modifier.height(14.dp))
        SelectionContainer{
            Text(chapter.text.removePrefix(chapter.title).trimStart().ifBlank{chapter.text},
                fontSize=(18*zoom).sp,lineHeight=(29*zoom).sp,color=if(night)Color(0xffe8e9ed)else rc.onSurface)
        }
    }
}
