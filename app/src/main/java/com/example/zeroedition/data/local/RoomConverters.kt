package com.example.zeroedition.data.local

import androidx.room.TypeConverter
import com.example.zeroedition.domain.model.ExtractionStatus

class RoomConverters {
    @TypeConverter fun extractionToString(value: ExtractionStatus): String = value.name
    @TypeConverter fun stringToExtraction(value: String): ExtractionStatus =
        ExtractionStatus.entries.firstOrNull { it.name == value } ?: ExtractionStatus.NOT_ATTEMPTED
}
