package com.ibnuh.measure.saved

import android.content.Context
import androidx.core.content.edit
import com.ibnuh.measure.core.Saved
import com.ibnuh.measure.core.savedFromText
import com.ibnuh.measure.core.toText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The measurements someone kept, newest first. [Saved.time] tells them apart. */
class SavedStore(context: Context) {
    private val prefs = context.getSharedPreferences("saved", Context.MODE_PRIVATE)

    private val _items = MutableStateFlow(savedFromText(prefs.getString(ITEMS, null).orEmpty()))
    val items = _items.asStateFlow()

    fun add(value: Float, isArea: Boolean, name: String) =
        write(listOf(Saved(System.currentTimeMillis(), value, isArea, name)) + _items.value)

    fun rename(item: Saved, name: String) =
        write(_items.value.map { if (it.time == item.time) it.copy(name = name) else it })

    fun delete(item: Saved) = write(_items.value.filter { it.time != item.time })

    private fun write(new: List<Saved>) {
        _items.value = new
        prefs.edit { putString(ITEMS, new.toText()) }
    }

    private companion object {
        const val ITEMS = "items"
    }
}
