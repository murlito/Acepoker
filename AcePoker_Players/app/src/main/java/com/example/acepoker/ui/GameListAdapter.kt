package com.example.acepoker.ui

import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.acepoker.databinding.ItemGameBinding
import java.nio.charset.StandardCharsets

class GameListAdapter(
    private val onItemClick: (NsdServiceInfo) -> Unit
) : RecyclerView.Adapter<GameListAdapter.GameViewHolder>() {

    private val services = mutableListOf<NsdServiceInfo>()

    fun addService(service: NsdServiceInfo) {
        if (services.none { it.serviceName == service.serviceName }) {
            services.add(service)
            notifyItemInserted(services.size - 1)
        }
    }

    fun clear() {
        services.clear()
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): GameViewHolder {
        val binding = ItemGameBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return GameViewHolder(binding)
    }

    override fun onBindViewHolder(holder: GameViewHolder, position: Int) {
        holder.bind(services[position])
    }

    override fun getItemCount(): Int = services.size

    inner class GameViewHolder(private val binding: ItemGameBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(service: NsdServiceInfo) {
            binding.tvGameName.text = service.serviceName

            val tableCodeBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                service.attributes["table_code"]
            } else {
                @Suppress("DEPRECATION")
                service.attributes["table_code"]
            }

            val tableCode = tableCodeBytes?.toString(StandardCharsets.UTF_8) ?: "N/A"
            binding.tvTableCode.text = "Code: $tableCode"

            itemView.setOnClickListener { onItemClick(service) }
        }
    }
}