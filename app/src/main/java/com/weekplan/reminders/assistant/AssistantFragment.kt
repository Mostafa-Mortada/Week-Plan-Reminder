package com.weekplan.reminders.assistant

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.weekplan.reminders.R
import com.weekplan.reminders.data.AppGraph
import com.weekplan.reminders.ui.NeoFrameLayout
import com.weekplan.reminders.ui.NeoLinearLayout
import com.weekplan.reminders.ui.NeoTextView
import kotlinx.coroutines.launch

class AssistantFragment : Fragment(R.layout.fragment_assistant) {

    // Scoped to the activity so a reply that is still loading survives switching tabs.
    private val viewModel: ChatViewModel by activityViewModels {
        ChatViewModel.Factory(AppGraph.chatRepository, AppGraph.llmClient, AppGraph.eventRepository)
    }

    private var voiceController: VoiceChatController? = null
    private var isListening = false
    private var voiceBaseText = ""
    private var chatInput: EditText? = null

    private val recordAudioPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            voiceBaseText = chatInput?.text?.toString().orEmpty().trim()
            voiceController?.startListening(viewModel.state.value.voiceLocale)
        } else {
            context?.let {
                Toast.makeText(it, R.string.assistant_voice_permission_denied, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val fallbackSpeechLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@registerForActivityResult
        val spoken = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
            .orEmpty()
        val merged = VoiceLanguage.mergeInputText(voiceBaseText, spoken)
        chatInput?.let { edit ->
            edit.setText(merged)
            edit.setSelection(merged.length)
        }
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
        val voiceLang = view.findViewById<NeoTextView>(R.id.chat_voice_lang)
        val listeningChip = view.findViewById<NeoTextView>(R.id.chat_listening)
        val micBtn = view.findViewById<NeoFrameLayout>(R.id.chat_mic)
        val micIcon = view.findViewById<ImageView>(R.id.chat_mic_icon)
        val input = view.findViewById<EditText>(R.id.chat_input)
        chatInput = input
        val sendBtn = view.findViewById<NeoTextView>(R.id.chat_send)
        val clearBtn = view.findViewById<NeoTextView>(R.id.chat_clear)

        val paper = requireContext().getColor(R.color.wp_paper)
        val green = requireContext().getColor(R.color.wp_green)
        val pink = requireContext().getColor(R.color.wp_pink)

        fun updateVoiceUi() {
            val state = viewModel.state.value

            listeningChip.visibility = if (isListening) View.VISIBLE else View.GONE
            micBtn.neoFill = if (isListening) pink else paper
            micBtn.alpha = if (!isListening && state.isSending) 0.5f else 1f
            micIcon.setImageResource(if (isListening) R.drawable.ic_stop else R.drawable.ic_mic)
            micBtn.contentDescription = getString(
                if (isListening) R.string.assistant_cd_mic_stop else R.string.assistant_cd_mic_start,
            )

            when (state.voiceLocale) {
                VoiceLocale.ENGLISH -> {
                    voiceLang.setText(R.string.assistant_voice_lang_en)
                    voiceLang.neoFill = paper
                }
                VoiceLocale.ARABIC -> {
                    voiceLang.setText(R.string.assistant_voice_lang_ar)
                    voiceLang.neoFill = green
                }
            }
        }

        fun applySpokenText(spoken: String) {
            val merged = VoiceLanguage.mergeInputText(voiceBaseText, spoken)
            input.setText(merged)
            input.setSelection(merged.length)
        }

        val controller = VoiceChatController(
            context = requireContext(),
            onListeningChanged = { active ->
                isListening = active
                updateVoiceUi()
            },
            onPartialText = ::applySpokenText,
            onFinalText = ::applySpokenText,
            onVoiceMessage = { messageRes ->
                context?.let { Toast.makeText(it, messageRes, Toast.LENGTH_SHORT).show() }
            },
        )
        voiceController = controller

        val adapter = ChatAdapter()
        list.layoutManager = LinearLayoutManager(requireContext())
        list.adapter = adapter

        sendBtn.setOnClickListener {
            val text = input.text.toString()
            if (text.isBlank() || viewModel.state.value.isSending) return@setOnClickListener
            controller.stopListening()
            viewModel.send(text)
            input.text = null
        }
        micBtn.setOnClickListener {
            if (isListening) {
                controller.stopListening()
                return@setOnClickListener
            }
            if (viewModel.state.value.isSending) return@setOnClickListener

            voiceBaseText = input.text.toString().trim()
            if (controller.isInlineRecognitionAvailable()) {
                val hasPermission = ContextCompat.checkSelfPermission(
                    requireContext(),
                    Manifest.permission.RECORD_AUDIO,
                ) == PackageManager.PERMISSION_GRANTED
                if (hasPermission) {
                    controller.startListening(viewModel.state.value.voiceLocale)
                } else {
                    recordAudioPermission.launch(Manifest.permission.RECORD_AUDIO)
                }
            } else {
                val intent = VoiceChatController.createRecognitionIntent(
                    locale = viewModel.state.value.voiceLocale,
                    prompt = getString(R.string.assistant_voice_prompt),
                )
                try {
                    fallbackSpeechLauncher.launch(intent)
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(requireContext(), R.string.assistant_voice_unavailable, Toast.LENGTH_SHORT).show()
                }
            }
        }
        voiceLang.setOnClickListener {
            if (isListening) controller.stopListening()
            viewModel.toggleVoiceLocale()
        }
        retryBtn.setOnClickListener { viewModel.retry() }
        clearBtn.setOnClickListener {
            controller.stopListening()
            viewModel.clearHistory()
        }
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
            updateVoiceUi()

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

    override fun onStop() {
        voiceController?.stopListening()
        super.onStop()
    }

    override fun onDestroyView() {
        chatInput = null
        voiceController?.release()
        voiceController = null
        isListening = false
        super.onDestroyView()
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
