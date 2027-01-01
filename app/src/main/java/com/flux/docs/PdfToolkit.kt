package com.flux.docs

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceGray
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionGoTo
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.IdentityHashMap
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

internal enum class PdfOperation(val label:String,val description:String) {
    Merge("Merge","Combine PDFs in the chosen order"),
    Split("Split","Create separate PDFs in groups of pages"),
    Compress("Compress","Reduce image size while keeping PDF text"),
    Reorder("Reorder","Change the order of every page"),
    Rotate("Rotate","Rotate all or selected pages"),
    Extract("Extract","Copy selected pages to a new PDF")
}

internal const val TOOL_PAGE_LIMIT=1000
internal const val TOOL_SPLIT_LIMIT=100
internal const val TOOL_DOCUMENT_LIMIT=20
internal const val TOOL_BYTE_LIMIT=300L*1024*1024

/** Parse 1-based page numbers and inclusive ranges in the exact order entered. */
internal fun parsePdfPages(input:String,count:Int):List<Int>{
    require(count in 1..TOOL_PAGE_LIMIT){"PDF must contain 1–$TOOL_PAGE_LIMIT pages"}
    if(input.isBlank()||input.trim().equals("all",true))return (0 until count).toList()
    require(input.length<=10000){"Page selection is too long"}
    val selection=ArrayList<Int>()
    for(token in input.split(',')){
        val parts=token.trim().split('-')
        require(parts.size in 1..2&&parts.all{it.trim().matches(Regex("[0-9]+"))}){"Use page numbers or ranges, e.g. 1-3, 5"}
        val first=parts.first().trim().toIntOrNull()
        val last=parts.last().trim().toIntOrNull()
        require(first!=null&&last!=null&&first in 1..count&&last in 1..count){"Choose pages from 1 to $count"}
        val range=if(first<=last)first..last else first downTo last
        for(p in range){
            require(p-1 !in selection){"Page $p is listed more than once"}
            selection.add(p-1)
        }
    }
    return selection
}

internal fun requireFullPageOrder(sequence:List<Int>,count:Int){
    require(sequence.size==count&&sequence.toSet()==(0 until count).toSet()){"List every page exactly once. Use Extract for only some pages."}
}

internal fun splitPdfPages(count:Int,group:Int):List<List<Int>>{
    require(count in 1..TOOL_PAGE_LIMIT)
    require(group in 1..count){"Enter 1 to $count pages per PDF"}
    val parts=(0 until count).toList().chunked(group)
    require(parts.size<=TOOL_SPLIT_LIMIT){"Limit to $TOOL_SPLIT_LIMIT new files. Increase pages per PDF."}
    require(parts.size>1){"Choose a smaller group to create more than one PDF."}
    return parts
}

internal fun rotateMarkPoints(points:List<Float>,degrees:Int):List<Float> =
    points.chunked(2).flatMap{pair->if(pair.size!=2)pair else {
        val (x,y)=pair
        when((degrees%360+360)%360){
            90->listOf(1f-y,x)
            180->listOf(1f-x,1f-y)
            270->listOf(y,1f-x)
            else->pair
        }
    }}

private data class SourcePage(val doc:Doc,val index:Int,val rotate:Int=0)
private data class ToolkitResult(val documents:List<Doc>,val message:String)
private fun toolkitMemory(context:Context)=MemoryUsageSetting.setupMixed(12L*1024*1024,TOOL_BYTE_LIMIT).setTempDir(context.cacheDir)

/** Preserve app-side notes, highlights, bookmarks and OCR in the derived copy. */
private fun derivedDoc(name:String,pages:List<SourcePage>)=Doc(
    id=UUID.randomUUID().toString(),title=name,type="pdf",
    bookmarks=pages.mapIndexedNotNull{i,p->i.takeIf{p.index in p.doc.bookmarks}},
    marks=pages.flatMapIndexed{i,p->p.doc.marks.filter{it.page==p.index}.map{
        it.copy(page=i,points=rotateMarkPoints(it.points,p.rotate))
    }},
    extracted=pages.mapIndexedNotNull{i,p->p.doc.extracted[p.index]?.let{i to it}}.toMap()
)

private fun canOperate(input:PDDocument){
    require(!input.isEncrypted){"Password-protected PDFs are not supported by these tools."}
    require(input.numberOfPages in 1..TOOL_PAGE_LIMIT){"PDF must have 1–$TOOL_PAGE_LIMIT pages."}
}

private fun materializeInherited(page:PDPage){
    // Removing/reparenting a page otherwise loses inheritable resources and page geometry.
    page.resources=page.resources
    page.mediaBox=page.mediaBox
    page.cropBox=page.cropBox
    page.rotation=page.rotation
}

private fun importToolkitPage(target:PDDocument,source:PDPage){
    val page=target.importPage(source)
    // PDFBox importPage retains rotation/crop/media but not inherited resources.
    page.resources=source.resources
    page.bleedBox=source.bleedBox
    page.trimBox=source.trimBox
    page.artBox=source.artBox
    // Links to discarded pages can pull an entire source page tree into the copy.
    // Internal links are not guaranteed after extraction or splitting.
    page.annotations.forEach{annotation->
        if(annotation is PDAnnotationLink){
            val dest=annotation.destination ?: (annotation.action as? PDActionGoTo)?.destination
            (dest as? PDPageDestination)?.page=null
        }
        annotation.page=null
    }
}

/** JPEG re-encoding only for eligible opaque RGB/gray images; nothing rasterizes page content. */
private suspend fun compressPdfImages(document:PDDocument,quality:Float,maxSide:Int){
    val seen=java.util.Collections.newSetFromMap(IdentityHashMap<Any,Boolean>())
    val replacements=IdentityHashMap<COSStream,PDImageXObject>()
    suspend fun visit(resources:PDResources?,depth:Int){
        if(resources==null||depth>24||!seen.add(resources.cosObject))return
        for(name in resources.xObjectNames.toList()){
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            when(val obj=runCatching{resources.getXObject(name)}.getOrNull()){
                is PDFormXObject->visit(obj.resources,depth+1)
                is PDImageXObject->{
                    val existing=replacements[obj.cosObject]
                    if(existing!=null){resources.put(name,existing);continue}
                    if(!seen.add(obj.cosObject))continue
                    val old=obj.cosObject
                    if(obj.isStencil||obj.bitsPerComponent!=8||old.containsKey(COSName.SMASK)||
                        old.containsKey(COSName.MASK)||old.containsKey(COSName.getPDFName("SMaskInData"))||
                        obj.width<256||obj.height<256||old.length<8192||
                        obj.width.toLong()*obj.height.toLong()>80_000_000L)continue
                    val color=runCatching{obj.colorSpace}.getOrNull()
                    if(color !is PDDeviceRGB && color !is PDDeviceGray)continue
                    var decoded:Bitmap?=null
                    var resized:Bitmap?=null
                    try{
                        val sampling=ceil(max(obj.width,obj.height)/maxSide.toDouble()).toInt().coerceAtLeast(1)
                        val image=obj.getImage(null,sampling) ?: continue
                        decoded=image
                        val factor=(maxSide.toFloat()/max(image.width,image.height)).coerceAtMost(1f)
                        val bitmap=if(factor<1f)Bitmap.createScaledBitmap(image,(image.width*factor).roundToInt().coerceAtLeast(1),(image.height*factor).roundToInt().coerceAtLeast(1),true) else image
                        resized=bitmap
                        bitmap.setHasAlpha(false)
                        val compressed=JPEGFactory.createFromImage(document,bitmap,quality)
                        if(compressed.cosObject.length+256<old.length){
                            replacements[old]=compressed
                            resources.put(name,compressed)
                        }
                    }catch(e:CancellationException){throw e}catch(_:Exception){
                        // An unsupported image format is left intact.
                    }finally{
                        if(resized!=null&&resized!==decoded)resized.recycle()
                        decoded?.recycle()
                    }
                }
            }
        }
    }
    for(page in document.pages)visit(page.resources,0)
}

private suspend fun runPdfToolkit(
    store:DocumentStore,operation:PdfOperation,sourceDocs:List<Doc>,
    name:String,selection:String,groupSize:String,angle:Int,compression:Int
):ToolkitResult=withContext(Dispatchers.IO){
    PDFBoxResourceLoader.init(store.context.applicationContext)
    require(sourceDocs.isNotEmpty()){"Choose a PDF"}
    require(sourceDocs.all{it.type=="pdf"&&(it.externalPath==null||(it.available&&canIndexDevice(store.context)))}){"A selected PDF is unavailable"}
    val paths=sourceDocs.map{store.file(it)}
    require(paths.all{it.isFile&&it.canRead()}){"A selected PDF cannot be opened"}
    require(paths.sumOf{it.length()}<=TOOL_BYTE_LIMIT){"Select no more than 300 MB of PDFs at a time"}
    val outputs=mutableListOf<Doc>()
    val written=mutableListOf<File>()
    var writtenBytes=0L
    fun output(doc:Doc,pdf:PDDocument):Long{
        require(pdf.numberOfPages>0){"Output must contain at least one page"}
        val file=store.file(doc)
        written+=file
        pdf.save(file)
        val length=file.length()
        require(length>0&&pdfCount(file)==pdf.numberOfPages){"Could not verify the generated PDF"}
        writtenBytes+=length
        require(writtenBytes<=TOOL_BYTE_LIMIT){"Generated files exceed 300 MB. Try a smaller selection."}
        outputs+=doc
        return length
    }
    var message=""
    try{
        if(operation==PdfOperation.Merge){
            require(paths.size in 2..TOOL_DOCUMENT_LIMIT){"Select 2–$TOOL_DOCUMENT_LIMIT PDFs"}
            PDDocument(toolkitMemory(store.context)).use{target->
                val merger=PDFMergerUtility()
                val pages=mutableListOf<SourcePage>()
                paths.forEachIndexed{i,file->
                    coroutineContext.ensureActive()
                    PDDocument.load(file,toolkitMemory(store.context)).use{src->
                        canOperate(src)
                        require(pages.size+src.numberOfPages<=TOOL_PAGE_LIMIT){"Merged PDF may contain up to $TOOL_PAGE_LIMIT pages"}
                        merger.appendDocument(target,src)
                        pages+=(0 until src.numberOfPages).map{SourcePage(sourceDocs[i],it)}
                    }
                }
                output(derivedDoc(name,pages),target)
            }
        }else{
            val source=sourceDocs.single()
            val path=paths.single()
            PDDocument.load(path,toolkitMemory(store.context)).use{pdf->
                canOperate(pdf)
                val count=pdf.numberOfPages
                val all=(0 until count).toList()
                when(operation){
                    PdfOperation.Split,PdfOperation.Extract->{
                        val groups=if(operation==PdfOperation.Split)splitPdfPages(count,groupSize.toIntOrNull()?:0)else listOf(parsePdfPages(selection,count))
                        groups.forEachIndexed{i,indices->
                            coroutineContext.ensureActive()
                            // Use a separately loaded source for each group; importPage's link cleanup
                            // may alter annotation dictionaries in its in-memory source.
                            PDDocument.load(path,toolkitMemory(store.context)).use{partSource->
                                PDDocument(toolkitMemory(store.context)).use{target->
                                    target.version=partSource.version
                                    indices.forEach{page->coroutineContext.ensureActive();importToolkitPage(target,partSource.getPage(page))}
                                    val title=if(groups.size==1)name else "$name ${i+1}"
                                    output(derivedDoc(title,indices.map{SourcePage(source,it)}),target)
                                }
                            }
                        }
                    }
                    PdfOperation.Reorder->{
                        val sequence=parsePdfPages(selection,count)
                        requireFullPageOrder(sequence,count)
                        val originals=all.map{pdf.getPage(it).also(::materializeInherited)}
                        originals.forEach{pdf.removePage(it)}
                        sequence.forEach{page->pdf.addPage(originals[page])}
                        output(derivedDoc(name,sequence.map{SourcePage(source,it)}),pdf)
                    }
                    PdfOperation.Rotate->{
                        require(angle in listOf(90,180,270))
                        val selected=parsePdfPages(selection,count).toSet()
                        selected.forEach{val p=pdf.getPage(it);p.rotation=(p.rotation+angle)%360}
                        output(derivedDoc(name,all.map{SourcePage(source,it,if(it in selected)angle else 0)}),pdf)
                    }
                    PdfOperation.Compress->{
                        val quality=listOf(.88f,.7f,.48f)[compression.coerceIn(0,2)]
                        val maxSide=listOf(2400,1600,1100)[compression.coerceIn(0,2)]
                        compressPdfImages(pdf,quality,maxSide)
                        val before=path.length()
                        val after=output(derivedDoc(name,all.map{SourcePage(source,it)}),pdf)
                        require(after<before){"No smaller version could be created. The original is already optimized for these settings."}
                        message="Saved ${formatPdfBytes(before-after)} (${((before-after)*100/before).toInt()}% smaller)."
                    }
                    else->error("Choose an operation")
                }
            }
        }
        coroutineContext.ensureActive()
        ToolkitResult(outputs,if(message.isNotBlank())message else if(outputs.size==1)"Created a new PDF. Originals are unchanged." else "Created ${outputs.size} PDFs. Original is unchanged.")
    }catch(e:Throwable){
        written.forEach{it.delete()}
        throw e
    }
}

private fun formatPdfBytes(size:Long)=when{
    size>=1024*1024->String.format(java.util.Locale.US,"%.1f MB",size/1024.0/1024)
    size>=1024->"${(size+512)/1024} KB"
    else->"$size B"
}

@Composable
fun PdfToolkit(store:DocumentStore,documents:List<Doc>,initialDoc:Doc?,back:()->Unit,open:(Doc)->Unit){
    val colors=MaterialTheme.colorScheme
    val scope=rememberCoroutineScope()
    var operation by remember{mutableStateOf<PdfOperation?>(null)}
    val library=documents.filter{it.type=="pdf"}
    val selected=remember{mutableStateListOf<String>().apply{initialDoc?.takeIf{it.type=="pdf"&&it.id in library.map{d->d.id}}?.let{add(it.id)}}}
    val chosen=selected.mapNotNull{id->library.find{it.id==id}}
    var count by remember{mutableIntStateOf(0)}
    var loadingPages by remember{mutableStateOf(false)}
    var pageError by remember{mutableStateOf<String?>(null)}
    var query by remember{mutableStateOf("")}
    var selection by remember{mutableStateOf("all")}
    var groupSize by remember{mutableStateOf("1")}
    var angle by remember{mutableIntStateOf(90)}
    var compression by remember{mutableIntStateOf(1)}
    var name by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf<String?>(null)}
    var result by remember{mutableStateOf<ToolkitResult?>(null)}

    val single=chosen.singleOrNull()
    val merge=operation==PdfOperation.Merge
    LaunchedEffect(single?.id,single?.externalModified,merge){
        count=0;pageError=null
        if(single!=null&&!merge){
            loadingPages=true
            try{count=withContext(Dispatchers.IO){pdfCount(store.file(single))};require(count in 1..TOOL_PAGE_LIMIT){"PDF must contain 1–$TOOL_PAGE_LIMIT pages."}}
            catch(e:CancellationException){throw e}catch(e:Exception){pageError=e.message?:"Cannot read this PDF"}
            finally{loadingPages=false}
        }
    }

    fun chooseOperation(value:PdfOperation){
        operation=value
        if(value!=PdfOperation.Merge&&selected.size>1){val keep=selected.first();selected.clear();selected.add(keep)}
        selection="all";groupSize="1";angle=90;compression=1
        name=if(value==PdfOperation.Merge)"Merged PDF" else (chosen.firstOrNull()?.title?.take(100)?.plus(" ") ?: "")+value.label.lowercase()
    }
    fun toggle(doc:Doc){
        if(merge){if(doc.id in selected)selected.remove(doc.id) else if(selected.size<TOOL_DOCUMENT_LIMIT)selected.add(doc.id) else error="Select up to $TOOL_DOCUMENT_LIMIT PDFs"}
        else{selected.clear();selected.add(doc.id);selection="all";groupSize="1";name=doc.title.take(100)+" "+(operation?.label?.lowercase()?:"copy")}
    }
    fun goBack(){if(busy)return;if(operation!=null){operation=null;query=""}else back()}
    BackHandler{goBack()}

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal=14.dp)){
        Header(operation?.label?.let{"$it PDF"}?:"PDF toolkit",if(busy)null else ::goBack)
        if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(Modifier.weight(1f).fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(4.dp),contentPadding=PaddingValues(bottom=18.dp)){
            val op=operation
            if(op==null){
                item {
                    Surface(shape=RoundedCornerShape(28.dp),color=colors.primaryContainer){
                        Column(Modifier.fillMaxWidth().padding(20.dp)){
                            Icon(Icons.Filled.PictureAsPdf,null,Modifier.size(36.dp),tint=colors.onPrimaryContainer)
                            Spacer(Modifier.height(8.dp))
                            Text("Make PDFs work for you",fontSize=23.sp,fontWeight=FontWeight.Black,color=colors.onPrimaryContainer)
                            Text("Create new copies without changing your original files.",color=colors.onPrimaryContainer,fontSize=14.sp)
                        }
                    }
                }
                item{Section("PDF tools")}
                itemsIndexed(PdfOperation.entries){i,value->
                    Surface(onClick={chooseOperation(value)},shape=RoundedCornerShape(topStart=if(i==0)24.dp else 5.dp,topEnd=if(i==0)24.dp else 5.dp,bottomStart=if(i==PdfOperation.entries.lastIndex)24.dp else 5.dp,bottomEnd=if(i==PdfOperation.entries.lastIndex)24.dp else 5.dp),color=colors.surfaceContainer){
                        Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=Alignment.CenterVertically){
                            Icon(when(value){PdfOperation.Merge->Icons.Filled.MergeType;PdfOperation.Split->Icons.Filled.CallSplit;PdfOperation.Compress->Icons.Filled.Compress;PdfOperation.Reorder->Icons.Filled.SwapVert;PdfOperation.Rotate->Icons.Filled.RotateRight;PdfOperation.Extract->Icons.Filled.ContentCopy},null,Modifier.size(25.dp),tint=colors.primary)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)){Text(value.label,fontWeight=FontWeight.Bold,fontSize=17.sp);Hint(value.description)}
                            Icon(Icons.Filled.ChevronRight,null)
                        }
                    }
                }
            }else{
                item{Hint("New PDFs are saved to Flux Docs. Original files and their notes remain unchanged. Digital signatures may not remain valid in copies.")}
                item{Section(if(merge)"Choose PDFs" else "Choose a PDF")}
                item{
                    OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),enabled=!busy,singleLine=true,label={Text("Search PDFs")},leadingIcon={Icon(Icons.Filled.Search,null)},shape=RoundedCornerShape(28.dp))
                }
                val available=library.filter{it.title.contains(query.trim(),true)}
                if(available.isEmpty())item{Hint("No matching PDFs. Import one from your library first.")}
                itemsIndexed(available,key={_,d->d.id}){_,d->
                    val active=d.id in selected
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if(active)colors.secondaryContainer else colors.surfaceContainer)
                        .clickable(enabled=!busy){toggle(d)}
                        .semantics{contentDescription="Select PDF ${d.title}";stateDescription=if(active)"Selected"else"Not selected"}
                        .padding(horizontal=10.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
                        Icon(Icons.Filled.PictureAsPdf,null,tint=colors.primary)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)){
                            Text(d.title,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
                            Hint(if(d.externalPath!=null)"PDF · Device" else "PDF · Flux Docs")
                        }
                        if(merge)Checkbox(active,null,enabled=!busy)
                        else RadioButton(active,null,enabled=!busy)
                    }
                }
                if(merge&&chosen.isNotEmpty()){
                    item{Section("Merge order")}
                    itemsIndexed(chosen,key={_,d->"chosen-"+d.id}){i,d->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.surfaceContainerHigh).padding(start=12.dp),verticalAlignment=Alignment.CenterVertically){
                            Text("${i+1}. ${d.title}",Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis)
                            IconButton({val id=selected.removeAt(i);selected.add(i-1,id)},enabled=!busy&&i>0){Icon(Icons.Filled.ArrowUpward,"Move PDF earlier")}
                            IconButton({val id=selected.removeAt(i);selected.add(i+1,id)},enabled=!busy&&i<chosen.lastIndex){Icon(Icons.Filled.ArrowDownward,"Move PDF later")}
                            IconButton({selected.remove(d.id)},enabled=!busy){Icon(Icons.Filled.Close,"Remove PDF")}
                        }
                    }
                }
                if(single!=null&&!merge){
                    item{
                        Spacer(Modifier.height(8.dp))
                        if(loadingPages)LinearProgressIndicator(Modifier.fillMaxWidth())
                        else if(pageError!=null)Hint(pageError!!)
                        else {
                            val sizeLabel=formatPdfBytes(if(single.externalPath!=null)single.externalSize else store.file(single).length())
                            Text("$count pages · $sizeLabel",Modifier.semantics{contentDescription="$count pages, $sizeLabel"},color=colors.onSurfaceVariant,fontSize=14.sp)
                        }
                    }
                    if(op==PdfOperation.Split)item{
                        Section("Pages per PDF")
                        OutlinedTextField(groupSize,{groupSize=it.filter(Char::isDigit).take(4)},Modifier.fillMaxWidth(),enabled=!busy,singleLine=true,label={Text("Pages per PDF")},supportingText={Text("Set 1 for individual pages. Limit: 100 output files.")},shape=RoundedCornerShape(20.dp))
                    }
                    if(op in listOf(PdfOperation.Reorder,PdfOperation.Rotate,PdfOperation.Extract))item{
                        Section(when(op){PdfOperation.Reorder->"New page order";PdfOperation.Rotate->"Pages to rotate";else->"Pages to extract"})
                        OutlinedTextField(selection,{selection=it.take(10000)},Modifier.fillMaxWidth(),enabled=!busy,label={Text("Pages or ranges")},supportingText={Text(when(op){PdfOperation.Reorder->"Enter every page once, e.g. 3,1,2. Reverse with $count-1.";else->"Example: 1-3, 5. Use all for every page."})},shape=RoundedCornerShape(20.dp),maxLines=4)
                        if(op==PdfOperation.Reorder&&count>1){
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                                FilterChip(selection.equals("all",true),{selection="all"},label={Text("Original order")},enabled=!busy)
                                FilterChip(selection=="$count-1",{selection="$count-1"},label={Text("Reverse order")},enabled=!busy)
                            }
                        }
                    }
                    if(op==PdfOperation.Rotate)item{
                        Section("Clockwise rotation")
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                            listOf(90,180,270).forEach{v->FilterChip(angle==v,{angle=v},label={Text("$v°")},enabled=!busy)}
                        }
                    }
                    if(op==PdfOperation.Compress)item{
                        Section("Compression level")
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                            listOf("High quality","Balanced","Small file").forEachIndexed{i,v->FilterChip(compression==i,{compression=i},label={Text(v)},enabled=!busy)}
                        }
                        Hint("Reduces resolution and quality of eligible images. Vector content and selectable text stay intact. Already-optimized files may not shrink.")
                    }
                    if(op==PdfOperation.Extract||op==PdfOperation.Split)item{Hint("Document-wide interactive forms, internal navigation and outlines may not transfer to extracted copies.")}
                }
                item{
                    Section("Output")
                    OutlinedTextField(name,{name=it.take(120)},Modifier.fillMaxWidth(),enabled=!busy,singleLine=true,label={Text("New PDF name")},shape=RoundedCornerShape(20.dp))
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
        operation?.let{op->
            val ready=if(merge)chosen.size>=2 else single!=null&&!loadingPages&&pageError==null&&count>0
            Button({
                val source=chosen.toList()
                val title=name.trim().ifBlank{op.label+" PDF"}
                busy=true
                scope.launch{
                    try{
                        val created=runPdfToolkit(store,op,source,title,selection,groupSize,angle,compression)
                        try{store.addAll(created.documents)}catch(e:Exception){created.documents.forEach{store.file(it).delete()};throw e}
                        result=created
                    }catch(e:CancellationException){throw e}catch(e:Exception){error=e.message?:"Unable to create PDF"}finally{busy=false}
                }
            },enabled=ready&&!busy,modifier=Modifier.fillMaxWidth().height(52.dp)){
                if(busy){CircularProgressIndicator(Modifier.size(20.dp),strokeWidth=2.dp);Spacer(Modifier.width(8.dp));Text("Creating PDF…")}
                else Text(when(op){PdfOperation.Split->"Create PDFs";PdfOperation.Merge->"Create merged PDF";PdfOperation.Rotate->"Create rotated PDF";PdfOperation.Compress->"Create compressed PDF";PdfOperation.Reorder->"Create reordered PDF";PdfOperation.Extract->"Create extracted PDF"},fontWeight=FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
    result?.let{r->AlertDialog(onDismissRequest={result=null},title={Text("PDFs ready")},text={Column{Text(r.message);r.documents.take(4).forEach{Hint(it.title)};if(r.documents.size>4)Hint("And ${r.documents.size-4} more")}},confirmButton={TextButton({result=null;if(r.documents.size==1)open(r.documents.first())else back()}){Text(if(r.documents.size==1)"Open PDF" else "Done")}},dismissButton={if(r.documents.size==1)TextButton({result=null}){Text("Done")}})}
    error?.let{AlertDialog(onDismissRequest={error=null},title={Text("Couldn't complete PDF operation")},text={Text(it)},confirmButton={TextButton({error=null}){Text("OK")}})}
}

/** Map a normalized displayed-page point into the unrotated PDF crop box. */
internal fun pdfMarkPoint(x:Float,y:Float,left:Float,bottom:Float,width:Float,height:Float,rotation:Int):Pair<Float,Float>{
    val (u,v)=when((rotation%360+360)%360){
        90->y to x
        180->(1f-x) to y
        270->(1f-y) to (1f-x)
        else->x to (1f-y)
    }
    return left+u*width to bottom+v*height
}

/** Append vector highlights/signatures without replacing page content or changing page boxes. */
internal fun writeVectorAnnotatedPdf(context:Context,source:File,target:File,marks:List<Mark>){
    require(source.canonicalFile!=target.canonicalFile){"Choose a separate export file"}
    PDFBoxResourceLoader.init(context.applicationContext)
    try{
        PDDocument.load(source,toolkitMemory(context)).use{pdf->
            canOperate(pdf)
            marks.filter{it.kind!="note"&&it.points.size>=4&&it.points.size%2==0&&it.page in 0 until pdf.numberOfPages}.groupBy{it.page}.forEach{(index,pageMarks)->
                val page=pdf.getPage(index)
                val crop=page.cropBox
                val rotated=page.rotation%180!=0
                val displayWidth=if(rotated)crop.height else crop.width
                com.tom_roush.pdfbox.pdmodel.PDPageContentStream(pdf,page,com.tom_roush.pdfbox.pdmodel.PDPageContentStream.AppendMode.APPEND,true,true).use{stream->
                    pageMarks.forEach markLoop@{mark->
                        if(mark.points.any{!it.isFinite()})return@markLoop
                        val highlight=mark.kind=="highlight"
                        stream.saveGraphicsState()
                        stream.setGraphicsStateParameters(com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState().apply{
                            strokingAlphaConstant=if(highlight)100f/255f else 1f
                        })
                        if(highlight)stream.setStrokingColor(255,214,0)else stream.setStrokingColor(30,63,137)
                        stream.setLineWidth(displayWidth*if(highlight).022f else .004f)
                        stream.setLineCapStyle(1)
                        stream.setLineJoinStyle(1)
                        mark.points.chunked(2).forEachIndexed{i,pair->
                            val (x,y)=pdfMarkPoint(pair[0].coerceIn(0f,1f),pair[1].coerceIn(0f,1f),crop.lowerLeftX,crop.lowerLeftY,crop.width,crop.height,page.rotation)
                            if(i==0)stream.moveTo(x,y)else stream.lineTo(x,y)
                        }
                        stream.stroke()
                        stream.restoreGraphicsState()
                    }
                }
            }
            pdf.save(target)
            require(pdfCount(target)==pdf.numberOfPages){"Cannot verify annotated PDF"}
        }
    }catch(e:Throwable){target.delete();throw e}
}
