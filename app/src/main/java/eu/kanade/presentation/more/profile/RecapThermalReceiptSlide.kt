package eu.kanade.presentation.more.profile

// KMK -->
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private val ReceiptPaperColor = Color(0xFFF5F2EB)
private val ReceiptInkPrimary = Color(0xFF141414)
private val ReceiptInkSecondary = Color(0xFF4A4A4A)
private val ReceiptDividerColor = Color(0xFF888888)
private val ReceiptTimestampFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")

/**
 * Vertically scrollable dual-section thermal paper receipt ("Let's see your bill") with serrated
 * top and bottom edges and an explicit continue button so scrolling never accidentally advances.
 */
@Composable
internal fun RecapThermalReceiptSlide(
    receipt: PassportReceipt,
    periodTitle: String,
    onContinue: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val receiptSlideY = remember { Animatable(-80f) }
    val receiptAlpha = remember { Animatable(0f) }
    val printedAt = remember { LocalDateTime.now().format(ReceiptTimestampFormatter) }

    LaunchedEffect(Unit) {
        receiptSlideY.animateTo(0f, tween(durationMillis = 600, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        receiptAlpha.animateTo(1f, tween(durationMillis = 380))
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PptxBuildIn(index = 0) {
            Text(
                text = "Let's see your bill",
                fontSize = 26.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.Black,
                color = colorScheme.onBackground,
            )
        }

        // Scrollable serrated thermal paper container
        Box(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .weight(1f, fill = false)
                .heightIn(max = 470.dp)
                .graphicsLayer {
                    translationY = receiptSlideY.value
                    alpha = receiptAlpha.value
                }
                .thermalPaper(detailed = true)
                .padding(horizontal = 18.dp, vertical = 20.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = "MOCHIKU",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp,
                    letterSpacing = 2.sp,
                    color = ReceiptInkPrimary,
                )
                Text(
                    text = "$periodTitle recap · ${receipt.username} (#${receipt.cardNumberSuffix})",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ReceiptInkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "printed at $printedAt",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    color = ReceiptInkSecondary,
                )

                ReceiptSeparator()

                ReceiptItems(receipt, detailed = true)

                ReceiptSeparator()

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Total : ${receipt.durationFormatted} playtime",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = ReceiptInkPrimary,
                    )
                    Text(
                        text = "${receipt.chaptersRead} chapters · ${receipt.libraryCount} titles in library",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = ReceiptInkSecondary,
                    )
                }

                Spacer(Modifier.height(4.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(BorderStroke(1.dp, ReceiptDividerColor), RoundedCornerShape(4.dp))
                        .padding(vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "END OF LINE",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        color = ReceiptInkPrimary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        Button(
            onClick = onContinue,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = colorScheme.surfaceContainer,
                contentColor = colorScheme.onSurface,
            ),
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.55f)),
            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 8.dp),
        ) {
            Text(
                text = "TAP TO CONTINUE",
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold,
            )
        }
    }
}

@Composable
private fun ReceiptSectionHeader(title: String, detailed: Boolean) {
    if (!detailed) {
        Text(
            text = title.uppercase(),
            fontFamily = FontFamily.Monospace,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Black,
            color = Color(0xFF444444),
            modifier = Modifier.fillMaxWidth(),
        )
        return
    }
    Text(
        text = title,
        fontSize = 13.sp,
        fontWeight = FontWeight.Black,
        fontFamily = FontFamily.Monospace,
        color = ReceiptInkPrimary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 2.dp),
    )
}

@Composable
private fun ReceiptSeparator() {
    Text(
        text = "--------------------------------------",
        fontFamily = FontFamily.Monospace,
        fontSize = 10.sp,
        color = ReceiptDividerColor,
        maxLines = 1,
    )
}

internal fun Modifier.thermalPaper(detailed: Boolean) = drawBehind {
    val teeth = if (detailed) 16 else 14
    val height = (if (detailed) 10.dp else 12.dp).toPx()
    val width = size.width / teeth
    val paper = Path().apply {
        if (detailed) {
            moveTo(0f, height)
            for (i in 0 until teeth) {
                lineTo((i + 0.5f) * width, 0f)
                lineTo((i + 1) * width, height)
            }
        } else {
            moveTo(0f, 0f)
            lineTo(size.width, 0f)
        }
        lineTo(size.width, size.height - height)
        for (i in teeth downTo 1) {
            lineTo((i - 0.5f) * width, size.height)
            lineTo((i - 1) * width, size.height - height)
        }
        close()
    }
    drawPath(paper, color = if (detailed) ReceiptPaperColor else Color(0xFFF6F6F4))
    drawPath(paper, color = Color(0x2B000000), style = Stroke(width = 1.dp.toPx()))
}

@Composable
internal fun ReceiptItems(receipt: PassportReceipt, detailed: Boolean) {
    val context = LocalContext.current
    if (receipt.authors.isNotEmpty()) {
        ReceiptSectionHeader("Top Authors", detailed)
        receipt.authors.forEach { item ->
            ReceiptItemRow("${item.chaptersRead}x ${item.author}", item.durationFormatted, detailed) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFE3DFD6))
                        .border(0.5.dp, Color(0x44000000), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = item.author.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = ReceiptInkPrimary,
                    )
                }
            }
        }
        if (detailed) Spacer(Modifier.height(4.dp))
    }
    if (detailed || receipt.authors.isNotEmpty()) ReceiptSectionHeader("Top Manga", detailed)
    receipt.manga.forEach { item ->
        ReceiptItemRow("${item.chaptersRead}x ${item.title}", item.durationFormatted, detailed) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFFE3DFD6))
                    .border(0.5.dp, Color(0x44000000), RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (item.cover != null) {
                    val req = remember(item.cover) {
                        ImageRequest.Builder(context).data(item.cover).size(64).build()
                    }
                    AsyncImage(
                        model = req,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Book,
                        contentDescription = null,
                        tint = ReceiptInkSecondary,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }
    }
    if (receipt.manga.isEmpty()) {
        Text(
            text = "No reading history recorded this ${receipt.periodNoun}.",
            fontFamily = FontFamily.Monospace,
            fontSize = if (detailed) 10.5.sp else 11.sp,
            color = if (detailed) ReceiptInkSecondary else Color(0xFF666666),
            modifier = if (detailed) Modifier.padding(vertical = 6.dp) else Modifier,
        )
    }
}

@Composable
private fun ReceiptItemRow(label: String, duration: String, detailed: Boolean, artwork: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = if (detailed) 2.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (detailed) {
            artwork()
            Spacer(Modifier.width(7.dp))
        }
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.5.sp,
            color = if (detailed) ReceiptInkPrimary else Color(0xFF222222),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = if (detailed) "~ $duration" else "- $duration",
            fontFamily = FontFamily.Monospace,
            fontSize = if (detailed) 10.sp else 10.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (detailed) ReceiptInkSecondary else Color(0xFF444444),
        )
    }
}
// KMK <--
