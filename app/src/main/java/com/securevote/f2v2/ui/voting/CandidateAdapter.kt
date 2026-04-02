package com.securevote.f2v2.ui.voting

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import com.google.android.material.card.MaterialCardView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.securevote.f2v2.R
import com.securevote.f2v2.data.model.Candidate

class CandidateAdapter(
    private val onSelect: (Candidate) -> Unit
) : ListAdapter<Candidate, CandidateAdapter.CandidateViewHolder>(CandidateDiffCallback()) {

    private var selectedId: String? = null

    fun setSelectedId(id: String?) {
        val oldId = selectedId
        selectedId = id
        currentList.indexOfFirst { it.id == oldId }.takeIf { it >= 0 }?.let { notifyItemChanged(it) }
        currentList.indexOfFirst { it.id == id }.takeIf { it >= 0 }?.let { notifyItemChanged(it) }
    }

    inner class CandidateViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val card: MaterialCardView = view.findViewById(R.id.cardCandidate)
        val tvSymbol: TextView = view.findViewById(R.id.tvSymbol)
        val tvName: TextView = view.findViewById(R.id.tvCandidateName)
        val tvParty: TextView = view.findViewById(R.id.tvParty)
        val ivSelected: ImageView = view.findViewById(R.id.ivSelected)

        fun bind(candidate: Candidate) {
            tvSymbol.text = candidate.symbol
            tvName.text = candidate.name
            tvParty.text = candidate.party
            val isSelected = candidate.id == selectedId
            ivSelected.visibility = if (isSelected) View.VISIBLE else View.INVISIBLE
            card.strokeWidth = if (isSelected) 4 else 0
            card.setOnClickListener { onSelect(candidate) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CandidateViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_candidate, parent, false)
        return CandidateViewHolder(view)
    }

    override fun onBindViewHolder(holder: CandidateViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class CandidateDiffCallback : DiffUtil.ItemCallback<Candidate>() {
        override fun areItemsTheSame(oldItem: Candidate, newItem: Candidate) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Candidate, newItem: Candidate) = oldItem == newItem
    }
}
