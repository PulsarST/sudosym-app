package com.example.sudosym

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.sudosym.databinding.ItemChatBinding

class ChatListAdapter(private val onChatClick: (ChatDto) -> Unit) :
    ListAdapter<ChatDto, ChatListAdapter.Holder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(ItemChatBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val chat = getItem(position)
        holder.binding.chatName.text = if (chat.botId == null) {
            chat.name
        } else {
            holder.itemView.context.getString(R.string.bot_chat_name, chat.name)
        }
        holder.binding.root.setOnClickListener { onChatClick(chat) }
    }

    class Holder(val binding: ItemChatBinding) : RecyclerView.ViewHolder(binding.root)

    private object Diff : DiffUtil.ItemCallback<ChatDto>() {
        override fun areItemsTheSame(old: ChatDto, new: ChatDto) = old.id == new.id
        override fun areContentsTheSame(old: ChatDto, new: ChatDto) = old == new
    }
}
