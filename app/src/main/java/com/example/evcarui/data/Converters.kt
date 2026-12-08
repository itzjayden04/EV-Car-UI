package com.example.evcarui.data

import androidx.room.TypeConverter
import com.example.evcarui.charging.ChargerStatus
import com.example.evcarui.charging.SessionStatus
import com.example.evcarui.settings.ChargingConnector

/** Teaches Room how to store types that SQLite does not support directly. */
class Converters {

    // Lists of short strings are joined with the ASCII "unit separator",
    // a character that never appears in normal text.
    @TypeConverter
    fun fromStringList(values: List<String>): String = values.joinToString(SEPARATOR)

    @TypeConverter
    fun toStringList(value: String): List<String> =
        if (value.isEmpty()) emptyList() else value.split(SEPARATOR)

    // Enums are stored by name, so reordering enum values never corrupts data.
    @TypeConverter
    fun fromConnector(value: ChargingConnector): String = value.name

    @TypeConverter
    fun toConnector(value: String): ChargingConnector = ChargingConnector.valueOf(value)

    @TypeConverter
    fun fromStatus(value: ChargerStatus): String = value.name

    @TypeConverter
    fun toStatus(value: String): ChargerStatus = ChargerStatus.valueOf(value)

    @TypeConverter
    fun fromSessionStatus(value: SessionStatus): String = value.name

    @TypeConverter
    fun toSessionStatus(value: String): SessionStatus = SessionStatus.valueOf(value)

    private companion object {
        const val SEPARATOR = "\u001F"
    }
}
