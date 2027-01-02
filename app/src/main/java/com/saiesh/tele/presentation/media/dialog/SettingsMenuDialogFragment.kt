package com.saiesh.tele.presentation.media.dialog

import android.graphics.Color
import android.os.Bundle
import android.text.format.Formatter
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.graphics.drawable.toDrawable
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.saiesh.tele.R
import com.saiesh.tele.core.locale.LocaleHelper
import com.saiesh.tele.data.store.AppLanguage
import com.saiesh.tele.presentation.media.MediaViewModel
import kotlinx.coroutines.launch

class SettingsMenuDialogFragment : DialogFragment(R.layout.dialog_settings_menu) {
    private val mediaViewModel: MediaViewModel by activityViewModels()

    override fun onStart() {
        super.onStart()
        dialog?.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
        }
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        view.findViewById<View>(R.id.menu_overlay).setOnClickListener { dismiss() }
        val toggleFavoriteBtn = view.findViewById<TextView>(R.id.menu_toggle_favorite)
        val langButtons =
            listOf(
                AppLanguage.AUTO to (view.findViewById<TextView>(R.id.menu_lang_auto) to R.string.lang_auto),
                AppLanguage.ENGLISH to (view.findViewById<TextView>(R.id.menu_lang_en) to R.string.lang_en),
                AppLanguage.ITALIAN to (view.findViewById<TextView>(R.id.menu_lang_it) to R.string.lang_it),
                AppLanguage.SPANISH to (view.findViewById<TextView>(R.id.menu_lang_es) to R.string.lang_es),
                AppLanguage.FRENCH to (view.findViewById<TextView>(R.id.menu_lang_fr) to R.string.lang_fr),
                AppLanguage.GERMAN to (view.findViewById<TextView>(R.id.menu_lang_de) to R.string.lang_de),
            )
        val refreshBtn = view.findViewById<TextView>(R.id.menu_refresh_chats)
        val cacheInfo = view.findViewById<TextView>(R.id.menu_cache_info)
        val clearCacheBtn = view.findViewById<TextView>(R.id.menu_clear_cache)

        val currentLang = LocaleHelper.getSelectedLanguage(requireContext())
        for ((language, pair) in langButtons) {
            val (btn, labelRes) = pair
            val baseLabel = getString(labelRes)
            btn.text = if (language == currentLang) "● $baseLabel" else baseLabel
            btn.setOnClickListener {
                if (language != currentLang) {
                    LocaleHelper.setSelectedLanguage(requireContext(), language)
                    dismiss()
                    requireActivity().recreate()
                } else {
                    dismiss()
                }
            }
        }

        toggleFavoriteBtn.setOnClickListener {
            mediaViewModel.toggleFavoriteActiveChat()
            dismiss()
        }

        refreshBtn.setOnClickListener {
            mediaViewModel.refreshChats()
            dismiss()
        }
        clearCacheBtn.setOnClickListener {
            mediaViewModel.clearMediaCache()
        }

        mediaViewModel.refreshCacheSize()

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                mediaViewModel.uiState.collect { state ->
                    val activeChat = mediaViewModel.getActiveChatItem()
                    if (activeChat == null) {
                        toggleFavoriteBtn.visibility = View.GONE
                    } else {
                        toggleFavoriteBtn.visibility = View.VISIBLE
                        toggleFavoriteBtn.text =
                            if (activeChat.isFavorite) {
                                "★ ${getString(R.string.fav_remove)}"
                            } else {
                                "☆ ${getString(R.string.fav_add)}"
                            }
                    }
                    val formatted = Formatter.formatShortFileSize(requireContext(), state.cacheSizeBytes)
                    cacheInfo.text = getString(R.string.filter_cache_size, formatted)
                }
            }
        }

        val initialFocus =
            if (toggleFavoriteBtn.visibility == View.VISIBLE) {
                toggleFavoriteBtn
            } else {
                langButtons.firstOrNull { it.first == currentLang }?.second?.first ?: refreshBtn
            }
        initialFocus.requestFocus()
    }
}
