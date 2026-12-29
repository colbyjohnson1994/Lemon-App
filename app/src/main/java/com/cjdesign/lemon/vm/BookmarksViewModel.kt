package com.cjdesign.lemon.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cjdesign.lemon.App
import com.cjdesign.lemon.data.Bookmark
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class BookmarksViewModel : ViewModel() {

    private val vehicleFilter = MutableStateFlow<Long?>(null)
    private val query = MutableStateFlow("")

    val bookmarks: StateFlow<List<Bookmark>> =
        combine(App.database.bookmarkDao().observeAll(), vehicleFilter, query) { all, vehicleId, q ->
            val byVehicle = if (vehicleId != null) all.filter { it.vehicleId == vehicleId } else all
            val byQuery = if (q.isBlank()) byVehicle
            else byVehicle.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.path.contains(q, ignoreCase = true) ||
                    (it.note ?: "").contains(q, ignoreCase = true)
            }
            byQuery.sortedByDescending { it.createdAt }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val vehicles: StateFlow<List<com.cjdesign.lemon.data.Vehicle>> =
        App.database.vehicleDao().observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setVehicleFilter(id: Long?) {
        vehicleFilter.value = id
    }

    fun setQuery(q: String) {
        query.value = q
    }

    fun add(path: String, title: String, vehicleId: Long?, note: String?) {
        viewModelScope.launch {
            App.database.bookmarkDao().insert(
                Bookmark(path = path, title = title, vehicleId = vehicleId, note = note?.ifBlank { null })
            )
        }
    }

    fun update(bookmark: Bookmark) {
        viewModelScope.launch {
            App.database.bookmarkDao().update(bookmark.copy(note = bookmark.note?.ifBlank { null }))
        }
    }

    fun delete(bookmark: Bookmark) {
        viewModelScope.launch {
            App.database.bookmarkDao().delete(bookmark)
        }
    }

    fun isBookmarked(path: String, callback: (Boolean) -> Unit) {
        viewModelScope.launch {
            callback(App.database.bookmarkDao().countForPath(path) > 0)
        }
    }
}