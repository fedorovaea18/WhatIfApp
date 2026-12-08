package ru.eafedorova.whatifapp.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "questions",
indices = [Index(value = ["text"], unique = true)]
)
data class Question(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val text: String,
    val category: String = "general"
)