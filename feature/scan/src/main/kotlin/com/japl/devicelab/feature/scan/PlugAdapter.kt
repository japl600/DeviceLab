package com.japl.devicelab.feature.scan

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.japl.devicelab.domain.NearbyPlug
import com.japl.devicelab.feature.scan.databinding.ItemPlugBinding

class PlugAdapter(private val onClick: (NearbyPlug) -> Unit) : ListAdapter<NearbyPlug, PlugAdapter.ViewHolder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        ViewHolder(ItemPlugBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: ViewHolder, position: Int) = holder.bind(getItem(position))

    inner class ViewHolder(private val binding: ItemPlugBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(plug: NearbyPlug) = with(binding) {
            val context = root.context
            nameText.text = plug.name ?: context.getString(R.string.unnamed_device)
            addressText.text = plug.address
            rssiText.text = context.getString(R.string.rssi, plug.rssi)
            root.setOnClickListener { onClick(plug) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<NearbyPlug>() {
        override fun areItemsTheSame(old: NearbyPlug, new: NearbyPlug) = old.address == new.address
        override fun areContentsTheSame(old: NearbyPlug, new: NearbyPlug) = old == new
    }
}
