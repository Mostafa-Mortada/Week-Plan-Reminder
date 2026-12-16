package com.weekplan.reminders.assistant

import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.weekplan.reminders.R
import com.weekplan.reminders.data.AppGraph
import com.weekplan.reminders.ui.NeoLinearLayout
import com.weekplan.reminders.ui.NeoTextView
import kotlinx.coroutines.launch

class AssistantFragment : Fragment(R.layout.fragment_assistant) {

    // Scoped to the activity so a reply that is still loading survives switching tabs.
    private val viewModel: ChatViewModel by activityViewModels {
        ChatViewModel.Factory(AppGraph.chatRepository, AppGraph.llmClient, AppGraph.eventRepository)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val list = view.findViewById<RecyclerView>(R.id.chat_list)
        val emptyCard = view.findViewById<NeoLinearLayout>(R.id.chat_empty)
        val errorCard = view.findViewById<NeoLinearLayout>(R.id.chat_error)
        val errorText = view.findViewById<TextView>(R.id.chat_error_text)
        val retryBtn = view.findViewById<NeoTextView>(R.id.chat_retry)
        val confirmCard = view.findViewById<NeoLinearLayout>(R.id.chat_confirm)
        val confirmTitle = view.findViewById<TextView>(R.id.chat_confirm_title)
        val confirmEvent = view.findViewById<TextView>(R.id.chat_confirm_event)
        val confirmDetails = view.findViewById<TextView>(R.id.chat_confirm_details)
        val confirmYes = view.findViewById<NeoTextView>(R.id.chat_confirm_yes)
        val confirmNo = view.findViewById<NeoTextView>(R.id.chat_confirm_no)
        val thinking = view.findViewById<NeoTextView>(R.id.chat_thinking)
        val input = view.findViewById<EditText>(R.id.chat_input)
        val sendBtn = view.findViewById<NeoTextView>(R.id.chat_send)
        val clearBtn = view.findViewById<NeoTextView>(R.id.chat_clear)

        val adapter = ChatAdapter()
        list.layoutManager = LinearLayoutManager(requireContext())
        list.adapter = adapter

        sendBtn.setOnClickListener {
            val text = input.text.toString()
            if (text.isBlank() || viewModel.state.value.isSending) return@setOnClickListener
            viewModel.send(text)
            input.text = null
        }
        retryBtn.setOnClickListener { viewModel.retry() }
        clearBtn.setOnClickListener { viewModel.clearHistory() }
        confirmYes.setOnClickListener { viewModel.confirmPending() }
        confirmNo.setOnClickListener { viewModel.declinePending() }

        var shownCount = 0
        fun render(state: ChatUiState) {
            adapter.submitList(state.messages) {
                // Jump to the newest message only when one was actually added.
                if (state.messages.size != shownCount) {
                    shownCount = state.messages.size
                    if (shownCount > 0) list.scrollToPosition(shownCount - 1)
                }
            }

            val pending = state.pending
            emptyCard.visibility =
                if (state.messages.isEmpty() && !state.isSending) View.VISIBLE else View.GONE
            thinking.visibility = if (state.isSending && pending == null) View.VISIBLE else View.GONE
            sendBtn.alpha = if (state.isSending) 0.5f else 1f

            confirmCard.visibility = if (pending != null) View.VISIBLE else View.GONE
            if (pending != null) {
                confirmTitle.setText(
                    when (pending.kind) {
                        PendingKind.UPDATE -> R.string.assistant_confirm_update
                        PendingKind.DELETE -> R.string.assistant_confirm_delete
                    },
                )
                confirmEvent.text = pending.eventTitle
                confirmDetails.text = pending.details.joinToString("\n")
            }

            val error = state.error
            errorCard.visibility = if (error != null) View.VISIBLE else View.GONE
            if (error != null) {
                errorText.setText(error.messageRes())
                retryBtn.visibility = if (error == ChatError.NO_KEY) View.GONE else View.VISIBLE
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect(::render)
            }
        }
    }

    private fun ChatError.messageRes(): Int = when (this) {
        ChatError.NO_KEY -> R.string.assistant_error_no_key
        ChatError.NETWORK -> R.string.assistant_error_network
        ChatError.RATE_LIMITED -> R.string.assistant_error_rate_limited
        ChatError.API -> R.string.assistant_error_api
        ChatError.BAD_RESPONSE -> R.string.assistant_error_bad_response
        ChatError.UNKNOWN -> R.string.assistant_error_unknown
    }
}