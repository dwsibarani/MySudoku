package com.mysudoku.app

import android.app.Application
import com.mysudoku.app.core.di.AppContainer
import com.mysudoku.app.core.di.DefaultAppContainer

class SudokuApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = DefaultAppContainer(this)
    }
}
