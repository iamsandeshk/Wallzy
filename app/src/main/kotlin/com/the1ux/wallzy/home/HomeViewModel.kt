package com.the1ux.wallzy.home

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.the1ux.wallzy.engine.image.DemoWallpaper
import com.the1ux.wallzy.engine.image.DemoWallpapers
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DemoItem(val demo: DemoWallpaper, val thumbnail: Bitmap? = null)

@HiltViewModel
class HomeViewModel @Inject constructor(demos: DemoWallpapers) : ViewModel() {
    private val _items = MutableStateFlow(demos.all.map { DemoItem(it) })
    val items = _items.asStateFlow()

    init {
        for (demo in demos.all) {
            viewModelScope.launch {
                val thumbnail = demos.thumbnail(demo.id)
                _items.update { list -> list.map { if (it.demo.id == demo.id) it.copy(thumbnail = thumbnail) else it } }
            }
        }
    }
}
