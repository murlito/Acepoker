package com.example.pokerdealer.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.pokerdealer.databinding.ItemRequestBinding
import com.example.pokerdealer.sync.JoinRequest

class RequestsAdapter(
    private val onApprove: (JoinRequest) -> Unit,
    private val onReject: (JoinRequest) -> Unit
) : ListAdapter<JoinRequest, RequestsAdapter.RequestViewHolder>(RequestDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RequestViewHolder {
        val binding = ItemRequestBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return RequestViewHolder(binding, onApprove, onReject)
    }

    override fun onBindViewHolder(holder: RequestViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class RequestViewHolder(
        private val binding: ItemRequestBinding,
        private val onApprove: (JoinRequest) -> Unit,
        private val onReject: (JoinRequest) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(request: JoinRequest) {
            // Теперь эта строка будет работать, так как ID в XML правильный
            binding.tvRequestInfo.text = "Player '${request.name}' (${request.stack}) wants to join..."
            binding.btnApprove.setOnClickListener { onApprove(request) }
            binding.btnReject.setOnClickListener { onReject(request) }
        }
    }
}

class RequestDiffCallback : DiffUtil.ItemCallback<JoinRequest>() {
    override fun areItemsTheSame(oldItem: JoinRequest, newItem: JoinRequest): Boolean {
        return oldItem.id == newItem.id
    }

    override fun areContentsTheSame(oldItem: JoinRequest, newItem: JoinRequest): Boolean {
        return oldItem == newItem
    }
}