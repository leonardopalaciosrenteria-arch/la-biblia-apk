package com.labiblia.rv

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.labiblia.rv.databinding.FragmentPlansBinding
import com.labiblia.rv.databinding.ItemPlanCardBinding
import com.labiblia.rv.databinding.ItemPlanDayBinding
import com.labiblia.rv.databinding.SheetPlanDaysBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PlansFragment : Fragment() {

    private var _b: FragmentPlansBinding? = null
    private val b get() = _b!!

    private lateinit var repo: BibleRepository
    private lateinit var userDb: UserDataDb
    private lateinit var prefs: Prefs
    private var cachedPlans: List<ReadingPlan> = emptyList()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _b = FragmentPlansBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        repo = BibleRepository.get(requireContext())
        userDb = UserDataDb.get(requireContext())
        prefs = Prefs(requireContext())

        applyPaperTone()
        loadContent()
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (!hidden && _b != null) loadContent()
    }

    fun applyPaperTone() {
        val tone = prefs.paperTone
        _b?.plansRoot?.setBackgroundColor(ContextCompat.getColor(requireContext(), tone.bgRes))
    }

    private fun loadContent() {
        viewLifecycleOwner.lifecycleScope.launch {
            val (daily, plans) = withContext(Dispatchers.IO) {
                val dv = repo.getDailyVerse()
                val pl = ReadingPlans.buildAll(repo.getBooks())
                dv to pl
            }
            if (_b == null) return@launch
            cachedPlans = plans

            if (daily != null) {
                b.tvDailyText.text = "«${daily.text}»"
                b.tvDailyRef.text = "${daily.bookName} ${daily.chapter}:${daily.verse}"
                b.btnDailyOpen.setOnClickListener {
                    (activity as? MainActivity)?.openPassage(daily.bookId, daily.chapter, daily.verse)
                }
                b.btnDailyShare.setOnClickListener {
                    val body = "«${daily.text}»\n— ${daily.bookName} ${daily.chapter}:${daily.verse} (${repo.activeTranslationLabel()})"
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, body)
                    }
                    startActivity(Intent.createChooser(intent, "Compartir versículo del día"))
                }
            }

            renderPlanCards()
        }
    }

    private fun renderPlanCards() {
        val container = b.plansContainer
        container.removeAllViews()
        val inflater = LayoutInflater.from(requireContext())
        for (plan in cachedPlans) {
            val cb = ItemPlanCardBinding.inflate(inflater, container, false)
            val completed = userDb.getCompletedDays(plan.id)
            val pct = if (plan.totalDays > 0) (completed.size * 100) / plan.totalDays else 0

            cb.tvPlanTitle.text = plan.title
            cb.tvPlanSubtitle.text = plan.subtitle
            cb.pbPlan.progress = pct
            cb.tvPlanProgress.text = "${completed.size} de ${plan.totalDays} días completados ($pct%)"
            cb.root.setOnClickListener { showPlanDaysSheet(plan) }
            container.addView(cb.root)
        }
    }

    private fun showPlanDaysSheet(plan: ReadingPlan) {
        val ctx = requireContext()
        val dialog = BottomSheetDialog(ctx, R.style.PaperBottomSheetDialog)
        val sb = SheetPlanDaysBinding.inflate(layoutInflater)
        dialog.setContentView(sb.root)

        sb.tvPlanSheetTitle.text = plan.title
        sb.btnPlanSheetClose.setOnClickListener { dialog.dismiss() }

        val completed = userDb.getCompletedDays(plan.id).toMutableSet()
        val adapter = PlanDaysAdapter(
            days = plan.days,
            completed = completed,
            onToggle = { dayNum, checked ->
                userDb.setDayCompleted(plan.id, dayNum, checked)
                if (checked) completed.add(dayNum) else completed.remove(dayNum)
                renderPlanCards()
            },
            onOpen = { day ->
                val first = day.ranges.firstOrNull() ?: return@PlanDaysAdapter
                dialog.dismiss()
                (activity as? MainActivity)?.openPassage(first.bookId, first.startChapter, null)
            }
        )

        val lm = LinearLayoutManager(ctx)
        sb.rvPlanDays.layoutManager = lm
        sb.rvPlanDays.adapter = adapter

        // Scroll straight to the first incomplete day
        val nextIdx = plan.days.indexOfFirst { !completed.contains(it.dayNumber) }
        if (nextIdx > 0) lm.scrollToPositionWithOffset(nextIdx, 80)

        dialog.show()
    }

    override fun onDestroyView() {
        _b = null
        super.onDestroyView()
    }

    private class PlanDaysAdapter(
        private val days: List<PlanDay>,
        private val completed: Set<Int>,
        private val onToggle: (Int, Boolean) -> Unit,
        private val onOpen: (PlanDay) -> Unit
    ) : RecyclerView.Adapter<PlanDaysAdapter.VH>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
            VH(ItemPlanDayBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: VH, position: Int) {
            val day = days[position]
            holder.b.tvDayNumber.text = "Día ${day.dayNumber}"
            holder.b.tvDayTitle.text = day.title
            holder.b.cbDay.setOnCheckedChangeListener(null)
            holder.b.cbDay.isChecked = completed.contains(day.dayNumber)
            holder.b.cbDay.setOnCheckedChangeListener { _, isChecked ->
                onToggle(day.dayNumber, isChecked)
            }
            holder.b.dayTextArea.setOnClickListener { onOpen(day) }
            holder.b.btnOpenDay.setOnClickListener { onOpen(day) }
        }

        override fun getItemCount(): Int = days.size

        class VH(val b: ItemPlanDayBinding) : RecyclerView.ViewHolder(b.root)
    }
}
