package com.example.acepoker.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.acepoker.R

class BadgeStyleAdapter(
    private val styles: List<BadgeStyle>,
    private var selectedId: Int,
    private val onStyleSelected: (BadgeStyle) -> Unit
) : RecyclerView.Adapter<BadgeStyleAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val badgePreview: LinearLayout = view.findViewById(R.id.badgePreview)
        val tvStyleName: TextView = view.findViewById(R.id.tvStyleName)
        val selectedIndicator: View = view.findViewById(R.id.selectedIndicator)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_badge_style, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val style = styles[position]
        
        holder.tvStyleName.text = style.name
        holder.badgePreview.setBackgroundResource(style.drawableResId)
        holder.selectedIndicator.visibility = if (style.id == selectedId) View.VISIBLE else View.GONE
        
        holder.itemView.setOnClickListener {
            val oldSelectedId = selectedId
            selectedId = style.id
            
            val oldPosition = styles.indexOfFirst { it.id == oldSelectedId }
            if (oldPosition != -1) notifyItemChanged(oldPosition)
            notifyItemChanged(position)
            
            onStyleSelected(style)
        }
    }

    override fun getItemCount() = styles.size
}
