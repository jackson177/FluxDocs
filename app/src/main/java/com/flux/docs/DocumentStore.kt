package com.flux.docs

import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.compose.runtime.*
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipFile
import org.xmlpull.v1.XmlPullParser
import android.util.Xml
import android.text.Html
import kotlin.math.*

@Serializable data class Mark(val page:Int,val kind:String,val points:List<Float>,val note:String="")
@Serializable data class Doc(val id:String,val title:String,val type:String,val created:Long=System.currentTimeMillis(),
    val favorite:Boolean=false,val position:Int=0,val bookmarks:List<Int> = emptyList(),val marks:List<Mark> = emptyList(),
    val extracted:Map<Int,String> = emptyMap(),val folder:String="",
    val externalPath:String?=null,val externalModified:Long=0L,val externalSize:Long=0L,val available:Boolean=true)
internal const val MAX_IMPORT=150L*1024*1024
internal fun InputStream.copyBounded(out:java.io.OutputStream,limit:Long=MAX_IMPORT){
    val bytes=ByteArray(65536);var total=0L
    while(true){val n=read(bytes);if(n<0)break;total+=n;require(total<=limit){"File is too large"};out.write(bytes,0,n)}
}
class DocumentStore(val context:Context){
    private val root=File(context.filesDir,"documents").apply{mkdirs()}
    private val meta=File(root,"index.json")
    private val json=Json{ignoreUnknownKeys=true}
    val prefs=context.getSharedPreferences("settings",Context.MODE_PRIVATE)
    var list by mutableStateOf(runCatching{json.decodeFromString<List<Doc>>(meta.readText())}.getOrDefault(emptyList()));private set
    fun file(doc:Doc)=doc.externalPath?.let(::File)?:File(root,"${doc.id}.${doc.type}")
    private fun persist(){val tmp=File(root,"index.tmp");tmp.writeText(json.encodeToString(list));check(tmp.renameTo(meta)){"Couldn't save library"}}
    fun update(doc:Doc){list=list.map{if(it.id==doc.id)doc else it};persist()}
    fun add(doc:Doc)=addAll(listOf(doc))
    fun addAll(docs:List<Doc>){
        val previous=list
        require(docs.map{it.id}.distinct().size==docs.size && docs.none{d->previous.any{it.id==d.id}}){"Duplicate library entry"}
        list=docs+previous
        try{persist()}catch(e:Exception){list=previous;throw e}
    }
    fun remove(doc:Doc){
        if(doc.externalPath!=null){
            val hidden=(prefs.getStringSet("hidden_device_docs",emptySet())?:emptySet()).toMutableSet()
            hidden.add(doc.externalPath);prefs.edit().putStringSet("hidden_device_docs",hidden).apply()
            list=list.map{if(it.id==doc.id)it.copy(available=false) else it};persist()
        }else{list=list.filterNot{it.id==doc.id};persist();file(doc).delete()}
    }
    fun restoreHidden(){prefs.edit().remove("hidden_device_docs").apply()}
    internal fun applyDeviceIndex(found:List<DeviceFile>){
        val hidden=prefs.getStringSet("hidden_device_docs",emptySet())?:emptySet()
        val fresh=found.filter{it.path !in hidden}.associateBy{it.path}
        val existing=list.mapNotNull{d->d.externalPath?.let{it to d}}.toMap()
        val device=fresh.values.map{f->
            val old=existing[f.path]
            if(old!=null&&old.externalModified==f.modified&&old.externalSize==f.size)
                old.copy(available=true)
            else Doc(id=deviceId(f.path),title=f.title,type=f.type,created=f.modified.takeIf{it>0}?:System.currentTimeMillis(),
                favorite=old?.favorite?:false,folder=old?.folder?:f.folder,externalPath=f.path,externalModified=f.modified,externalSize=f.size)
        }
        val unavailable=existing.filterKeys{it !in fresh}.values.map{it.copy(available=false)}
        val merged=(list.filter{it.externalPath==null}+device+unavailable).sortedByDescending{it.created}
        if(merged!=list){list=merged;persist()}
    }
    suspend fun import(uri:Uri):Doc=withContext(Dispatchers.IO){
        val cr=context.contentResolver
        val name=cr.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use{if(it.moveToFirst())it.getString(0) else null} ?: "Document"
        val mime=cr.getType(uri)
        val type=docExtension(name)?:documentMime.entries.firstOrNull{it.value==mime}?.key?:error("Choose a supported PDF, EPUB or Office document")
        val doc=Doc(UUID.randomUUID().toString(),name.substringBeforeLast(".").ifBlank{"Document"},type)
        val target=file(doc)
        try {
            cr.openInputStream(uri)?.use{input->target.outputStream().use{input.copyBounded(it)}} ?: error("Couldn't open file")
            when(type){
                "pdf"->pdfCount(target)
                "epub"->require(epubChapters(target).isNotEmpty()){"No readable EPUB chapters"}
                else->require(target.length()>0){"Empty Office file"}
            }
            doc
        }catch(e:Exception){target.delete();throw e}
    }
    suspend fun scan(pages:List<Bitmap>,name:String,options:ScanOptions):Doc=withContext(Dispatchers.IO){
        require(pages.isNotEmpty());val doc=Doc(UUID.randomUUID().toString(),name.trim().ifBlank{"Scan"}, "pdf")
        try{val texts=writeScanPdf(context,file(doc),pages,options);doc.copy(extracted=texts)}catch(e:Exception){file(doc).delete();throw e}
    }
    fun share(doc:Doc,source:File=file(doc)){
        val dir=File(context.cacheDir,"exports").apply{mkdirs()}
        val name=doc.title.replace(Regex("[^\\p{L}\\p{N} ._-]"),"_").take(80).ifBlank{"Document"}
        val output=File(dir,"$name.${doc.type}")
        source.copyTo(output,overwrite=true)
        val uri=FileProvider.getUriForFile(context,context.packageName+".files",output)
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(mimeForDoc(doc.type))
            .putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),"Share document"))
    }
    suspend fun export(doc:Doc,uri:Uri,flatten:Boolean)=withContext(Dispatchers.IO){
        val annotate=flatten&&doc.type=="pdf"&&doc.marks.any{it.kind!="note"}
        val temp=if(annotate||doc.externalPath!=null)File.createTempFile("export-",".${doc.type}",context.cacheDir)else null
        try{
            if(temp!=null&&annotate){
                writeVectorAnnotatedPdf(context,file(doc),temp,doc.marks)
            }else if(temp!=null)file(doc).copyTo(temp,overwrite=true)
            context.contentResolver.openOutputStream(uri,"wt")?.use{out->(temp?:file(doc)).inputStream().use{it.copyTo(out)}} ?: error("Couldn't write file")
        }finally{temp?.delete()}
    }
}
internal fun pdfCount(file:File):Int=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY).let{fd->try{PdfRenderer(fd).use{it.pageCount}}catch(e:Exception){runCatching{fd.close()};throw e}}
internal fun <T> withPdf(file:File,operation:(PdfRenderer)->T):T{
    val fd=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY)
    return try{PdfRenderer(fd).use(operation)}catch(e:Exception){runCatching{fd.close()};throw e}
}
internal fun renderPdf(file:File,index:Int,maxSize:Int=1800):Bitmap=withPdf(file){renderer->
    renderer.openPage(index).use{p->
        val scale=min(maxSize.toFloat()/max(p.width,p.height),3f)
        Bitmap.createBitmap(max(1,(p.width*scale).toInt()),max(1,(p.height*scale).toInt()),Bitmap.Config.ARGB_8888).apply{
            eraseColor(Color.WHITE);p.render(this,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        }
    }
}
internal fun writePdf(file:File,pages:Sequence<Bitmap>){
    val pdf=PdfDocument()
    try{
        pages.forEachIndexed{i,b->
            val max=842f;val scale=min(max/b.width,max/b.height)
            val w=(b.width*scale).roundToInt().coerceAtLeast(1);val h=(b.height*scale).roundToInt().coerceAtLeast(1)
            val p=pdf.startPage(PdfDocument.PageInfo.Builder(w,h,i+1).create())
            p.canvas.drawColor(Color.WHITE);p.canvas.drawBitmap(b,null,Rect(0,0,w,h),Paint(Paint.FILTER_BITMAP_FLAG));pdf.finishPage(p)
        };file.outputStream().use{pdf.writeTo(it)}
    }finally{pdf.close()}
}
internal fun decodePhoto(context:Context,uri:Uri):Bitmap {
    if(Build.VERSION.SDK_INT>=28){
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver,uri)){decoder,info,_->
            decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
            val w=info.size.width;val h=info.size.height;val ratio=min(1f,1800f/max(w,h))
            decoder.setTargetSize(max(1,(w*ratio).toInt()),max(1,(h*ratio).toInt()))
        }
    }
    val cr=context.contentResolver;val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
    cr.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,bounds)}
    val sample=ceil(max(bounds.outWidth,bounds.outHeight)/1800f).toInt().coerceAtLeast(1)
    return cr.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply{inSampleSize=sample})}?:error("Invalid image")
}
internal fun rotate(b:Bitmap):Bitmap=Bitmap.createBitmap(b,0,0,b.width,b.height,Matrix().apply{postRotate(90f)},true)
internal fun filter(b:Bitmap,mode:Int):Bitmap{
    if(mode==0)return b
    val out=Bitmap.createBitmap(b.width,b.height,Bitmap.Config.ARGB_8888)
    val cm=ColorMatrix().apply{setSaturation(if(mode==3)1f else 0f)}
    if(mode>=2){val contrast=if(mode==2)2.6f else 1.2f;val shift=128f*(1f-contrast)+if(mode==3)12f else 5f
        cm.postConcat(ColorMatrix(floatArrayOf(contrast,0f,0f,0f,shift,0f,contrast,0f,0f,shift,0f,0f,contrast,0f,shift,0f,0f,0f,1f,0f)))}
    Canvas(out).drawBitmap(b,0f,0f,Paint(Paint.FILTER_BITMAP_FLAG).apply{colorFilter=ColorMatrixColorFilter(cm)})
    if(mode==2){val row=IntArray(out.width);for(y in 0 until out.height){out.getPixels(row,0,out.width,0,y,out.width,1);for(x in row.indices)row[x]=if(Color.red(row[x])>=128)Color.WHITE else Color.BLACK;out.setPixels(row,0,out.width,0,y,out.width,1)}}
    return out
}
internal fun cropQuad(b:Bitmap,points:List<Float>):Bitmap{
    require(points.size==8&&points.all{it in 0f..1f})
    require(validQuad(points)){"Crop corners must form a non-crossing quadrilateral"}
    val src=FloatArray(8){i->points[i]*(if(i%2==0)b.width else b.height)}
    fun dist(a:Int,z:Int)=hypot(src[a*2]-src[z*2],src[a*2+1]-src[z*2+1])
    val w=max(dist(0,1),dist(3,2)).roundToInt().coerceIn(1,2600)
    val h=max(dist(0,3),dist(1,2)).roundToInt().coerceIn(1,2600)
    val m=Matrix();require(m.setPolyToPoly(src,0,floatArrayOf(0f,0f,w.toFloat(),0f,w.toFloat(),h.toFloat(),0f,h.toFloat()),0,4)){"Invalid crop corners"}
    return Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).apply{eraseColor(Color.WHITE);Canvas(this).drawBitmap(b,m,Paint(Paint.FILTER_BITMAP_FLAG))}
}
// Bright page detection is a local fallback for imported photographs; the camera scanner uses ML-based detection.
internal fun autoQuad(b:Bitmap):List<Float>{
    val s=Bitmap.createScaledBitmap(b,128,128,true);val corners=FloatArray(8);val scores=floatArrayOf(Float.POSITIVE_INFINITY,Float.NEGATIVE_INFINITY,Float.NEGATIVE_INFINITY,Float.POSITIVE_INFINITY)
    var n=0;for(y in 3..124)for(x in 3..124){val p=s.getPixel(x,y);if(min(Color.red(p),min(Color.green(p),Color.blue(p)))<178)continue;n++
        val v=floatArrayOf((x+y).toFloat(),(x-y).toFloat(),(x+y).toFloat(),(x-y).toFloat())
        for(i in 0..3){if((i in listOf(0,3)&&v[i]<scores[i])||(i in listOf(1,2)&&v[i]>scores[i])){scores[i]=v[i];corners[2*i]=x/127f;corners[2*i+1]=y/127f}}
    }
    if(n<1000||n>15000||abs(corners[0]-corners[2])<.2f||abs(corners[1]-corners[7])<.2f)return listOf(0f,0f,1f,0f,1f,1f,0f,1f)
    return corners.toList()
}
internal suspend fun extractPage(context:Context,file:File,index:Int):String=withContext(Dispatchers.IO){
    val embedded=if(Build.VERSION.SDK_INT>=35)runCatching{withPdf(file){r->r.openPage(index).use{p->p.textContents.joinToString("\n"){it.text}}}}.getOrDefault("")else ""
    if(embedded.isNotBlank())embedded else {
        val vectorText=runCatching{
            com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(context.applicationContext)
            com.tom_roush.pdfbox.pdmodel.PDDocument.load(file,
                com.tom_roush.pdfbox.io.MemoryUsageSetting.setupMixed(16L*1024*1024).setTempDir(context.cacheDir)).use { pdf ->
                com.tom_roush.pdfbox.text.PDFTextStripper().apply{startPage=index+1;endPage=index+1}.getText(pdf).trim()
            }
        }.getOrDefault("")
        if(vectorText.isNotBlank())vectorText else recognizeScan(context,renderPdf(file,index,1800))
    }
}
internal fun drawMarks(bitmap:Bitmap,marks:List<Mark>){
    val canvas=Canvas(bitmap);for(m in marks){if(m.points.size<4)continue
        val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{strokeWidth=if(m.kind=="highlight")bitmap.width*.022f else bitmap.width*.004f; color=if(m.kind=="highlight")Color.argb(100,255,214,0)else Color.rgb(30,63,137);strokeCap=Paint.Cap.ROUND;strokeJoin=Paint.Join.ROUND;style=Paint.Style.STROKE}
        val path=Path().apply{moveTo(m.points[0]*bitmap.width,m.points[1]*bitmap.height);for(i in 2 until m.points.size step 2)lineTo(m.points[i]*bitmap.width,m.points[i+1]*bitmap.height)}
        canvas.drawPath(path,paint)
    }
}
data class Chapter(val title:String,val text:String)
internal fun epubChapters(file:File):List<Chapter>{
    ZipFile(file).use{zip->
        fun xml(path:String,consume:(XmlPullParser)->Unit){
            val entry=zip.getEntry(path)?:error("Missing EPUB package")
            require(entry.size in 0..2_000_000){"EPUB package too large"}
            zip.getInputStream(entry).use{input->val p=Xml.newPullParser();p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES,true);p.setInput(input,null)
                while(p.eventType!=XmlPullParser.END_DOCUMENT){if(p.eventType==XmlPullParser.START_TAG)consume(p);p.next()}}
        }
        var opf="";xml("META-INF/container.xml"){if(it.name=="rootfile"&&opf.isBlank())opf=it.getAttributeValue(null,"full-path")?:""}
        require(opf.isNotBlank()){"Invalid EPUB"}
        val manifest=mutableMapOf<String,String>();val order=mutableListOf<String>()
        xml(opf){p->if(p.name=="item"){val id=p.getAttributeValue(null,"id");val href=p.getAttributeValue(null,"href");if(id!=null&&href!=null)manifest[id]=href}
            if(p.name=="itemref")p.getAttributeValue(null,"idref")?.let{order+=it}}
        val base=java.net.URI("file:/"+opf.replace(" ","%20"));var total=0L
        return order.take(500).mapNotNull{id->
            val href=manifest[id]?:return@mapNotNull null
            val path=base.resolve(href.replace(" ","%20")).normalize().path.removePrefix("/")
            val e=zip.getEntry(path)?:return@mapNotNull null
            if(e.size !in 0..4_000_000)return@mapNotNull null
            total+=e.size;require(total<40_000_000){"EPUB text too large"}
            val html=zip.getInputStream(e).use{input->java.io.ByteArrayOutputStream().use{out->input.copyBounded(out,4_000_000);out.toString("UTF-8")}}
            val cleaned=html.replace(Regex("(?is)<(script|style|head)[^>]*>.*?</\\1>"),"")
            val text=Html.fromHtml(cleaned,Html.FROM_HTML_MODE_LEGACY).toString().trim()
            if(text.isBlank())null else Chapter(text.lineSequence().first().take(80),text)
        }
    }
}
