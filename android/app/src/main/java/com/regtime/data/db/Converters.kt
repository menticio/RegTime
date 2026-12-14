package com.regtime.data.db

import androidx.room.TypeConverter
import java.time.LocalDate
import java.time.LocalTime

/** Horas como 'HH:MM' y fechas lógicas como 'YYYY-MM-DD' (Documentation/05-modelo-de-datos.md). */
class Converters {
  @TypeConverter fun localTimeToText(value: LocalTime?): String? = value?.let { "%02d:%02d".format(it.hour, it.minute) }

  @TypeConverter fun textToLocalTime(value: String?): LocalTime? = value?.let(LocalTime::parse)

  @TypeConverter fun localDateToText(value: LocalDate?): String? = value?.toString()

  @TypeConverter fun textToLocalDate(value: String?): LocalDate? = value?.let(LocalDate::parse)
}
