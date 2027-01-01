// Official Tesseract fast language data, pinned to a commit and verified at build time.
// Runtime OCR is entirely offline. The license is copied into the packaged assets.
import java.io.File
import java.net.URI
import java.security.MessageDigest

val ocrRevision = "88169441a5a6de8aa40939d709b3db1ab4270774"
val ocrResources = mapOf(
    "ara.traineddata" to "e3206d3dc87fd50c24a0fb9f01838615911d25168f4e64415244b67d2bb3e729",
    "eng.traineddata" to "7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2",
    "LICENSE" to "cfc7749b96f63bd31c3c42b5c471bf756814053e847c10f3eb003417bc523d30"
)
fun sha256(file: File): String =
    MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }

tasks.register("prepareOcrAssets") {
    val output = layout.buildDirectory.dir("generated/ocrAssets")
    inputs.property("revision", ocrRevision)
    inputs.property("resources", ocrResources)
    outputs.dir(output)
    doLast {
        val dir = output.get().asFile.resolve("tessdata").apply { mkdirs() }
        for ((name, hash) in ocrResources) {
            val target = dir.resolve(name)
            if (target.isFile && sha256(target) == hash) continue
            val temporary = dir.resolve("$name.tmp")
            try {
                val source=URI("https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/$ocrRevision/$name")
                    .toURL().openConnection().apply { connectTimeout=30_000;readTimeout=60_000 }
                source.getInputStream().use { input ->
                    temporary.outputStream().use { outputStream -> input.copyTo(outputStream) }
                }
                check(sha256(temporary) == hash) { "Checksum mismatch for $name" }
                temporary.copyTo(target,overwrite=true)
            } finally { temporary.delete() }
        }
    }
}
