package com.saiesh.tele.domain.model

const val ALL_FOLDERS_TITLE = "Tutte"

data class ChatFolderItem(
    val id: Int?,
    val title: String,
    val isAll: Boolean,
    val isSelected: Boolean = false,
)
