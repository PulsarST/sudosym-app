package com.example.sudosym

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.sudosym.databinding.ItemDateHeaderBinding
import com.example.sudosym.databinding.ItemMessageInBinding
import com.example.sudosym.databinding.ItemMessageOutBinding

class MessageAdapter(
    private val myId: String,
    private val nameOf: (MessageDto) -> String,
    private val onLongClick: (MessageDto) -> Unit
) : ListAdapter<ChatItem, RecyclerView.ViewHolder>(Diff) {

    override fun getItemViewType(position: Int): Int = when (val item = getItem(position)) {
        is ChatItem.DateHeader -> TYPE_DATE
        is ChatItem.Message -> if (item.value.ownerId == myId) TYPE_OUT else TYPE_IN
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_OUT -> OutHolder(ItemMessageOutBinding.inflate(inflater, parent, false))
            TYPE_IN -> InHolder(ItemMessageInBinding.inflate(inflater, parent, false))
            else -> DateHolder(ItemDateHeaderBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val item = getItem(position)
        when (holder) {
            is OutHolder -> {
                val message = item as ChatItem.Message
                holder.b.tvText.text = message.value.content
                bindMeta(holder.b.tvMeta, message)
                holder.b.bubble.setOnLongClickListener { onLongClick(message.value); true }
            }
            is InHolder -> {
                val message = item as ChatItem.Message
                holder.b.tvSender.text = nameOf(message.value)
                holder.b.tvText.text = message.value.content
                bindMeta(holder.b.tvMeta, message)
            }
            is DateHolder -> holder.b.dateLabel.text = (item as ChatItem.DateHeader).label
        }
    }

    private fun bindMeta(view: TextView, message: ChatItem.Message) {
        view.text = when {
            message.value.modifiedTime == null -> message.time
            message.time.isEmpty() -> view.context.getString(R.string.edited)
            else -> view.context.getString(R.string.edited_at, message.time)
        }
        view.isVisible = view.text.isNotEmpty()
    }

    private class OutHolder(val b: ItemMessageOutBinding) : RecyclerView.ViewHolder(b.root)
    private class InHolder(val b: ItemMessageInBinding) : RecyclerView.ViewHolder(b.root)
    private class DateHolder(val b: ItemDateHeaderBinding) : RecyclerView.ViewHolder(b.root) {
        init {
            ViewCompat.setAccessibilityHeading(b.dateLabel, true)
        }
    }

    private companion object {
        const val TYPE_OUT = 0
        const val TYPE_IN = 1
        const val TYPE_DATE = 2
        val Diff = object : DiffUtil.ItemCallback<ChatItem>() {
            override fun areItemsTheSame(old: ChatItem, new: ChatItem): Boolean = when (old) {
                is ChatItem.Message -> new is ChatItem.Message && old.value.id == new.value.id
                is ChatItem.DateHeader -> new is ChatItem.DateHeader &&
                    old.firstMessageId == new.firstMessageId
            }

            override fun areContentsTheSame(old: ChatItem, new: ChatItem) = old == new
        }
    }
}
