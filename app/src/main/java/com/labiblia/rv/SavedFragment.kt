package com.labiblia.rv

import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.labiblia.rv.databinding.FragmentSavedBinding
import com.labiblia.rv.databinding.ItemSavedEntryBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SavedFragment : Fragment() {

    private var _b: FragmentSavedBinding? = null
    private val b get() = _b!!

    private lateinit var repo: BibleRepository
    private lateinit var userDb: UserDataDb
    private lateinit var prefs: Prefs
    private lateinit var adapter: SavedAdapter
    private var filter = "all"

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _b = FragmentSavedBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        repo = BibleRepository.get(requireContext())
        userDb = UserDataDb.get(requireContext())
        prefs = Prefs(requireContext())

        adapter = SavedAdapter { entry ->
            val a = entry.annotation
            (activity as? MainActivity)?.openPassage(a.bookId, a.chapter, a.verse)
        }
        b.rvSaved.layoutManager = LinearLayoutManager(requireContext())
        b.rvSaved.adapter = adapter

        b.chipGroupSaved.setOnCheckedStateChangeListener { _, checkedIds ->
            filter = when {
                checkedIds.contains(R.id.chipSavedFav) -> "fav"
                checkedIds.contains(R.id.chipSavedHl) -> "hl"
                checkedIds.contains(R.id.chipSavedNote) -> "note"
                else -> "all"
            }
            refresh()
        }

        applyPaperTone()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (!hidden && _b != null) refresh()
    }

    fun applyPaperTone() {
        val tone = prefs.paperTone
        _b?.savedRoot?.setBackgroundColor(ContextCompat.getColor(requireContext(), tone.bgRes))
    }

    fun refresh() {
        if (_b == null) return
        viewLifecycleOwner.lifecycleScope.launch {
            val entries = withContext(Dispatchers.IO) {
                userDb.listAnnotations(filter).map { ann ->
                    val text = repo.getVerseText(ann.bookId, ann.chapter, ann.verse)
                    SavedEntry(ann, text)
                }
            }
            if (_b == null) return@launch
            b.tvSavedEmpty.visibility = if (entries.isEmpty()) View.VISIBLE else View.GONE
            adapter.submit(entries)
        }
    }

    override fun onDestroyView() {
        _b = null
        super.onDestroyView()
    }

    private class SavedAdapter(
        private val onClick: (SavedEntry) -> Unit
    ) : RecyclerView.Adapter<SavedAdapter.VH>() {

        private var items: List<SavedEntry> = emptyList()

        fun submit(list: List<SavedEntry>) {
            items = list
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
            VH(ItemSavedEntryBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: VH, position: Int) {
            val entry = items[position]
            val ann = entry.annotation
            val ctx = holder.b.root.context

            holder.b.tvSavedRef.text = "${ann.bookName} ${ann.chapter}:${ann.verse}"
            holder.b.tvSavedText.text = entry.verseText

            if (ann.highlightColor != VerseAnnotation.HIGHLIGHT_NONE) {
                holder.b.viewColorDot.visibility = View.VISIBLE
                holder.b.viewColorDot.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(ContextCompat.getColor(ctx, VerseAdapter.swatchColorRes(ann.highlightColor)))
                }
            } else {
                holder.b.viewColorDot.visibility = View.GONE
            }

            holder.b.ivSavedFav.visibility = if (ann.isFavorite) View.VISIBLE else View.GONE

            if (ann.note.isNotBlank()) {
                holder.b.tvSavedNote.visibility = View.VISIBLE
                holder.b.tvSavedNote.text = ann.note
            } else {
                holder.b.tvSavedNote.visibility = View.GONE
            }

            holder.b.root.setOnClickListener { onClick(entry) }
        }

        override fun getItemCount(): Int = items.size

        class VH(val b: ItemSavedEntryBinding) : RecyclerView.ViewHolder(b.root)
    }
}
