package com.example.braindetox.data.local

import androidx.room.TypeConverter
import java.time.LocalDate
import java.time.LocalTime

class Converters {
    @TypeConverter
    fun fromEpochDay(value: Long?): LocalDate? =
        value?.let { LocalDate.ofEpochDay(it) }

    @TypeConverter
    fun toEpochDay(date: LocalDate?): Long? =
        date?.toEpochDay()

    @TypeConverter
    fun fromMinutesOfDay(value: Int?): LocalTime? =
        value?.let { LocalTime.ofSecondOfDay(it.toLong() * 60) }

    @TypeConverter
    fun toMinutesOfDay(time: LocalTime?): Int? =
        time?.let { it.hour * 60 + it.minute }
}

