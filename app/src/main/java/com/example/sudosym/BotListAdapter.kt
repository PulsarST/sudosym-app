package com.example.sudosym

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.sudosym.databinding.ItemBotBinding

internal class BotListAdapter(private val showToken: (OwnedBotDto) -> Unit) :
    ListAdapter<OwnedBotDto, BotListAdapter.Holder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(ItemBotBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val bot = getItem(position)
        holder.binding.botName.text = bot.username
        holder.binding.root.setOnClickListener { showToken(bot) }
    }

    class Holder(val binding: ItemBotBinding) : RecyclerView.ViewHolder(binding.root)

    private object Diff : DiffUtil.ItemCallback<OwnedBotDto>() {
        override fun areItemsTheSame(old: OwnedBotDto, new: OwnedBotDto) = old.id == new.id
        override fun areContentsTheSame(old: OwnedBotDto, new: OwnedBotDto) =
            old.username == new.username && old.token == new.token
    }
}
