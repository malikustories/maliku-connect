package com.minicoy.connect.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.minicoy.connect.MinicoyApp
import com.minicoy.connect.data.AppContainer

/** Access to the app's dependency container from any composable. */
@Composable
fun appContainer(): AppContainer = (LocalContext.current.applicationContext as MinicoyApp).container
