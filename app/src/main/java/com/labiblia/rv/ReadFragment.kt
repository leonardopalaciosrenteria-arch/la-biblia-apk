package com.labiblia.rv

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.tabs.TabLayout
import com.labiblia.rv.databinding.FragmentReadBinding
import com.labiblia.rv.databinding.ItemBookBinding
import com.labiblia.rv.databinding.ItemChapterCellBinding
import com.labiblia.rv.databinding.SheetBookPickerBinding
import com.labiblia.rv.databinding.SheetSettingsBinding
import com.labiblia.rv.databinding.SheetVerseActionsBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class ReadFragment : Fragment() {

    private var _b: FragmentReadBinding? = null
    private val b get() = _b!!

    private lateinit var repo: BibleRepository
    private lateinit var userDb: UserDataDb
    private lateinit var prefs: Prefs
    private lateinit var adapter: VerseAdapter

    private var currentBookId: String = "JHN"
    private var currentBookName: String = "Juan"
    private var currentChapter: Int = 1
    private var currentVerses: List<Verse> = emptyList()

    // TTS state
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var ttsPlaying = false
    private var ttsIndex = 0
    private var pendingStartIndex: Int? = null
    private val speeds = floatArrayOf(0.8f, 1.0f, 1.25f, 1.5f)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _b = FragmentReadBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val ctx = requireContext()
        repo = BibleRepository.get(ctx)
        userDb = UserDataDb.get(ctx)
        prefs = Prefs(ctx)

        currentBookId = prefs.lastBookId
        currentChapter = prefs.lastChapter

        adapter = VerseAdapter { verse -> showVerseActions(verse) }
        b.rvVerses.layoutManager = LinearLayoutManager(ctx)
        b.rvVerses.adapter = adapter

        b.btnPickChapter.setOnClickListener { showBookPicker() }
        b.btnPrevChapter.setOnClickListener { navigateAdjacent(-1) }
        b.btnNextChapter.setOnClickListener { navigateAdjacent(1) }
        b.btnSettings.setOnClickListener { showSettingsSheet() }
        b.btnAudio.setOnClickListener { startOrToggleTtsFrom(0) }

        b.btnTtsPlayPause.setOnClickListener { toggleTtsPlayPause() }
        b.btnTtsPrev.setOnClickListener { stepTts(-1) }
        b.btnTtsNext.setOnClickListener { stepTts(1) }
        b.btnTtsClose.setOnClickListener { stopTts() }
        b.btnTtsSpeed.setOnClickListener { cycleTtsSpeed() }
        b.btnTtsSpeed.text = "${prefs.ttsSpeed}x"

        applyPaperTone()
        loadChapter(currentBookId, currentChapter, scrollToVerse = null)
    }

    fun applyPaperTone() {
        val tone = prefs.paperTone
        val bg = ContextCompat.getColor(requireContext(), tone.bgRes)
        _b?.readRoot?.setBackgroundColor(bg)
    }

    fun openPassage(bookId: String, chapter: Int, verse: Int? = null) {
        stopTts()
        loadChapter(bookId, chapter, scrollToVerse = verse)
    }

    fun reloadAfterBibleChange() {
        stopTts()
        lifecycleScope.launch {
            val firstBook = withContext(Dispatchers.IO) { repo.getBooks().firstOrNull() }
            val targetBook = withContext(Dispatchers.IO) { repo.getBook(currentBookId) } ?: firstBook
            if (targetBook != null) {
                val safeChapter = currentChapter.coerceIn(1, targetBook.chapters)
                loadChapter(targetBook.id, safeChapter, null)
            }
        }
    }

    private fun navigateAdjacent(delta: Int) {
        lifecycleScope.launch {
            val adj = withContext(Dispatchers.IO) {
                repo.getAdjacentChapter(currentBookId, currentChapter, delta)
            }
            if (adj != null) {
                stopTts()
                loadChapter(adj.first.id, adj.second, scrollToVerse = null)
            }
        }
    }

    private fun loadChapter(bookId: String, chapter: Int, scrollToVerse: Int?) {
        _b?.progressLoading?.visibility = View.VISIBLE
        viewLifecycleOwner.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                val book = repo.getBook(bookId) ?: repo.getBooks().firstOrNull()
                if (book == null) return@withContext null
                val safeCh = chapter.coerceIn(1, book.chapters)
                val verses = repo.getChapterVerses(book.id, safeCh)
                val anns = userDb.getChapterAnnotations(book.id, safeCh)
                Triple(book, safeCh, verses to anns)
            }
            if (_b == null || result == null) {
                _b?.progressLoading?.visibility = View.GONE
                return@launch
            }
            val (book, safeCh, pair) = result
            currentBookId = book.id
            currentBookName = book.name
            currentChapter = safeCh
            currentVerses = pair.first

            prefs.lastBookId = book.id
            prefs.lastChapter = safeCh

            b.tvChapterPill.text = "${book.name} $safeCh"
            b.progressLoading.visibility = View.GONE
            adapter.submit(currentVerses, pair.second, prefs.fontSizeSp, prefs.useSerif)

            if (scrollToVerse != null) {
                val idx = adapter.indexOfVerse(scrollToVerse)
                if (idx >= 0) {
                    adapter.setJumpVerse(scrollToVerse)
                    b.rvVerses.post {
                        (b.rvVerses.layoutManager as? LinearLayoutManager)
                            ?.scrollToPositionWithOffset(idx, 120)
                    }
                    b.rvVerses.postDelayed({
                        if (_b != null) adapter.setJumpVerse(null)
                    }, 3500)
                } else {
                    b.rvVerses.scrollToPosition(0)
                }
            } else {
                adapter.setJumpVerse(null)
                b.rvVerses.scrollToPosition(0)
            }
        }
    }

    private fun showBookPicker() {
        val ctx = requireContext()
        val dialog = BottomSheetDialog(ctx, R.style.PaperBottomSheetDialog)
        val sb = SheetBookPickerBinding.inflate(layoutInflater)
        dialog.setContentView(sb.root)

        var allBooks: List<Book> = emptyList()
        var currentTestament = "AT"
        var filterQuery = ""

        val bookAdapter = BookListAdapter { book ->
            sb.booksStep.visibility = View.GONE
            sb.rvChapters.visibility = View.VISIBLE
            sb.btnPickerBack.visibility = View.VISIBLE
            sb.tvPickerTitle.text = book.name
            sb.rvChapters.layoutManager = GridLayoutManager(ctx, 5)
            sb.rvChapters.adapter = ChapterGridAdapter(book.chapters) { ch ->
                dialog.dismiss()
                stopTts()
                loadChapter(book.id, ch, null)
            }
        }
        sb.rvBooks.layoutManager = LinearLayoutManager(ctx)
        sb.rvBooks.adapter = bookAdapter

        fun refreshBooks() {
            val normQ = TextNorm.normalize(filterQuery)
            val filtered = allBooks.filter { b ->
                val matchesQuery = normQ.isBlank() || b.nameNorm.contains(normQ)
                if (normQ.isNotBlank()) matchesQuery else b.testament == currentTestament
            }
            bookAdapter.submit(filtered)
        }

        sb.btnPickerBack.setOnClickListener {
            sb.rvChapters.visibility = View.GONE
            sb.booksStep.visibility = View.VISIBLE
            sb.btnPickerBack.visibility = View.GONE
            sb.tvPickerTitle.text = "Selecciona un libro"
        }
        sb.btnPickerClose.setOnClickListener { dialog.dismiss() }

        sb.tabTestament.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                currentTestament = if (tab.position == 0) "AT" else "NT"
                refreshBooks()
            }
            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
        })

        sb.etFilterBook.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                filterQuery = s?.toString() ?: ""
                refreshBooks()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        viewLifecycleOwner.lifecycleScope.launch {
            allBooks = withContext(Dispatchers.IO) { repo.getBooks() }
            val currentBook = allBooks.firstOrNull { it.id == currentBookId }
            if (currentBook?.testament == "NT") {
                currentTestament = "NT"
                sb.tabTestament.getTabAt(1)?.select()
            }
            refreshBooks()
        }

        dialog.show()
    }

    private fun showVerseActions(verse: Verse) {
        val ctx = requireContext()
        val dialog = BottomSheetDialog(ctx, R.style.PaperBottomSheetDialog)
        val sb = SheetVerseActionsBinding.inflate(layoutInflater)
        dialog.setContentView(sb.root)

        var ann = userDb.getAnnotation(verse.bookId, verse.chapter, verse.verse)
            ?: VerseAnnotation(verse.bookId, verse.bookName, verse.chapter, verse.verse)

        sb.tvActionRef.text = "${verse.bookName} ${verse.chapter}:${verse.verse}"
        sb.tvActionVersePreview.text = verse.text
        sb.etVerseNote.setText(ann.note)

        fun updateFavButton() {
            sb.btnToggleFav.text = if (ann.isFavorite) "Quitar fav." else "Favorito"
            sb.btnToggleFav.setIconResource(
                if (ann.isFavorite) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark_outline
            )
        }
        updateFavButton()

        val swatches = listOf(
            sb.swYellow to VerseAnnotation.HIGHLIGHT_YELLOW,
            sb.swGreen to VerseAnnotation.HIGHLIGHT_GREEN,
            sb.swBlue to VerseAnnotation.HIGHLIGHT_BLUE,
            sb.swRose to VerseAnnotation.HIGHLIGHT_ROSE,
            sb.swLavender to VerseAnnotation.HIGHLIGHT_LAVENDER
        )
        fun renderSwatches() {
            val density = resources.displayMetrics.density
            swatches.forEach { (view, code) ->
                val selected = ann.highlightColor == code
                view.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(ContextCompat.getColor(ctx, VerseAdapter.swatchColorRes(code)))
                    if (selected) {
                        setStroke((3 * density).toInt(), ContextCompat.getColor(ctx, R.color.accent_sepia_dark))
                    } else {
                        setStroke((1 * density).toInt(), ContextCompat.getColor(ctx, R.color.paper_divider))
                    }
                }
            }
        }
        renderSwatches()

        swatches.forEach { (view, code) ->
            view.setOnClickListener {
                ann = ann.copy(highlightColor = code)
                userDb.saveAnnotation(ann)
                adapter.updateAnnotation(ann)
                renderSwatches()
            }
        }

        sb.btnClearHighlight.setOnClickListener {
            ann = ann.copy(highlightColor = VerseAnnotation.HIGHLIGHT_NONE)
            userDb.saveAnnotation(ann)
            adapter.updateAnnotation(ann)
            renderSwatches()
        }

        sb.btnToggleFav.setOnClickListener {
            ann = ann.copy(isFavorite = !ann.isFavorite)
            userDb.saveAnnotation(ann)
            adapter.updateAnnotation(ann)
            updateFavButton()
            Toast.makeText(
                ctx,
                if (ann.isFavorite) "Añadido a favoritos" else "Quitado de favoritos",
                Toast.LENGTH_SHORT
            ).show()
        }

        sb.btnSaveNote.setOnClickListener {
            ann = ann.copy(note = sb.etVerseNote.text?.toString()?.trim() ?: "")
            userDb.saveAnnotation(ann)
            adapter.updateAnnotation(ann)
            Toast.makeText(ctx, "Nota guardada", Toast.LENGTH_SHORT).show()
            dialog.dismiss()
        }

        val shareBody = "«${verse.text}»\n— ${verse.bookName} ${verse.chapter}:${verse.verse} (${repo.activeTranslationLabel()})"
        sb.btnCopyVerse.setOnClickListener {
            val cb = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cb.setPrimaryClip(ClipData.newPlainText("Versículo", shareBody))
            Toast.makeText(ctx, "Versículo copiado", Toast.LENGTH_SHORT).show()
            dialog.dismiss()
        }

        sb.btnShareVerse.setOnClickListener {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, shareBody)
            }
            startActivity(Intent.createChooser(intent, "Compartir versículo"))
            dialog.dismiss()
        }

        sb.btnReadFromHere.setOnClickListener {
            val idx = currentVerses.indexOfFirst { it.verse == verse.verse }.coerceAtLeast(0)
            dialog.dismiss()
            startOrToggleTtsFrom(idx)
        }

        dialog.show()
    }

    private fun showSettingsSheet() {
        val ctx = requireContext()
        val dialog = BottomSheetDialog(ctx, R.style.PaperBottomSheetDialog)
        val sb = SheetSettingsBinding.inflate(layoutInflater)
        dialog.setContentView(sb.root)

        fun updateLabels() {
            sb.tvFontSizeLabel.text = "${prefs.fontSizeSp.toInt()} pt"
            sb.btnSerif.isEnabled = !prefs.useSerif
            sb.btnSans.isEnabled = prefs.useSerif
            sb.btnSerif.alpha = if (prefs.useSerif) 1f else 0.7f
            sb.btnSans.alpha = if (!prefs.useSerif) 1f else 0.7f
            sb.tvActiveTranslation.text = "Traducción activa: ${repo.activeTranslationLabel()}"
            sb.btnRestoreDefault.visibility = if (repo.isCustomActive()) View.VISIBLE else View.GONE
        }
        updateLabels()

        sb.btnFontMinus.setOnClickListener {
            prefs.fontSizeSp -= 1f
            adapter.updateStyle(prefs.fontSizeSp, prefs.useSerif)
            updateLabels()
        }
        sb.btnFontPlus.setOnClickListener {
            prefs.fontSizeSp += 1f
            adapter.updateStyle(prefs.fontSizeSp, prefs.useSerif)
            updateLabels()
        }
        sb.btnSerif.setOnClickListener {
            prefs.useSerif = true
            adapter.updateStyle(prefs.fontSizeSp, prefs.useSerif)
            updateLabels()
        }
        sb.btnSans.setOnClickListener {
            prefs.useSerif = false
            adapter.updateStyle(prefs.fontSizeSp, prefs.useSerif)
            updateLabels()
        }

        fun setTone(tone: PaperTone) {
            prefs.paperTone = tone
            (activity as? MainActivity)?.applyPaperToneGlobally()
            applyPaperTone()
        }
        sb.btnToneWarm.setOnClickListener { setTone(PaperTone.WARM) }
        sb.btnToneIvory.setOnClickListener { setTone(PaperTone.IVORY) }
        sb.btnToneCream.setOnClickListener { setTone(PaperTone.CREAM) }

        sb.tvAttributionLink.setOnClickListener {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://sonidodevida.com")))
            } catch (_: Exception) {
                Toast.makeText(ctx, "https://sonidodevida.com", Toast.LENGTH_LONG).show()
            }
        }

        sb.btnImportJson.setOnClickListener {
            dialog.dismiss()
            (activity as? MainActivity)?.launchBibleJsonPicker()
        }

        sb.btnRestoreDefault.setOnClickListener {
            repo.useBuiltIn()
            reloadAfterBibleChange()
            updateLabels()
            Toast.makeText(ctx, "Volviste a RV-SDV (integrada)", Toast.LENGTH_SHORT).show()
        }

        dialog.show()
    }

    // --- Text to Speech (TTS) ---
    private fun ensureTts(onReady: () -> Unit) {
        if (tts != null && ttsReady) {
            onReady()
            return
        }
        if (tts == null) {
            tts = TextToSpeech(requireContext()) { status ->
                if (_b == null) return@TextToSpeech
                if (status == TextToSpeech.SUCCESS) {
                    val engine = tts ?: return@TextToSpeech
                    val candidates = listOf(Locale("es", "CO"), Locale("es", "MX"), Locale("es", "ES"), Locale("es"))
                    for (loc in candidates) {
                        val r = engine.setLanguage(loc)
                        if (r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED) break
                    }
                    engine.setSpeechRate(prefs.ttsSpeed)
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {}
                        override fun onDone(utteranceId: String?) {
                            activity?.runOnUiThread {
                                if (_b != null && ttsPlaying) {
                                    if (ttsIndex + 1 < currentVerses.size) {
                                        ttsIndex++
                                        speakCurrentVerse()
                                    } else {
                                        stopTts()
                                    }
                                }
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            activity?.runOnUiThread {
                                if (_b != null) stopTts()
                            }
                        }
                    })
                    ttsReady = true
                    activity?.runOnUiThread {
                        if (_b != null) {
                            val startAt = pendingStartIndex
                            pendingStartIndex = null
                            if (startAt != null) {
                                ttsIndex = startAt
                                ttsPlaying = true
                                b.ttsBar.visibility = View.VISIBLE
                                speakCurrentVerse()
                            }
                        }
                    }
                } else {
                    activity?.runOnUiThread {
                        Toast.makeText(
                            requireContext(),
                            "No se pudo iniciar la lectura en voz alta en este dispositivo.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }
    }

    private fun startOrToggleTtsFrom(index: Int) {
        if (currentVerses.isEmpty()) return
        val safeIdx = index.coerceIn(0, currentVerses.lastIndex)
        if (!ttsReady) {
            pendingStartIndex = safeIdx
            b.ttsBar.visibility = View.VISIBLE
            b.tvTtsStatus.text = "Preparando voz..."
            ensureTts {}
            return
        }
        ttsIndex = safeIdx
        ttsPlaying = true
        b.ttsBar.visibility = View.VISIBLE
        speakCurrentVerse()
    }

    private fun speakCurrentVerse() {
        if (currentVerses.isEmpty() || ttsIndex !in currentVerses.indices) return
        val v = currentVerses[ttsIndex]
        b.tvTtsStatus.text = "${v.bookName} ${v.chapter}:${v.verse}"
        b.btnTtsPlayPause.setImageResource(R.drawable.ic_pause)
        adapter.setTtsVerse(v.verse)
        (b.rvVerses.layoutManager as? LinearLayoutManager)?.scrollToPositionWithOffset(ttsIndex, 180)
        tts?.setSpeechRate(prefs.ttsSpeed)
        tts?.speak(v.text, TextToSpeech.QUEUE_FLUSH, null, "v_${v.verse}")
    }

    private fun toggleTtsPlayPause() {
        if (!ttsReady) return
        if (ttsPlaying) {
            ttsPlaying = false
            tts?.stop()
            b.btnTtsPlayPause.setImageResource(R.drawable.ic_play)
        } else {
            ttsPlaying = true
            speakCurrentVerse()
        }
    }

    private fun stepTts(delta: Int) {
        if (currentVerses.isEmpty()) return
        ttsIndex = (ttsIndex + delta).coerceIn(0, currentVerses.lastIndex)
        if (ttsPlaying) speakCurrentVerse() else {
            val v = currentVerses[ttsIndex]
            b.tvTtsStatus.text = "${v.bookName} ${v.chapter}:${v.verse}"
            adapter.setTtsVerse(v.verse)
        }
    }

    private fun cycleTtsSpeed() {
        val cur = speeds.indexOfFirst { kotlin.math.abs(it - prefs.ttsSpeed) < 0.05f }
        val next = speeds[(cur + 1) % speeds.size]
        prefs.ttsSpeed = next
        b.btnTtsSpeed.text = "${next}x"
        tts?.setSpeechRate(next)
        if (ttsPlaying) speakCurrentVerse()
    }

    fun stopTts() {
        ttsPlaying = false
        pendingStartIndex = null
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        _b?.ttsBar?.visibility = View.GONE
        if (::adapter.isInitialized) adapter.setTtsVerse(null)
    }

    override fun onDestroyView() {
        stopTts()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        ttsReady = false
        _b = null
        super.onDestroyView()
    }

    // Inner small adapters for Book Picker
    private class BookListAdapter(
        private val onClick: (Book) -> Unit
    ) : RecyclerView.Adapter<BookListAdapter.VH>() {
        private var items: List<Book> = emptyList()
        fun submit(list: List<Book>) {
            items = list
            notifyDataSetChanged()
        }
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
            VH(ItemBookBinding.inflate(LayoutInflater.from(parent.context), parent, false))
        override fun onBindViewHolder(holder: VH, position: Int) {
            val bk = items[position]
            holder.b.tvBookName.text = bk.name
            holder.b.tvBookChapters.text = "${bk.chapters} cap."
            holder.b.root.setOnClickListener { onClick(bk) }
        }
        override fun getItemCount(): Int = items.size
        class VH(val b: ItemBookBinding) : RecyclerView.ViewHolder(b.root)
    }

    private class ChapterGridAdapter(
        private val count: Int,
        private val onClick: (Int) -> Unit
    ) : RecyclerView.Adapter<ChapterGridAdapter.VH>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
            VH(ItemChapterCellBinding.inflate(LayoutInflater.from(parent.context), parent, false))
        override fun onBindViewHolder(holder: VH, position: Int) {
            val ch = position + 1
            holder.b.tvChapterNum.text = "$ch"
            holder.b.tvChapterNum.setOnClickListener { onClick(ch) }
        }
        override fun getItemCount(): Int = count
        class VH(val b: ItemChapterCellBinding) : RecyclerView.ViewHolder(b.root)
    }
}
