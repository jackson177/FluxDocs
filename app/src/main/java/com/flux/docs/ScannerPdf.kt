package com.flux.docs

import android.content.Context
import android.graphics.Bitmap
import com.googlecode.leptonica.android.ReadFile
import com.googlecode.tesseract.android.TessBaseAPI
import com.googlecode.tesseract.android.TessPdfRenderer
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min

// Carry the unfiltered image with its filtered result so page moves/deletes never corrupt
// the mapping. A crop or rotation updates the source geometry and reapplies its filter.
data class ScanPage(val source: Bitmap, val current: Bitmap = source, val filter: Int = 0)
enum class ScanPaper(val label: String) { ORIGINAL("Original proportions"), A4("A4 · fit to page") }
enum class ScanLanguage(val code: String, val label: String) {
    MIXED("ara+eng", "Arabic + English"), ARABIC("ara", "Arabic"), ENGLISH("eng", "English")
}
data class ScanOptions(
    val paper: ScanPaper = ScanPaper.A4,
    val searchable: Boolean = true,
    val language: ScanLanguage = ScanLanguage.MIXED
)

internal data class ScanSize(val width: Float, val height: Float)
internal fun scanSize(w: Int, h: Int, paper: ScanPaper): ScanSize {
    require(w > 0 && h > 0)
    if (paper == ScanPaper.A4) return if(w > h) ScanSize(842f,595f) else ScanSize(595f,842f)
    val scale = 842f / max(w,h)
    return ScanSize(w * scale,h * scale)
}

// No OCR model requests leave the device. The language models are verified and bundled at
// build time, then extracted once into the app's private directory for Tesseract JNI.
private object ScanModels {
    @Synchronized fun install(context: Context): File {
        val root = File(context.filesDir,"ocr-models-v1")
        val dir = File(root,"tessdata").apply { check(mkdirs() || isDirectory) }
        val models = mapOf("ara.traineddata" to 1432056L, "eng.traineddata" to 4113088L)
        for ((name,expectedSize) in models) {
            val dst = File(dir,name)
            if (!dst.isFile || dst.length() != expectedSize) {
                val tmp = File(dir,"$name.tmp")
                try {
                    context.assets.open("tessdata/$name").use { input ->
                        tmp.outputStream().use { output -> input.copyTo(output) }
                    }
                    check(tmp.length() == expectedSize && tmp.renameTo(dst)) { "Couldn't prepare on-device OCR" }
                } finally { tmp.delete() }
            }
        }
        return root
    }
}
private fun tess(context: Context, language: ScanLanguage): TessBaseAPI {
    val root = ScanModels.install(context)
    val api = TessBaseAPI()
    try {
        check(api.init(root.absolutePath,language.code,TessBaseAPI.OEM_LSTM_ONLY)) { "Couldn't initialize on-device OCR" }
        api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
        api.setVariable("user_defined_dpi", "300")
        return api
    } catch(e: Throwable) {
        api.recycle()
        throw e
    }
}
internal suspend fun recognizeScan(context: Context, bitmap: Bitmap, language: ScanLanguage = ScanLanguage.MIXED): String =
    withContext(Dispatchers.IO) {
        val api = tess(context,language)
        try { api.setImage(bitmap); api.getUTF8Text().orEmpty().trim() } finally { api.recycle() }
    }

// The base PDF contains the page image and (when requested) Tesseract's actual
// invisible Unicode text layer, including the detected text positions. Fit the entire
// PDF page uniformly to the selected media box, keeping image/text registration.
internal suspend fun writeScanPdf(
    context: Context, target: File, pages: List<Bitmap>, options: ScanOptions
): Map<Int,String> = withContext(Dispatchers.IO) {
    require(pages.isNotEmpty() && pages.size <= 10) { "Choose 1–10 scan pages" }
    val recognized=mutableMapOf<Int,String>()
    val raw=File.createTempFile("scan-raw-", ".pdf",context.cacheDir)
    try {
        if (options.searchable) {
            val api=tess(context,options.language)
            try {
                val renderer=TessPdfRenderer(api,raw.absolutePath.removeSuffix(".pdf"))
                try {
                    check(api.beginDocument(renderer,"Flux Docs scan")) { "Couldn't start searchable PDF" }
                    pages.forEachIndexed { index, page ->
                        currentCoroutineContext().ensureActive()
                        val image=File.createTempFile("scan-page-", ".jpg",context.cacheDir)
                        try {
                            image.outputStream().use { check(page.compress(Bitmap.CompressFormat.JPEG,95,it)) }
                            val pix=ReadFile.readFile(image) ?: error("Couldn't prepare scan page")
                            try {
                                check(api.addPageToDocument(pix,image.absolutePath,renderer)) { "Couldn't add searchable page" }
                                recognized[index]=api.getUTF8Text().orEmpty().trim()
                            } finally { pix.recycle() }
                        } finally { image.delete() }
                    }
                    check(api.endDocument(renderer)) { "Couldn't finish searchable PDF" }
                } finally { renderer.recycle() }
            } finally { api.recycle() }
        } else {
            writePdf(raw,pages.asSequence())
        }
        PDFBoxResourceLoader.init(context.applicationContext)
        PDDocument.load(raw,MemoryUsageSetting.setupMixed(16L*1024*1024).setTempDir(context.cacheDir)).use { pdf ->
            check(pdf.numberOfPages == pages.size) { "Not all pages were exported" }
            pages.forEachIndexed { index, bitmap ->
                currentCoroutineContext().ensureActive()
                val page=pdf.getPage(index)
                val original=page.mediaBox
                val fit=scanSize(bitmap.width,bitmap.height,options.paper)
                val scale=min(fit.width/original.width,fit.height/original.height)
                val tx=(fit.width-original.width*scale)/2f-original.lowerLeftX*scale
                val ty=(fit.height-original.height*scale)/2f-original.lowerLeftY*scale
                PDPageContentStream(pdf,page,PDPageContentStream.AppendMode.PREPEND,true,false).use {
                    it.transform(Matrix(scale,0f,0f,scale,tx,ty))
                }
                page.mediaBox=PDRectangle(fit.width,fit.height)
                page.cropBox=PDRectangle(fit.width,fit.height)
            }
            pdf.save(target)
        }
        check(pdfCount(target)==pages.size) { "Couldn't verify exported PDF" }
        recognized.toMap()
    } finally { raw.delete() }
}
