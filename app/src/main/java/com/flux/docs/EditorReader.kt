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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import kotlin.math.*
private val c @Composable get()=MaterialTheme.colorScheme
private fun copyText(ctx:Context,text:String){(ctx.getSystemService(Context.CLIPBOARD_SERVICE)as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Extracted text",text));Toast.makeText(ctx,"Copied",Toast.LENGTH_SHORT).show()}
@Composable private fun ActionPill(label:String,icon:androidx.compose.ui.graphics.vector.ImageVector,click:()->Unit,active:Boolean=false,enabled:Boolean=true){
    FilledTonalButton(click,enabled=enabled,colors=ButtonDefaults.filledTonalButtonColors(containerColor=if(active)c.primary else c.secondaryContainer,contentColor=if(active)c.onPrimary else c.onSecondaryContainer)){
        Icon(icon,null,Modifier.size(19.dp));Spacer(Modifier.width(6.dp));Text(label,fontWeight=FontWeight.Bold,fontSize=13.sp)
    }
}
@Composable private fun TextResult(text:String,close:()->Unit){
    val ctx=LocalContext.current
    AlertDialog(onDismissRequest=close,title={Text("Extracted text")},text={Box(Modifier.heightIn(max=360.dp).verticalScroll(rememberScrollState())){SelectionContainer{Text(text.ifBlank{"No readable text found. Latin-script recognition is supported."})}}},
        confirmButton={TextButton({copyText(ctx,text)},enabled=text.isNotBlank()){Text("Copy")}},dismissButton={TextButton(close){Text("Close")}})
}
@Composable fun ScanEditor(pages:MutableList<Bitmap>,back:()->Unit,add:()->Unit,photos:()->Unit,busy:Boolean,save:(String)->Unit){
    val scope=rememberCoroutineScope()
    var page by rememberSaveable{mutableIntStateOf(0)}
    var processing by remember{mutableStateOf(false)}
    var title by rememberSaveable{mutableStateOf("Scan "+java.text.SimpleDateFormat("yyyy-MM-dd HH-mm",java.util.Locale.US).format(java.util.Date()))}
    var saving by remember{mutableStateOf(false)}
    var confirmDelete by remember{mutableStateOf(false)}
    var result by remember{mutableStateOf<String?>(null)}
    var error by remember{mutableStateOf<String?>(null)}
    var crop by remember{mutableStateOf<List<Float>?>(null)}
    val b=pages.getOrNull(page)
    var originals=remember{mutableMapOf<Int,Bitmap>()}
    var filters=remember{mutableStateMapOf<Int,Int>()}
    LaunchedEffect(pages.size){page=page.coerceIn(0,max(0,pages.lastIndex))}
    fun work(block:suspend ()->Unit){scope.launch{processing=true;try{block()}catch(e:CancellationException){throw e}catch(e:Exception){error=e.message?:"Scan edit failed"}finally{processing=false}}}
    fun edit(transform:(Bitmap)->Bitmap){val source=b?:return;val idx=page;work{val out=withContext(Dispatchers.Default){transform(source)};if(idx in pages.indices)pages[idx]=out;originals.remove(idx);filters.remove(idx)}}
    BackHandler{if(crop!=null)crop=null else back()}
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal=14.dp)){
        Header("Scan preview",back){
            FilledTonalIconButton({saving=true},enabled=pages.isNotEmpty()&&!processing&&!busy){Icon(Icons.Filled.Check,"Save PDF")}
        }
        if(processing||busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(b==null){Spacer(Modifier.weight(1f));Text("Add a page to begin");Button(add){Text("Add page")};Spacer(Modifier.weight(1f));return}
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(c.surfaceContainerLow),contentAlignment=Alignment.Center){
            BoxWithConstraints(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){
                val ratio=b.width.toFloat()/b.height
                val w=min(maxWidth.value,maxHeight.value*ratio).dp
                Box(Modifier.width(w).aspectRatio(ratio)){
                    Image(b.asImageBitmap(),description(page),Modifier.fillMaxSize())
                    crop?.let{points->
                        val current=rememberUpdatedState(points)
                        val color=c.primary
                        Canvas(Modifier.fillMaxSize().pointerInput(page){
                            var corner=0
                            detectDragGestures(onDragStart={pos->val p=current.value;corner=(0..3).minBy{hypot(p[it*2]*size.width-pos.x,p[it*2+1]*size.height-pos.y)}},
                                onDrag={change,amount->change.consume();val p=current.value.toMutableList();p[corner*2]=(p[corner*2]+amount.x/size.width).coerceIn(0f,1f);p[corner*2+1]=(p[corner*2+1]+amount.y/size.height).coerceIn(0f,1f);crop=p})
                        }){
                            val p=points.chunked(2).map{Offset(it[0]*size.width,it[1]*size.height)}
                            for(i in p.indices){drawLine(color,p[i],p[(i+1)%4],3.dp.toPx());drawCircle(Color.White,10.dp.toPx(),p[i]);drawCircle(color,8.dp.toPx(),p[i])}
                        }
                    }
                }
            }
        }
        if(crop!=null){
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                OutlinedButton({crop=null},Modifier.weight(1f)){Text("Cancel")}
                Button({val points=crop!!;crop=null;edit{cropQuad(it,points)}},Modifier.weight(1f)){Text("Apply crop")}
            }
        }else{
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                ActionPill("Auto crop",Icons.Filled.CropFree,{crop=autoQuad(b)},enabled=!processing)
                ActionPill("Crop",Icons.Filled.Crop,{crop=listOf(0f,0f,1f,0f,1f,1f,0f,1f)},enabled=!processing)
                ActionPill("Rotate",Icons.Filled.RotateRight,{edit(::rotate)},enabled=!processing)
                ActionPill("OCR",Icons.Filled.TextFields,{work{result=recognize(b)}},enabled=!processing)
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                listOf("Original","Gray","B&W","Enhance").forEachIndexed{i,label->
                    ActionPill(label,when(i){0->Icons.Filled.Image;1->Icons.Filled.FilterBAndW;2->Icons.Filled.Contrast;else->Icons.Filled.AutoFixHigh},{
                        val idx=page;val source=originals.getOrPut(idx){b};work{val filtered=withContext(Dispatchers.Default){filter(source,i)};if(idx in pages.indices){pages[idx]=filtered;filters[idx]=i}}
                    },active=(filters[page]?:0)==i,enabled=!processing)
                }
            }
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
            IconButton({page--},enabled=page>0&&!processing){Icon(Icons.Filled.ChevronLeft,"Previous scan page")}
            Text("${page+1} / ${pages.size}",fontWeight=FontWeight.Bold)
            IconButton({page++},enabled=page<pages.lastIndex&&!processing){Icon(Icons.Filled.ChevronRight,"Next scan page")}
            Spacer(Modifier.weight(1f))
            IconButton({if(page>0){val v=pages.removeAt(page);pages.add(page-1,v);page--;originals.clear();filters.clear()}},enabled=page>0&&!processing){Icon(Icons.Filled.ArrowBack,"Move page earlier")}
            IconButton({if(page<pages.lastIndex){val v=pages.removeAt(page);pages.add(page+1,v);page++;originals.clear();filters.clear()}},enabled=page<pages.lastIndex&&!processing){Icon(Icons.Filled.ArrowForward,"Move page later")}
            IconButton({confirmDelete=true},enabled=!processing){Icon(Icons.Filled.Delete,"Remove page")}
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            OutlinedButton(add,Modifier.weight(1f),enabled=pages.size<10&&!processing&&!busy){Icon(Icons.Filled.AddAPhoto,null);Spacer(Modifier.width(6.dp));Text("Scan")}
            OutlinedButton(photos,Modifier.weight(1f),enabled=pages.size<10&&!processing&&!busy){Text("Photos",maxLines=1)}
            Button({saving=true},Modifier.weight(1f),enabled=!processing&&!busy){Text("Save PDF")}
        }
    }
    if(saving)NameDialog("Save PDF",title,{saving=false}){value->title=value;saving=false;save(value)}
    if(confirmDelete)AlertDialog(onDismissRequest={confirmDelete=false},title={Text("Remove this page?")},confirmButton={TextButton({pages.removeAt(page);page=page.coerceAtMost(max(0,pages.lastIndex));originals.clear();filters.clear();confirmDelete=false;if(pages.isEmpty())back()}){Text("Remove")}},dismissButton={TextButton({confirmDelete=false}){Text("Cancel")}})
    result?.let{TextResult(it){result=null}}
    error?.let{AlertDialog(onDismissRequest={error=null},title={Text("Unable to edit page")},text={Text(it)},confirmButton={TextButton({error=null}){Text("OK")}})}
}
private fun description(i:Int)="Scan page ${i+1}"

@Composable fun Reader(store:DocumentStore,doc:Doc,back:()->Unit){
    val scope=rememberCoroutineScope()
    val pdf=doc.type=="pdf"
    val file=store.file(doc)
    var page by rememberSaveable(doc.id){mutableIntStateOf(doc.position)}
    var count by remember(doc.id){mutableIntStateOf(0)}
    var chapters by remember(doc.id){mutableStateOf<List<Chapter>>(emptyList())}
    var bitmap by remember(doc.id){mutableStateOf<Bitmap?>(null)}
    var error by remember{mutableStateOf<String?>(null)}
    var load by remember{mutableStateOf(true)}
    var busy by remember{mutableStateOf(false)}
    var mode by rememberSaveable{mutableStateOf("")}
    var stroke by remember{mutableStateOf<List<Float>>(emptyList())}
    var zoom by rememberSaveable{mutableFloatStateOf(1f)}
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
    fun pageGo(n:Int){page=n.coerceIn(0,max(0,count-1));stroke=emptyList();mode="";update{it.copy(position=page)}}
    LaunchedEffect(doc.id){
        try{
            if(pdf)count=withContext(Dispatchers.IO){pdfCount(file)}
            else{chapters=withContext(Dispatchers.IO){epubChapters(file)};count=chapters.size}
            require(count>0){"Document contains no pages"};page=page.coerceIn(0,count-1)
        }catch(e:Exception){error=e.message?:"Can't open document"}
        if(!pdf)load=false
    }
    LaunchedEffect(page,count,pdf){if(pdf&&count>0){load=true;bitmap=null;try{bitmap=withContext(Dispatchers.IO){renderPdf(file,page)}}catch(e:CancellationException){throw e}catch(e:Exception){error=e.message?:"Can't render page"}finally{load=false}}}
    BackHandler{if(mode.isNotBlank()){mode="";stroke=emptyList()} else back()}
    fun extract(){
        val index=page;task{
            val text=if(pdf)currentDoc.value.extracted[index]?:extractPage(file,index) else chapters[index].text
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
                    val text=if(pdf)store.list.find{it.id==doc.id}?.extracted?.get(i)?:extractPage(file,i).also{value->update{it.copy(extracted=it.extracted+(i to value))}} else chapters[i].text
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
                DropdownMenu(more,{more=false}){
                    DropdownMenuItem(text={Text("Search text")},onClick={more=false;search=true},leadingIcon={Icon(Icons.Filled.Search,null)})
                    DropdownMenuItem(text={Text("Bookmarks and notes")},onClick={more=false;bookmarks=true},leadingIcon={Icon(Icons.Filled.Bookmarks,null)})
                    DropdownMenuItem(text={Text("Export original")},onClick={more=false;exportMarked=false;if(pdf)exportPdf.launch(doc.title+".pdf")else exportEpub.launch(doc.title+".epub")})
                    if(pdf)DropdownMenuItem(text={Text("Export annotated PDF")},onClick={more=false;exportMarked=true;exportPdf.launch(doc.title+" annotated.pdf")})
                    DropdownMenuItem(text={Text("Share original")},onClick={more=false;runCatching{store.share(doc)}.onFailure{error=it.message}})
                    DropdownMenuItem(text={Text(if(night)"Normal pages"else"Dark reading mode")},onClick={more=false;night=!night})
                }
            }
        }
        if(load||busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surfaceContainerLow),contentAlignment=Alignment.Center){
            if(pdf){
                val b=bitmap
                if(b!=null){
                    val ratio=b.width.toFloat()/b.height
                    val docState=rememberUpdatedState(doc)
                    val pageState=rememberUpdatedState(page)
                    val modeState=rememberUpdatedState(mode)
                    BoxWithConstraints(Modifier.fillMaxSize(),contentAlignment=Alignment.TopCenter){
                        val w=maxWidth*zoom
                        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState()),contentAlignment=Alignment.TopCenter){
                        Box(Modifier.width(w).aspectRatio(ratio).background(Color.White)){
                            val invert=if(night)ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(-1f,0f,0f,0f,255f,0f,-1f,0f,0f,255f,0f,0f,-1f,0f,255f,0f,0f,0f,1f,0f)))else null
                            Image(b.asImageBitmap(),"PDF page ${page+1}",Modifier.fillMaxSize(),colorFilter=invert)
                            val marks=doc.marks.filter{it.page==page&&it.kind!="note"}
                            val pointer=if(mode.isNotEmpty())Modifier.pointerInput(page,mode){
                                var points=mutableListOf<Float>()
                                detectDragGestures(onDragStart={p->points=mutableListOf((p.x/size.width).coerceIn(0f,1f),(p.y/size.height).coerceIn(0f,1f));stroke=points.toList()},
                                    onDrag={change,_->change.consume();points.add((change.position.x/size.width).coerceIn(0f,1f));points.add((change.position.y/size.height).coerceIn(0f,1f));stroke=points.toList()},
                                    onDragEnd={if(points.size>=4){val mark=Mark(pageState.value,modeState.value,points.toList());update{it.copy(marks=it.marks+mark)}};stroke=emptyList()},onDragCancel={stroke=emptyList()})
                            }else Modifier
                            Canvas(Modifier.fillMaxSize().then(pointer)){
                                val all=marks+(if(stroke.size>=4)listOf(Mark(page,mode,stroke))else emptyList())
                                for(m in all){if(m.points.size<4)continue
                                    val path=Path().apply{moveTo(m.points[0]*size.width,m.points[1]*size.height);for(j in 2 until m.points.size step 2)lineTo(m.points[j]*size.width,m.points[j+1]*size.height)}
                                    drawPath(path,if(m.kind=="highlight")Color(0x64FFD600)else Color(0xff1e3f89),style=Stroke(if(m.kind=="highlight")size.width*.022f else size.width*.004f,cap=StrokeCap.Round,join=StrokeJoin.Round))
                                }
                            }
                        }
                    }
                    }
                }else if(load)CircularProgressIndicator()
            }else if(chapters.isNotEmpty()){
                val chapter=chapters[page.coerceIn(0,chapters.lastIndex)]
                Column(Modifier.fillMaxSize().background(if(night)Color(0xff151619)else c.surfaceContainer).verticalScroll(rememberScrollState()).padding(18.dp)){
                    Text(chapter.title,fontSize=23.sp,fontWeight=FontWeight.ExtraBold,color=if(night)Color.White else c.onSurface)
                    Spacer(Modifier.height(14.dp));SelectionContainer{Text(chapter.text.removePrefix(chapter.title).trimStart().ifBlank{chapter.text},fontSize=(18*zoom).sp,lineHeight=(29*zoom).sp,color=if(night)Color(0xffe8e9ed)else c.onSurface)}
                }
            }else if(load)CircularProgressIndicator()
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)){
            ActionPill("Search",Icons.Filled.Search,{search=true},enabled=count>0)
            ActionPill("OCR / Text",Icons.Filled.TextFields,{extract()},enabled=count>0&&!busy)
            ActionPill("Note",Icons.Filled.NoteAdd,{note=true},enabled=count>0)
        }
        if(pdf){
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                ActionPill("Highlight",Icons.Filled.BorderColor,{mode=if(mode=="highlight")""else"highlight"},mode=="highlight")
                ActionPill("Sign",Icons.Filled.Draw,{mode=if(mode=="sign")""else"sign"},mode=="sign")
                ActionPill("Undo",Icons.Filled.Undo,{update{d->val last=d.marks.indexOfLast{it.page==page&&it.kind!="note"};d.copy(marks=d.marks.filterIndexed{i,_->i!=last})}},enabled=doc.marks.any{it.page==page&&it.kind!="note"})
            }
        }
        if(mode.isNotEmpty())Hint(if(mode=="sign")"Draw your signature on the page. Export annotated PDF to keep it."else "Drag on the page to highlight. Tap Highlight again to exit.")
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            IconButton({pageGo(page-1)},enabled=page>0){Icon(Icons.Filled.ChevronLeft,"Previous page")}
            Text("${if(count==0)0 else page+1} / $count",fontWeight=FontWeight.Bold)
            IconButton({pageGo(page+1)},enabled=page<count-1){Icon(Icons.Filled.ChevronRight,"Next page")}
            Spacer(Modifier.weight(1f))
            IconButton({zoom=(zoom-.2f).coerceAtLeast(.8f)}){Icon(Icons.Filled.Remove,"Zoom out")}
            Text("${(zoom*100).roundToInt()}%",fontSize=12.sp)
            IconButton({zoom=(zoom+.2f).coerceAtMost(2.4f)}){Icon(Icons.Filled.Add,"Zoom in")}
        }
        if(count>1)Slider(page.toFloat(),{pageGo(it.roundToInt())},valueRange=0f..(count-1).toFloat(),modifier=Modifier.fillMaxWidth().height(28.dp))
    }
    if(note){
        var value by remember{mutableStateOf("")}
        AlertDialog(onDismissRequest={note=false},title={Text("Page note")},text={OutlinedTextField(value,{value=it},label={Text("Note")})},confirmButton={TextButton({update{it.copy(marks=it.marks+Mark(page,"note",emptyList(),value.trim()))};note=false},enabled=value.isNotBlank()){Text("Save")}},dismissButton={TextButton({note=false}){Text("Cancel")}})
    }
    if(bookmarks)AlertDialog(onDismissRequest={bookmarks=false},title={Text("Bookmarks and notes")},text={
        Column(Modifier.heightIn(max=380.dp).verticalScroll(rememberScrollState())){
            if(doc.bookmarks.isEmpty()&&doc.marks.none{it.kind=="note"})Hint("No bookmarks or notes yet.")
            doc.bookmarks.sorted().forEach{p->TextButton({pageGo(p);bookmarks=false}){Text("Bookmark · ${p+1}")}}
            doc.marks.filter{it.kind=="note"}.forEach{m->Row(verticalAlignment=Alignment.CenterVertically){TextButton({pageGo(m.page);bookmarks=false},Modifier.weight(1f)){Text("${m.page+1} · ${m.note}")};IconButton({update{d->d.copy(marks=d.marks-m)}}){Icon(Icons.Filled.Delete,"Delete note")}}}
        }
    },confirmButton={TextButton({bookmarks=false}){Text("Close")}})
    if(search)AlertDialog(onDismissRequest={searchJob?.cancel();search=false},title={Text("Search document")},text={
        Column{
            OutlinedTextField(query,{query=it},singleLine=true,label={Text("Find text")},trailingIcon={IconButton({runSearch()}){Icon(Icons.Filled.Search,"Run search")}})
            Button({runSearch()},enabled=query.isNotBlank(),modifier=Modifier.fillMaxWidth()){Text("Search")}
            Hint(searchProgress);Column(Modifier.heightIn(max=300.dp).verticalScroll(rememberScrollState())){
                hits.forEach{(p,excerpt)->TextButton({searchJob?.cancel();pageGo(p);search=false}){Text("${p+1} · $excerpt")}}
            }
        }
    },confirmButton={TextButton({searchJob?.cancel();search=false}){Text("Close")}})
    showText?.let{TextResult(it){showText=null}}
    error?.let{AlertDialog(onDismissRequest={error=null},title={Text("Couldn't read document")},text={Text(it)},confirmButton={TextButton({error=null}){Text("OK")}})}
}
