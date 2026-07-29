package com.zetarapower.monitor.ui.adapter

/**
 * Created by Evgenii Doronin
 * LinkedIn: https://www.linkedin.com/in/evgeniydoronin
 * 
 * Адаптер для отображения температурных датчиков (копия iOS реализации)
 */

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.zetarapower.monitor.R

/**
 * Модель данных для температурного датчика
 */
data class TemperatureSensorItem(
    val sensorType: SensorType,
    val sensorNumber: Int,
    val temperatureCelsius: Int,
    val temperatureFahrenheit: Int,
    // Прошло ли значение правило валидности (!= 0 и в диапазоне -40..100).
    // Невалидные датчики показываются прочерками. Отдельный флаг нужен потому,
    // что отрицательная температура (например -5°C) - валидна и больше не может
    // служить признаком "нет данных"
    val isValid: Boolean
) {
    enum class SensorType {
        PCB,        // PCB Temperature
        CELL        // Cell Temperature
    }
}

/**
 * Адаптер для отображения температурных датчиков в RecyclerView
 */
class TemperatureSensorAdapter : RecyclerView.Adapter<TemperatureSensorAdapter.TemperatureSensorViewHolder>() {

    private var temperatureSensors: List<TemperatureSensorItem> = emptyList()

    /**
     * Обновление данных температурных датчиков - показывает датчики с прочерками по умолчанию
     */
    fun updateTemperatureSensors(pcbTemp: Byte, cellTemps: ByteArray) {
        val items = mutableListOf<TemperatureSensorItem>()

        // Конвертация температуры из Celsius в Fahrenheit
        fun celsiusToFahrenheit(celsius: Int): Int {
            return (celsius * 9 / 5) + 32
        }

        // Правило валидности - то же самое, что и для плитки Total Temp на главном экране:
        // значение != 0 и лежит в диапазоне -40..100 (включительно)
        fun isValidTemp(celsius: Int): Boolean {
            return celsius != 0 && celsius >= -40 && celsius <= 100
        }

        // PCB Temperature - всегда одной строкой, невалидное значение = прочерки
        val pcbTempInt = pcbTemp.toInt()
        items.add(
            TemperatureSensorItem(
                sensorType = TemperatureSensorItem.SensorType.PCB,
                sensorNumber = 0,
                temperatureCelsius = pcbTempInt,
                temperatureFahrenheit = celsiusToFahrenheit(pcbTempInt),
                isValid = isValidTemp(pcbTempInt)
            )
        )

        // 4 Cell Temperature датчика (как в iOS) - всегда 4 строки,
        // невалидные значения показываются прочерками
        for (i in 0 until 4) {
            val cellTempInt = if (i < cellTemps.size) cellTemps[i].toInt() else 0
            items.add(
                TemperatureSensorItem(
                    sensorType = TemperatureSensorItem.SensorType.CELL,
                    sensorNumber = i + 1,
                    temperatureCelsius = cellTempInt,
                    temperatureFahrenheit = celsiusToFahrenheit(cellTempInt),
                    isValid = isValidTemp(cellTempInt)
                )
            )
        }

        temperatureSensors = items
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TemperatureSensorViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_temperature_sensor, parent, false)
        return TemperatureSensorViewHolder(view)
    }

    override fun onBindViewHolder(holder: TemperatureSensorViewHolder, position: Int) {
        holder.bind(temperatureSensors[position])
    }

    override fun getItemCount(): Int = temperatureSensors.size

    /**
     * ViewHolder для температурного датчика
     */
    class TemperatureSensorViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        
        private val temperatureIcon: ImageView = itemView.findViewById(R.id.temperature_icon)
        private val sensorTitle: TextView = itemView.findViewById(R.id.sensor_title)
        private val temperatureValue: TextView = itemView.findViewById(R.id.temperature_value)

        /**
         * Привязка данных к view элементам
         */
        fun bind(item: TemperatureSensorItem) {
            when (item.sensorType) {
                TemperatureSensorItem.SensorType.PCB -> {
                    // PCB Temperature - используем иконку internal_temperature
                    temperatureIcon.setImageResource(R.drawable.internal_temperature)
                    sensorTitle.text = "PCB Temperature"
                }
                TemperatureSensorItem.SensorType.CELL -> {
                    // Cell Temperature - используем обычную иконку temperature
                    temperatureIcon.setImageResource(R.drawable.temperature)
                    sensorTitle.text = "Temp. Sensor #${item.sensorNumber}"
                }
            }
            
            // Форматируем температуру - прочерки только для невалидных значений.
            // Отрицательная температура (например -5°C) валидна и отображается как есть
            if (!item.isValid) {
                temperatureValue.text = "-- °F / -- °C"
            } else {
                // Реальные данные - форматируем как в iOS: "75°F / 24°C"
                temperatureValue.text = "${item.temperatureFahrenheit}°F / ${item.temperatureCelsius}°C"
            }
        }
    }
}
