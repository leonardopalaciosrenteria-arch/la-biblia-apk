package com.labiblia.rv

import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.SpannableString
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.BackgroundColorSpan
import android.text.style.StyleSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.labiblia.rv.databinding.FragmentSearchBinding
import com.labiblia.rv.databinding.ItemSearchHitBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SearchFragment : Fragment() {

    private var _b: FragmentSearchBinding? = null
    private val b get() = _b!!

    private lateinit var repo: BibleRepository
    private lateinit var prefs: Prefs
    private lateinit var adapter: SearchAdapter

    private var testamentFilter: String? = null
    private var searchJob: Job? = null
    private var currentDirectRef: PassageRef? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _b = FragmentSearchBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        repo = BibleRepository.get(requireContext())
        prefs = Prefs(requireContext())

        adapter = SearchAdapter { hit ->
            (activity as? MainActivity)?.openPassage(hit.bookId, hit.chapter, hit.verse)
        }
        b.rvSearchResults.layoutManager = LinearLayoutManager(requireContext())
        b.rvSearchResults.adapter = adapter

        b.btnClearSearch.setOnClickListener {
            b.etSearch.setText("")
        }

        b.cardDirectJump.setOnClickListener {
            currentDirectRef?.let { ref ->
                (activity as? MainActivity)?.openPassage(ref.bookId, ref.chapter, ref.verse)
            }
        }

        b.chipGroupScope.setOnCheckedStateChangeListener { _, checkedIds ->
            testamentFilter = when {
                checkedIds.contains(R.id.chipAT) -> "AT"
                checkedIds.contains(R.id.chipNT) -> "NT"
                else -> null
            }
            triggerSearch(b.etSearch.text?.toString() ?: "")
        }

        b.etSearch.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                triggerSearch(b.etSearch.text?.toString() ?: "", immediate = true)
                true
            } else false
        }

        b.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val q = s?.toString() ?: ""
                b.btnClearSearch.visibility = if (q.isNotEmpty()) View.VISIBLE else View.GONE
                triggerSearch(q)
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        applyPaperTone()
    }

    fun applyPaperTone() {
        val tone = prefs.paperTone
        _b?.searchRoot?.setBackgroundColor(ContextCompat.getColor(requireContext(), tone.bgRes))
    }

    private fun triggerSearch(raw: String, immediate: Boolean = false) {
        searchJob?.cancel()
        val q = raw.trim()
        if (q.length < 2) {
            currentDirectRef = null
            b.cardDirectJump.visibility = View.GONE
            b.tvSearchCount.visibility = View.GONE
            b.tvSearchEmpty.visibility = View.VISIBLE
            b.tvSearchEmpty.text = "Escribe una palabra (sin importar tildes) o una cita como «Salmo 23» o «Juan 3:16»."
            adapter.submit(emptyList(), "")
            return
        }

        searchJob = viewLifecycleOwner.lifecycleScope.launch {
            if (!immediate) delay(220)
            val (ref, hits) = withContext(Dispatchers.IO) {
                val books = repo.getBooks()
                val parsed = TextNorm.parseReference(q, books)
                val list = repo.search(q, testamentFilter, limit = 120)
                parsed to list
            }
            if (_b == null) return@launch

            currentDirectRef = ref
            if (ref != null) {
                b.cardDirectJump.visibility = View.VISIBLE
                b.tvDirectJumpTitle.text = if (ref.verse != null) {
                    "${ref.bookName} ${ref.chapter}:${ref.verse}"
                } else {
                    "${ref.bookName} ${ref.chapter}"
                }
            } else {
                b.cardDirectJump.visibility = View.GONE
            }

            if (hits.isEmpty()) {
                b.tvSearchCount.visibility = View.GONE
                b.tvSearchEmpty.visibility = if (ref == null) View.VISIBLE else View.GONE
                b.tvSearchEmpty.text = "No se encontraron versículos para «$q»."
            } else {
                b.tvSearchEmpty.visibility = View.GONE
                b.tvSearchCount.visibility = View.VISIBLE
                val suffix = if (hits.size >= 120) "+" else ""
                b.tvSearchCount.text = "${hits.size}$suffix resultados"
            }
            adapter.submit(hits, q)
        }
    }

    override fun onDestroyView() {
        searchJob?.cancel()
        _b = null
        super.onDestroyView()
    }

    private class SearchAdapter(
        private val onClick: (SearchHit) -> Unit
    ) : RecyclerView.Adapter<SearchAdapter.VH>() {

        private var items: List<SearchHit> = emptyList()
        private var terms: List<String> = emptyList()

        fun submit(list: List<SearchHit>, query: String) {
            items = list
            terms = TextNorm.normalize(query).split(Regex("\\s+")).filter { it.length >= 2 }
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
            VH(ItemSearchHitBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: VH, position: Int) {
            val hit = items[position]
            val ctx = holder.b.root.context
            holder.b.tvHitRef.text = "${hit.bookName} ${hit.chapter}:${hit.verse}"

            val spannable = SpannableString(hit.text)
            val normText = TextNorm.normalize(hit.text)
            val hlColor = ContextCompat.getColor(ctx, R.color.hl_yellow)
            for (t in terms) {
                var idx = normText.indexOf(t)
                while (idx >= 0) {
                    val end = (idx + t.length).coerceAtMost(spannable.length)
                    spannable.setSpan(BackgroundColorSpan(hlColor), idx, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    spannable.setSpan(StyleSpan(Typeface.BOLD), idx, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    idx = normText.indexOf(t, idx + t.length)
                }
            }
            holder.b.tvHitText.text = spannable
            holder.b.root.setOnClickListener { onClick(hit) }
        }

        override fun getItemCount(): Int = items.size

        class VH(val b: ItemSearchHitBinding) : RecyclerView.ViewHolder(b.root)
    }
}
