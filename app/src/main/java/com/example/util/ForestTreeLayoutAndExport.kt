package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.viewmodel.ResolvedTreeNode
import com.example.viewmodel.TreeLanguage
import java.io.File
import java.io.FileOutputStream

data class TreePositionedNode(
    val item: ResolvedTreeNode,
    val xDp: Float, // center-left x
    val yDp: Float, // top y
    val widthDp: Float,
    val heightDp: Float,
    val descendantCount: Int,
    val hasChildren: Boolean,
    val isCollapsed: Boolean
)

data class TreeConnectorEdge(
    val fromCenterX: Float,
    val fromBottomY: Float,
    val toCenterX: Float,
    val toTopY: Float,
    val highlightGold: Boolean
)

data class TreeLayoutResult(
    val nodes: List<TreePositionedNode>,
    val edges: List<TreeConnectorEdge>,
    val totalWidthDp: Float,
    val totalHeightDp: Float
)

/**
 * Deterministic bottom-up Family-Tree layout algorithm + high-res A3 PDF & PNG exporter.
 * Guarantees zero card collision regardless of branch width or zoom level.
 */
object ForestTreeLayoutAndExport {

    const val NODE_WIDTH_DP = 224f
    const val NODE_HEIGHT_DP = 122f
    const val H_GAP_DP = 28f
    const val V_GAP_DP = 52f
    const val CANVAS_PAD_DP = 56f

    fun computeLayout(
        allItems: List<ResolvedTreeNode>,
        collapsedIds: Set<String>
    ): TreeLayoutResult {
        if (allItems.isEmpty()) {
            return TreeLayoutResult(emptyList(), emptyList(), 600f, 400f)
        }
        val byId = allItems.associateBy { it.node.id }
        val childrenMap = allItems.groupBy { it.node.parentId }

        fun countDescendants(id: String, visited: MutableSet<String>): Int {
            if (!visited.add(id)) return 0
            val kids = childrenMap[id].orEmpty()
            return kids.size + kids.sumOf { countDescendants(it.node.id, visited) }
        }

        val roots = allItems.filter { it.node.parentId.isBlank() || it.node.parentId !in byId }
            .sortedWith(compareBy({ it.node.level }, { it.node.sortOrder }))

        // Measure subtree widths bottom-up
        val subtreeWidths = mutableMapOf<String, Float>()
        fun measureWidth(id: String, seen: MutableSet<String>): Float {
            if (!seen.add(id)) return NODE_WIDTH_DP
            val kids = if (id in collapsedIds) emptyList() else childrenMap[id].orEmpty()
                .sortedWith(compareBy({ it.node.level }, { it.node.sortOrder }))
            if (kids.isEmpty()) {
                return NODE_WIDTH_DP.also { subtreeWidths[id] = it }
            }
            val sumKids = kids.sumOf { measureWidth(it.node.id, seen).toDouble() }.toFloat() +
                H_GAP_DP * (kids.size - 1)
            val w = maxOf(NODE_WIDTH_DP, sumKids)
            subtreeWidths[id] = w
            return w
        }

        val totalRootsWidth = roots.sumOf { measureWidth(it.node.id, mutableSetOf()).toDouble() }.toFloat() +
            H_GAP_DP * (roots.size - 1).coerceAtLeast(0)

        val placed = mutableListOf<TreePositionedNode>()
        val edges = mutableListOf<TreeConnectorEdge>()
        var maxBottom = 0f

        fun placeSubtree(item: ResolvedTreeNode, leftX: Float, topY: Float, seen: MutableSet<String>) {
            if (!seen.add(item.node.id)) return
            val subW = subtreeWidths[item.node.id] ?: NODE_WIDTH_DP
            val nodeX = leftX + (subW - NODE_WIDTH_DP) / 2f
            val allKids = childrenMap[item.node.id].orEmpty()
                .sortedWith(compareBy({ it.node.level }, { it.node.sortOrder }))
            val isCollapsed = item.node.id in collapsedIds
            val descCount = countDescendants(item.node.id, mutableSetOf())

            placed.add(
                TreePositionedNode(
                    item = item,
                    xDp = nodeX,
                    yDp = topY,
                    widthDp = NODE_WIDTH_DP,
                    heightDp = NODE_HEIGHT_DP,
                    descendantCount = descCount,
                    hasChildren = allKids.isNotEmpty(),
                    isCollapsed = isCollapsed
                )
            )
            maxBottom = maxOf(maxBottom, topY + NODE_HEIGHT_DP)

            if (!isCollapsed && allKids.isNotEmpty()) {
                val kidsTotalW = allKids.sumOf { (subtreeWidths[it.node.id] ?: NODE_WIDTH_DP).toDouble() }.toFloat() +
                    H_GAP_DP * (allKids.size - 1)
                var childCursorX = leftX + (subW - kidsTotalW) / 2f
                val childTopY = topY + NODE_HEIGHT_DP + V_GAP_DP
                val parentCX = nodeX + NODE_WIDTH_DP / 2f
                val parentBY = topY + NODE_HEIGHT_DP

                allKids.forEach { kid ->
                    val kw = subtreeWidths[kid.node.id] ?: NODE_WIDTH_DP
                    val kidCX = childCursorX + kw / 2f
                    edges.add(
                        TreeConnectorEdge(
                            fromCenterX = parentCX,
                            fromBottomY = parentBY,
                            toCenterX = kidCX,
                            toTopY = childTopY,
                            highlightGold = kid.node.wing == "WILDLIFE" ||
                                (item.node.level == 0 && kid.node.wing == "WILDLIFE")
                        )
                    )
                    placeSubtree(kid, childCursorX, childTopY, seen)
                    childCursorX += kw + H_GAP_DP
                }
            }
        }

        var rootX = CANVAS_PAD_DP
        roots.forEach { root ->
            val rw = subtreeWidths[root.node.id] ?: NODE_WIDTH_DP
            placeSubtree(root, rootX, CANVAS_PAD_DP, mutableSetOf())
            rootX += rw + H_GAP_DP
        }

        return TreeLayoutResult(
            nodes = placed,
            edges = edges,
            totalWidthDp = totalRootsWidth + CANVAS_PAD_DP * 2f,
            totalHeightDp = maxBottom + CANVAS_PAD_DP + 40f
        )
    }

    private fun clean(s: String): String = s.replace("**", "").replace("*", "").trim()

    private fun renderTreeToCanvas(
        canvas: Canvas,
        layout: TreeLayoutResult,
        lang: TreeLanguage,
        targetW: Int,
        targetH: Int
    ) {
        canvas.drawColor(Color.parseColor("#F8FAFC"))

        val headerH = 92f
        val primaryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0B3624") }
        val goldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#D4AF37") }
        canvas.drawRect(0f, 0f, targetW.toFloat(), headerH, primaryPaint)
        canvas.drawRect(0f, headerH, targetW.toFloat(), headerH + 6f, goldPaint)

        val hTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 24f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val hSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#EBD17E")
            textSize = 14f
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        }
        if (lang == TreeLanguage.GU) {
            canvas.drawText("ગુજરાત વન વિભાગ — સત્તાવાર પદાનુક્રમ (સ્ટાફ ટ્રી)", 32f, 38f, hTitle)
            canvas.drawText("વાઇલ્ડલાઇફ • નોર્મલ • વિસ્તરણ • સંશોધન • તારીખ: ${StaffGpsAnalyticsEngine.formatIstDisplayDate(System.currentTimeMillis())}", 32f, 66f, hSub)
        } else {
            canvas.drawText("Gujarat Forest Department — Official Hierarchy (Staff Tree)", 32f, 38f, hTitle)
            canvas.drawText("Wildlife • Normal • Extension • Research • Date: ${StaffGpsAnalyticsEngine.formatIstDisplayDate(System.currentTimeMillis())}", 32f, 66f, hSub)
        }

        val availW = (targetW - 48).toFloat()
        val availH = (targetH - headerH - 48f)
        val scale = minOf(availW / layout.totalWidthDp.coerceAtLeast(1f), availH / layout.totalHeightDp.coerceAtLeast(1f))
        val offsetX = (targetW - layout.totalWidthDp * scale) / 2f
        val offsetY = headerH + 18f + (availH - layout.totalHeightDp * scale) / 2f

        canvas.save()
        canvas.translate(offsetX, offsetY)
        canvas.scale(scale, scale)

        // Draw orthogonal tree branch lines
        val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
            color = Color.parseColor("#94A3B8")
        }
        val goldEdgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.0f
            color = Color.parseColor("#B48A2D")
        }
        layout.edges.forEach { e ->
            val midY = (e.fromBottomY + e.toTopY) / 2f
            val path = Path().apply {
                moveTo(e.fromCenterX, e.fromBottomY)
                lineTo(e.fromCenterX, midY)
                lineTo(e.toCenterX, midY)
                lineTo(e.toCenterX, e.toTopY)
            }
            canvas.drawPath(path, if (e.highlightGold) goldEdgePaint else edgePaint)
        }

        // Draw clean executive node cards
        val whiteFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val roundFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FBF6EA") }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
            color = Color.parseColor("#CBD5E1")
        }
        val goldBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
            color = Color.parseColor("#B48A2D")
        }
        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 12f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#14452F")
            textSize = 10f
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 9.2f
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        }

        layout.nodes.forEach { pn ->
            val rect = RectF(pn.xDp, pn.yDp, pn.xDp + pn.widthDp, pn.yDp + pn.heightDp)
            val isRound = pn.item.node.id == "ft_l5_forester"
            canvas.drawRoundRect(rect, 12f, 12f, if (isRound) roundFill else whiteFill)
            canvas.drawRoundRect(rect, 12f, 12f, if (isRound) goldBorderPaint else borderPaint)
            // Top accent stripe
            val topStripe = RectF(pn.xDp, pn.yDp, pn.xDp + pn.widthDp, pn.yDp + 5f)
            canvas.drawRoundRect(topStripe, 12f, 5f, if (isRound) goldPaint else primaryPaint)

            val nm = clean(pn.item.nameFor(lang)).take(26)
            val tt = clean(pn.item.designationWithClass(lang)).take(32)
            val off = clean(pn.item.officeFor(lang)).take(30)
            val badge = clean(pn.item.wingBadgeFor(lang))
            canvas.drawText(badge, pn.xDp + 12f, pn.yDp + 22f, titlePaint)
            canvas.drawText(nm, pn.xDp + 12f, pn.yDp + 44f, namePaint)
            canvas.drawText(tt, pn.xDp + 12f, pn.yDp + 64f, titlePaint)
            canvas.drawText(off, pn.xDp + 12f, pn.yDp + 82f, subPaint)
            if (pn.item.displayMobile.isNotBlank()) {
                canvas.drawText(pn.item.displayMobile, pn.xDp + 12f, pn.yDp + 100f, subPaint)
            }
        }
        canvas.restore()
    }

    fun exportAndShareA3Pdf(
        context: Context,
        layout: TreeLayoutResult,
        lang: TreeLanguage
    ): Result<File> = runCatching {
        val w = 1191 // A3 Landscape pt
        val h = 842
        val dir = File(context.cacheDir, "tree_exports").apply { mkdirs() }
        val file = File(dir, "Khodiyar_Staff_Tree_${lang.name}_${StaffGpsAnalyticsEngine.formatIstDate(System.currentTimeMillis())}.pdf")
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, 1).create())
        renderTreeToCanvas(page.canvas, layout, lang, w, h)
        doc.finishPage(page)
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        shareFile(context, file, "application/pdf", if (lang == TreeLanguage.GU) "સ્ટાફ ટ્રી PDF શેર કરો" else "Share Staff Tree PDF")
        file
    }

    fun exportAndSharePng(
        context: Context,
        layout: TreeLayoutResult,
        lang: TreeLanguage
    ): Result<File> = runCatching {
        val w = 2200
        val h = 1550
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        renderTreeToCanvas(Canvas(bmp), layout, lang, w, h)
        val dir = File(context.cacheDir, "tree_exports").apply { mkdirs() }
        val file = File(dir, "Khodiyar_Staff_Tree_${lang.name}_${StaffGpsAnalyticsEngine.formatIstDate(System.currentTimeMillis())}.png")
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
        bmp.recycle()
        shareFile(context, file, "image/png", if (lang == TreeLanguage.GU) "સ્ટાફ ટ્રી ઇમેજ શેર કરો" else "Share Staff Tree Image")
        file
    }

    private fun shareFile(context: Context, file: File, mime: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }
}
