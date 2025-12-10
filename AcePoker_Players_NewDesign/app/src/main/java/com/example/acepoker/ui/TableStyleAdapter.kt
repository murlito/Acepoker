package com.example.acepoker.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.acepoker.R

class TableStyleAdapter(
    private val styles: List<TableStyle>,
    private var selectedId: Int,
    private val onStyleSelected: (TableStyle) -> Unit
) : RecyclerView.Adapter<TableStyleAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val ivTablePreview: ImageView = view.findViewById(R.id.ivTablePreview)
        val tvStyleName: TextView = view.findViewById(R.id.tvTableStyleName)
        val selectedIndicator: View = view.findViewById(R.id.tableSelectedIndicator)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_table_style, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val style = styles[position]
        
        holder.tvStyleName.text = style.name
        holder.ivTablePreview.setImageResource(style.drawableResId)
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
