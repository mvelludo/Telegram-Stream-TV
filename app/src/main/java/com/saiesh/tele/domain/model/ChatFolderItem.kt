package com.saiesh.tele.domain.model

const val ALL_FOLDERS_TITLE = "All"
const val FAVORITES_FOLDER_ID = -2

data class ChatFolderItem(
    val id: Int?,
    val title: String,
    val isAll: Boolean,
    val isFavorites: Boolean = false,
    val isSelected: Boolean = false,
)
