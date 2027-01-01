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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import kotlin.math.*
private val c @Composable get()=MaterialTheme.colorScheme
private fun copyText(ctx:Context,text:String){(ctx.getSystemService(Context.CLIPBOARD_SERVICE)as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Extracted text",text));Toast.makeText(ctx,"Copied",Toast.LENGTH_SHORT).show()}
@Composable private fun ActionPill(label:String,icon:androidx.compose.ui.graphics.vector.ImageVector,click:()->Unit,
    active:Boolean=false,enabled:Boolean=true,modifier:Modifier=Modifier){
    Surface(onClick=click,enabled=enabled,modifier=modifier.heightIn(min=52.dp),shape=RoundedCornerShape(18.dp),
        color=if(!enabled)c.surfaceContainerHigh else if(active)c.primary else c.secondaryContainer,
        contentColor=if(!enabled)c.onSurfaceVariant.copy(alpha=.58f)else if(active)c.onPrimary else c.onSecondaryContainer){
        Column(Modifier.fillMaxWidth().padding(horizontal=3.dp,vertical=6.dp),horizontalAlignment=Alignment.CenterHorizontally,
            verticalArrangement=Arrangement.Center){
            Icon(icon,null,Modifier.size(18.dp));Spacer(Modifier.height(3.dp))
            Text(label,fontWeight=FontWeight.Bold,fontSize=12.sp,textAlign=TextAlign.Center,lineHeight=14.sp)
        }
    }
}
@Composable private fun TextResult(text:String,close:()->Unit){
    val ctx=LocalContext.current
    FluxDialog(onDismissRequest=close,title={Text("Extracted text")},text={Box(Modifier.heightIn(max=360.dp).verticalScroll(rememberScrollState())){SelectionContainer{Text(text.ifBlank{"No readable text found. Check the image quality and OCR language."})}}},
        confirmButton={Button({copyText(ctx,text)},enabled=text.isNotBlank()){Text("Copy")}},dismissButton={TextButton(close){Text("Close")}})
}
@Composable fun ScanEditor(pages:MutableList<ScanPage>,back:()->Unit,add:()->Unit,photos:()->Unit,busy:Boolean,save:(String,ScanOptions)->Unit){
    val scope=rememberCoroutineScope()
    val ctx=LocalContext.current
    var page by rememberSaveable{mutableIntStateOf(0)}
    var processing by remember{mutableStateOf(false)}
    var title by rememberSaveable{mutableStateOf("Scan "+java.text.SimpleDateFormat("yyyy-MM-dd HH-mm",java.util.Locale.US).format(java.util.Date()))}
    var saving by remember{mutableStateOf(false)}
    var confirmDelete by remember{mutableStateOf(false)}
    var result by remember{mutableStateOf<String?>(null)}
    var error by remember{mutableStateOf<String?>(null)}
    var crop by remember{mutableStateOf<List<Float>?>(null)}
    var paper by rememberSaveable{mutableStateOf(ScanPaper.A4)}
    var searchable by rememberSaveable{mutableStateOf(true)}
    var language by rememberSaveable{mutableStateOf(ScanLanguage.MIXED)}
    var chooseOcr by remember{mutableStateOf(false)}
    val selected=pages.getOrNull(page)
    val b=selected?.current
    LaunchedEffect(pages.size){page=page.coerceIn(0,max(0,pages.lastIndex))}
    fun work(block:suspend ()->Unit){scope.launch{processing=true;try{block()}catch(e:CancellationException){throw e}catch(e:Exception){error=e.message?:"Scan edit failed"}finally{processing=false}}}
    fun edit(transform:(Bitmap)->Bitmap){
        val old=selected?:return;val idx=page
        work{
            val updated=withContext(Dispatchers.Default){val source=transform(old.source);ScanPage(source,filter(source,old.filter),old.filter)}
            if(pages.getOrNull(idx)===old)pages[idx]=updated
        }
    }
    BackHandler{if(!busy&&!processing){if(crop!=null)crop=null else back()}}
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal=14.dp)){
        Header("Scan preview",{if(!busy&&!processing)back()}){
            FilledTonalIconButton({saving=true},enabled=pages.isNotEmpty()&&!processing&&!busy&&crop==null){Icon(Icons.Filled.Check,"Save PDF")}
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
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                ActionPill("Auto crop",Icons.Filled.CropFree,{crop=autoQuad(selected!!.source)},enabled=!processing&&!busy,modifier=Modifier.weight(1f))
                ActionPill("Crop",Icons.Filled.Crop,{crop=listOf(0f,0f,1f,0f,1f,1f,0f,1f)},enabled=!processing&&!busy,modifier=Modifier.weight(1f))
                ActionPill("Rotate",Icons.Filled.RotateRight,{edit(::rotate)},enabled=!processing&&!busy,modifier=Modifier.weight(1f))
                ActionPill("OCR",Icons.Filled.TextFields,{chooseOcr=true},enabled=!processing&&!busy,modifier=Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                listOf("Original","Gray","B&W","Enhance").forEachIndexed{i,label->
                    ActionPill(label,when(i){0->Icons.Filled.Image;1->Icons.Filled.FilterBAndW;2->Icons.Filled.Contrast;else->Icons.Filled.AutoFixHigh},{
                        val idx=page;val old=selected!!
                        work{val filtered=withContext(Dispatchers.Default){filter(old.source,i)};if(pages.getOrNull(idx)===old)pages[idx]=old.copy(current=filtered,filter=i)}
                    },active=(selected?.filter?:0)==i,enabled=!processing&&!busy,modifier=Modifier.weight(1f))
                }
            }
        }
        if(pages.size>1){
            LazyRow(Modifier.fillMaxWidth().height(56.dp),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                itemsIndexed(pages){index,item->
                    Surface(onClick={if(crop==null&&!busy&&!processing)page=index},shape=RoundedCornerShape(8.dp),color=if(index==page)c.primaryContainer else c.surfaceContainer){
                        Row(Modifier.padding(4.dp),verticalAlignment=Alignment.CenterVertically){
                            Image(item.current.asImageBitmap(),"Jump to scan page ${index+1}",Modifier.height(46.dp).width(36.dp))
                            Text("${index+1}",fontWeight=FontWeight.Bold,modifier=Modifier.padding(horizontal=6.dp))
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
            IconButton({page--},enabled=page>0&&!processing&&!busy&&crop==null){Icon(Icons.Filled.ChevronLeft,"Previous scan page")}
            Text("${page+1} / ${pages.size}",fontWeight=FontWeight.Bold)
            IconButton({page++},enabled=page<pages.lastIndex&&!processing&&!busy&&crop==null){Icon(Icons.Filled.ChevronRight,"Next scan page")}
            Spacer(Modifier.weight(1f))
            IconButton({if(page>0){val v=pages.removeAt(page);pages.add(page-1,v);page--}},enabled=page>0&&!processing&&!busy&&crop==null){Icon(Icons.Filled.ArrowBack,"Move page earlier")}
            IconButton({if(page<pages.lastIndex){val v=pages.removeAt(page);pages.add(page+1,v);page++}},enabled=page<pages.lastIndex&&!processing&&!busy&&crop==null){Icon(Icons.Filled.ArrowForward,"Move page later")}
            IconButton({confirmDelete=true},enabled=!processing&&!busy&&crop==null){Icon(Icons.Filled.Delete,"Remove page")}
        }
        Text(if(pages.size>=10)"10-page limit reached" else "${10-pages.size} more pages can be added",fontSize=12.sp,color=c.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            OutlinedButton(add,Modifier.weight(1f),enabled=pages.size<10&&!processing&&!busy&&crop==null){Icon(Icons.Filled.AddAPhoto,null);Spacer(Modifier.width(6.dp));Text("Scan")}
            OutlinedButton(photos,Modifier.weight(1f),enabled=pages.size<10&&!processing&&!busy&&crop==null){Text("Photos",maxLines=1)}
            Button({saving=true},Modifier.weight(1f),enabled=!processing&&!busy&&crop==null){Text("Save PDF")}
        }
    }
    if(saving)FluxDialog(
        onDismissRequest={saving=false},
        title={Text("Save PDF")},
        text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(7.dp)){
                OutlinedTextField(title,{title=it},label={Text("Name")},singleLine=true)
                Text("Page size",fontWeight=FontWeight.Bold)
                ScanPaper.entries.forEach{item->
                    Row(Modifier.fillMaxWidth().clickable{paper=item},verticalAlignment=Alignment.CenterVertically){
                        RadioButton(selected=paper==item,onClick=null);Spacer(Modifier.width(10.dp));Text(item.label,Modifier.padding(vertical=9.dp))
                    }
                }
                Row(Modifier.fillMaxWidth().clickable{searchable=!searchable},verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){Text("Searchable PDF",fontWeight=FontWeight.Bold);Hint("Add an invisible text layer with local OCR.")}
                    Switch(searchable,{searchable=it})
                }
                if(searchable){
                    Text("OCR language",fontWeight=FontWeight.Bold)
                    ScanLanguage.entries.forEach{item->
                        Row(Modifier.fillMaxWidth().clickable{language=item},verticalAlignment=Alignment.CenterVertically){
                            RadioButton(selected=language==item,onClick=null);Spacer(Modifier.width(10.dp));Text(item.label,Modifier.padding(vertical=9.dp))
                        }
                    }
                }
                Hint("Original scans stay on-device. A4 fits the whole page without stretching or cropping.")
            }
        },
        confirmButton={Button({saving=false;save(title.trim(),ScanOptions(paper,searchable,language))},enabled=title.isNotBlank()){Text("Save")}},
        dismissButton={TextButton({saving=false}){Text("Cancel")}}
    )
    if(chooseOcr)FluxDialog(
        onDismissRequest={chooseOcr=false},title={Text("OCR language")},
        text={
            Column{
                ScanLanguage.entries.forEach{item->
                    Row(Modifier.fillMaxWidth().clickable{language=item},verticalAlignment=Alignment.CenterVertically){
                        RadioButton(selected=language==item,onClick=null);Spacer(Modifier.width(10.dp));Text(item.label,Modifier.padding(vertical=9.dp))
                    }
                }
                Hint("Recognize printed text offline. Arabic and English language models are built in.")
            }
        },
        confirmButton={Button({chooseOcr=false;val current=b;if(current!=null)work{result=recognizeScan(ctx,current,language)}}){Text("Recognize")}},
        dismissButton={TextButton({chooseOcr=false}){Text("Cancel")}}
    )
    if(confirmDelete)FluxDialog(onDismissRequest={confirmDelete=false},title={Text("Remove this page?")},confirmButton={Button({pages.removeAt(page);page=page.coerceAtMost(max(0,pages.lastIndex));confirmDelete=false;if(pages.isEmpty())back()}){Text("Remove")}},dismissButton={TextButton({confirmDelete=false}){Text("Cancel")}})
    result?.let{TextResult(it){result=null}}
    error?.let{FluxDialog(onDismissRequest={error=null},title={Text("Unable to edit page")},text={Text(it)},confirmButton={Button({error=null}){Text("OK")}})}
}
private fun description(i:Int)="Scan page ${i+1}"
