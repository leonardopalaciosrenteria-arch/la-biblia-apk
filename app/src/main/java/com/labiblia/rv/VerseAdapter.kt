package com.labiblia.rv

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.text.style.SuperscriptSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.labiblia.rv.databinding.ItemVerseBinding

class VerseAdapter(
    private val onVerseClick: (Verse) -> Unit
) : RecyclerView.Adapter<VerseAdapter.VH>() {

    private var verses: List<Verse> = emptyList()
    private var annotations: Map<Int, VerseAnnotation> = emptyMap()
    private var fontSizeSp: Float = 19f
    private var useSerif: Boolean = true
    private var ttsVerse: Int? = null
    private var jumpVerse: Int? = null

    fun submit(
        newVerses: List<Verse>,
        newAnnotations: Map<Int, VerseAnnotation>,
        fontSizeSp: Float,
        useSerif: Boolean
    ) {
        this.verses = newVerses
        this.annotations = newAnnotations
        this.fontSizeSp = fontSizeSp
        this.useSerif = useSerif
        notifyDataSetChanged()
    }

    fun updateStyle(fontSizeSp: Float, useSerif: Boolean) {
        this.fontSizeSp = fontSizeSp
        this.useSerif = useSerif
        notifyDataSetChanged()
    }

    fun updateAnnotation(ann: VerseAnnotation) {
        val mutable = annotations.toMutableMap()
        if (ann.isEmpty) {
            mutable.remove(ann.verse)
        } else {
            mutable[ann.verse] = ann
        }
        annotations = mutable
        val idx = verses.indexOfFirst { it.verse == ann.verse }
        if (idx >= 0) notifyItemChanged(idx)
    }

    fun setTtsVerse(verseNum: Int?) {
        val old = ttsVerse
        ttsVerse = verseNum
        if (old != null) {
            val idx = verses.indexOfFirst { it.verse == old }
            if (idx >= 0) notifyItemChanged(idx)
        }
        if (verseNum != null) {
            val idx = verses.indexOfFirst { it.verse == verseNum }
            if (idx >= 0) notifyItemChanged(idx)
        }
    }

    fun setJumpVerse(verseNum: Int?) {
        val old = jumpVerse
        jumpVerse = verseNum
        if (old != null) {
            val idx = verses.indexOfFirst { it.verse == old }
            if (idx >= 0) notifyItemChanged(idx)
        }
        if (verseNum != null) {
            val idx = verses.indexOfFirst { it.verse == verseNum }
            if (idx >= 0) notifyItemChanged(idx)
        }
    }

    fun indexOfVerse(verseNum: Int): Int = verses.indexOfFirst { it.verse == verseNum }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemVerseBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(verses[position])
    }

    override fun getItemCount(): Int = verses.size

    inner class VH(private val b: ItemVerseBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(v: Verse) {
            val ctx = b.root.context
            val ann = annotations[v.verse]

            val ssb = SpannableStringBuilder()
            val numStr = "${v.verse} "
            ssb.append(numStr)
            ssb.setSpan(SuperscriptSpan(), 0, numStr.length - 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            ssb.setSpan(RelativeSizeSpan(0.68f), 0, numStr.length - 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            ssb.setSpan(StyleSpan(Typeface.BOLD), 0, numStr.length - 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            ssb.setSpan(
                ForegroundColorSpan(ContextCompat.getColor(ctx, R.color.accent_sepia)),
                0,
                numStr.length - 1,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            ssb.append(v.text)

            b.tvVerse.text = ssb
            b.tvVerse.textSize = fontSizeSp
            b.tvVerse.typeface = if (useSerif) Typeface.SERIF else Typeface.SANS_SERIF

            val bgColorRes = when {
                ttsVerse == v.verse -> R.color.tts_active_bg
                ann != null && ann.highlightColor != VerseAnnotation.HIGHLIGHT_NONE ->
                    highlightColorRes(ann.highlightColor)
                jumpVerse == v.verse -> R.color.jump_active_bg
                else -> 0
            }

            if (bgColorRes != 0) {
                val bg = GradientDrawable().apply {
                    setColor(ContextCompat.getColor(ctx, bgColorRes))
                    cornerRadius = 10f * ctx.resources.displayMetrics.density
                }
                b.verseRow.background = bg
            } else {
                b.verseRow.background = null
            }

            val showFav = ann?.isFavorite == true
            val hasNote = !ann?.note.isNullOrBlank()
            if (showFav || hasNote) {
                b.rowIndicators.visibility = View.VISIBLE
                b.tvFavBadge.visibility = if (showFav) View.VISIBLE else View.GONE
                if (hasNote) {
                    b.tvNoteBadge.visibility = View.VISIBLE
                    b.tvNoteBadge.text = "Nota: ${ann?.note}"
                } else {
                    b.tvNoteBadge.visibility = View.GONE
                }
            } else {
                b.rowIndicators.visibility = View.GONE
            }

            b.verseRow.setOnClickListener { onVerseClick(v) }
        }
    }

    companion object {
        fun highlightColorRes(code: Int): Int = when (code) {
            VerseAnnotation.HIGHLIGHT_YELLOW -> R.color.hl_yellow
            VerseAnnotation.HIGHLIGHT_GREEN -> R.color.hl_green
            VerseAnnotation.HIGHLIGHT_BLUE -> R.color.hl_blue
            VerseAnnotation.HIGHLIGHT_ROSE -> R.color.hl_rose
            VerseAnnotation.HIGHLIGHT_LAVENDER -> R.color.hl_lavender
            else -> R.color.hl_none
        }

        fun swatchColorRes(code: Int): Int = when (code) {
            VerseAnnotation.HIGHLIGHT_YELLOW -> R.color.swatch_yellow
            VerseAnnotation.HIGHLIGHT_GREEN -> R.color.swatch_green
            VerseAnnotation.HIGHLIGHT_BLUE -> R.color.swatch_blue
            VerseAnnotation.HIGHLIGHT_ROSE -> R.color.swatch_rose
            VerseAnnotation.HIGHLIGHT_LAVENDER -> R.color.swatch_lavender
            else -> R.color.paper_surface
        }
    }
}
