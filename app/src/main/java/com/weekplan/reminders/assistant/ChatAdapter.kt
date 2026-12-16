package com.weekplan.reminders.assistant

import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.weekplan.reminders.R
import com.weekplan.reminders.data.model.ChatMessage
import com.weekplan.reminders.data.model.ChatRole
import com.weekplan.reminders.ui.NeoLinearLayout
import kotlin.math.roundToInt

class ChatAdapter : ListAdapter<ChatMessage, ChatAdapter.Holder>(Diff) {

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val bubble: NeoLinearLayout = view.findViewById(R.id.chat_bubble)
        val author: TextView = view.findViewById(R.id.chat_author)
        val text: TextView = view.findViewById(R.id.chat_text)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_chat_message, parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = getItem(position)
        val isUser = item.role == ChatRole.USER
        val context = holder.itemView.context

        holder.text.text = item.content
        holder.author.setText(if (isUser) R.string.assistant_author_you else R.string.assistant_author_ai)
        holder.bubble.neoFill = ContextCompat.getColor(
            context,
            if (isUser) R.color.wp_yellow else R.color.wp_paper,
        )

        // User bubbles hug the right edge, assistant bubbles the left; the opposite side keeps a gap.
        val inset = (BUBBLE_INSET_DP * context.resources.displayMetrics.density).roundToInt()
        val params = holder.bubble.layoutParams as FrameLayout.LayoutParams
        params.gravity = if (isUser) Gravity.END else Gravity.START
        params.marginStart = if (isUser) inset else 0
        params.marginEnd = if (isUser) 0 else inset
        holder.bubble.layoutParams = params
    }

    private object Diff : DiffUtil.ItemCallback<ChatMessage>() {
        override fun areItemsTheSame(old: ChatMessage, new: ChatMessage) = old.id == new.id
        override fun areContentsTheSame(old: ChatMessage, new: ChatMessage) = old == new
    }

    private companion object {
        const val BUBBLE_INSET_DP = 48
    }
}