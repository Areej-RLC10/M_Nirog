package com.example.m_nirog.ui.components

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import com.example.m_nirog.ui.design.NirogTokens
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun StaffImageBytesDialog(
    title: String,
    bytes: ByteArray?,
    loading: Boolean,
    onDismiss: () -> Unit,
) {
    val bitmap = produceState<ImageBitmap?>(initialValue = null, key1 = bytes) {
        value = if (bytes == null || bytes.isEmpty()) null else {
            withContext(Dispatchers.IO) {
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }
        }
    }.value

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(NirogTokens.DialogRadius)) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
                when {
                    loading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    bitmap != null -> Image(
                        bitmap = bitmap,
                        contentDescription = title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 460.dp)
                            .clip(RoundedCornerShape(NirogTokens.SmallRadius)),
                    )
                    else -> Text("Image could not be loaded.", color = NirogTokens.SecondaryText)
                }
            }
        }
    }
}

@Composable
fun StaffPdfViewerDialog(
    title: String,
    pdfBytes: ByteArray?,
    loading: Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val pages = produceState<List<ImageBitmap>>(initialValue = emptyList(), key1 = pdfBytes) {
        value = if (pdfBytes == null || pdfBytes.isEmpty()) emptyList() else {
            withContext(Dispatchers.IO) {
                renderPdfPages(File(context.cacheDir, "preview_staff_${System.currentTimeMillis()}.pdf"), pdfBytes)
            }
        }
    }.value

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(NirogTokens.DialogRadius)) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
                when {
                    loading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    pages.isNotEmpty() -> Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 440.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pages.forEach { page ->
                            Image(
                                bitmap = page,
                                contentDescription = "PDF Page",
                                contentScale = ContentScale.FillWidth,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(NirogTokens.MutedCard),
                            )
                        }
                    }
                    else -> Text("PDF preview unavailable.", color = NirogTokens.SecondaryText)
                }
                if (pdfBytes != null && pdfBytes.isNotEmpty()) {
                    SecondaryButton(
                        text = "Open in PDF app",
                        onClick = {
                            runCatching {
                                val dir = File(context.cacheDir, "pdfs").apply { mkdirs() }
                                val f = File(dir, "mnirog_report_${System.currentTimeMillis()}.pdf")
                                f.writeBytes(pdfBytes)
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(uri, "application/pdf")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(intent)
                            }.onFailure {
                                Toast.makeText(context, "No external PDF viewer installed.", Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                }
            }
        }
    }
}

private fun renderPdfPages(tempFile: File, bytes: ByteArray): List<ImageBitmap> {
    return runCatching {
        tempFile.writeBytes(bytes)
        val pfd = ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
        pfd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                val count = renderer.pageCount.coerceAtMost(8)
                buildList {
                    for (i in 0 until count) {
                        renderer.openPage(i).use { page ->
                            val scale = 2
                            val w = (page.width * scale).coerceIn(400, 1400)
                            val h = ((page.height.toFloat() / page.width.coerceAtLeast(1)) * w).toInt().coerceAtLeast(400)
                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            Canvas(bmp).drawColor(AndroidColor.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            add(bmp.asImageBitmap())
                        }
                    }
                }
            }
        }
    }.getOrDefault(emptyList()).also {
        runCatching { tempFile.delete() }
    }
}
